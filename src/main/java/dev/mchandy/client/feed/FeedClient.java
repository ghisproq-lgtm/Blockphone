package dev.mchandy.client.feed;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import dev.mchandy.api.client.PhoneApps;
import dev.mchandy.client.Messages;
import dev.mchandy.client.Photos;
import dev.mchandy.net.FeedPayloads;
import dev.mchandy.net.FeedPayloads.Ask;
import dev.mchandy.net.FeedPayloads.AskComments;
import dev.mchandy.net.FeedPayloads.AskPhoto;
import dev.mchandy.net.FeedPayloads.Changed;
import dev.mchandy.net.FeedPayloads.Comment;
import dev.mchandy.net.FeedPayloads.Comments;
import dev.mchandy.net.FeedPayloads.News;
import dev.mchandy.net.FeedPayloads.Photo;
import dev.mchandy.net.FeedPayloads.Post;
import dev.mchandy.net.FeedPayloads.Posts;
import dev.mchandy.net.FeedPayloads.Upload;
import dev.mchandy.net.FeedPayloads.Uploaded;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Was der Client ueber Blockfeed weiss: Beitraege, Kommentare des offenen Beitrags und geladene Bilder.
 * Die Seiten dazu sind in {@link FeedApp}.
 */
public final class FeedClient {
    private FeedClient() {}

    private static final Logger LOG = LogUtils.getLogger();
    /** So viele Bilder bleiben geladen (gross / klein). */
    private static final int KEEP_BIG = 12, KEEP_SMALL = 80;
    /** Nach dieser Zeit darf ein Bild noch einmal angefragt werden. */
    private static final long ASK_AGAIN_MS = 8000;
    private static final long UPLOAD_TIMEOUT_MS = 30_000;

    /** Stand beim Hochladen. */
    enum Sending { NONE, RUNNING, DONE, FAILED, TOO_FAST }

    private static List<Post> posts = new ArrayList<>();
    private static boolean loaded, enabled = true;
    private static int commentsOf;
    private static List<Comment> comments;
    private static Sending sending = Sending.NONE;
    private static long sendingSince;
    private static int transfer = (int) (System.nanoTime() & 0xFFFF);

    /** Reihenfolge = zuletzt gezeigt am Ende. */
    private static final LinkedHashMap<Integer, Photos.Image> BIG = new LinkedHashMap<>(16, 0.75f, true);
    private static final LinkedHashMap<Integer, Photos.Image> SMALL = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<Long, Long> ASKED = new HashMap<>();
    private static int textures;
    /** Zaehlt bei jedem Serverwechsel hoch, damit spaet fertige Bilder vom alten Server verworfen werden. */
    private static int session;

    // ------------------------------------------------------------ Abfragen fuer die App

    static boolean supported() {
        var c = Minecraft.getInstance().getConnection();
        return c != null && c.hasChannel(Ask.TYPE);
    }

    static boolean loaded() { return loaded; }

    static boolean enabled() { return enabled; }

    static List<Post> posts() { return posts; }

    static List<Post> postsOf(UUID author) {
        List<Post> out = new ArrayList<>();
        for (Post p : posts) if (p.author().equals(author)) out.add(p);
        return out;
    }

    static Post post(int id) {
        for (Post p : posts) if (p.id() == id) return p;
        return null;
    }

    /** Kommentare dieses Beitrags oder null, solange sie noch laden. */
    static List<Comment> comments(int post) {
        return commentsOf == post ? comments : null;
    }

    static Sending sending() {
        if (sending == Sending.RUNNING && System.currentTimeMillis() - sendingSince > UPLOAD_TIMEOUT_MS) sending = Sending.FAILED;
        return sending;
    }

    static void forgetSending() {
        if (sending != Sending.RUNNING) sending = Sending.NONE;
    }

    /** Bild eines Beitrags. Solange das grosse laedt, gibt es die Vorschau, sonst null. */
    static Photos.Image image(int post, boolean small) {
        Photos.Image img = (small ? SMALL : BIG).get(post);
        if (img != null) return img;
        long key = post * 2L + (small ? 1 : 0), now = System.currentTimeMillis();
        Long before = ASKED.get(key);
        if (before == null || now - before > ASK_AGAIN_MS) {
            ASKED.put(key, now);
            send(new AskPhoto(post, small));
        }
        return small ? null : image(post, true);
    }

    // ------------------------------------------------------------ an den Server

    static void send(CustomPacketPayload msg) {
        if (supported()) PacketDistributor.sendToServer(msg);
    }

    static void refresh() {
        send(new Ask());
    }

    static void openComments(int post) {
        if (commentsOf != post) comments = null;
        commentsOf = post;
        send(new AskComments(post));
    }

    /** Herz geben oder wegnehmen. Wird sofort angezeigt, der Server schickt danach den echten Stand. */
    static void like(Post p, boolean on) {
        if (p.liked() == on) return;
        replace(new Post(p.id(), p.author(), p.name(), p.caption(), p.time(), Math.max(0, p.likes() + (on ? 1 : -1)),
                p.comments(), on, p.mayDelete()));
        send(new FeedPayloads.Like(p.id(), on));
    }

    /** Foto im Hintergrund verkleinern und mit Text an den Server schicken. */
    static void upload(File file, String caption) {
        if (sending() == Sending.RUNNING || !supported()) return;
        sending = Sending.RUNNING;
        sendingSince = System.currentTimeMillis();
        int id = ++transfer;
        CompletableFuture.supplyAsync(() -> new byte[][] {
                Messages.encodePhoto(file, 144, 256, FeedPayloads.MAX_THUMB_BYTES),
                Messages.encodePhoto(file, 540, 960, FeedPayloads.MAX_BYTES - FeedPayloads.MAX_THUMB_BYTES)
        }, Util.backgroundExecutor()).thenAcceptAsync(jpegs -> {
            byte[] thumb = jpegs[0], big = jpegs[1];
            if (thumb == null || big == null || !supported()) {
                sending = Sending.FAILED;
                return;
            }
            byte[] all = Arrays.copyOf(thumb, thumb.length + big.length);
            System.arraycopy(big, 0, all, thumb.length, big.length);
            int total = (all.length + FeedPayloads.CHUNK - 1) / FeedPayloads.CHUNK;
            for (int i = 0; i < total; i++) {
                int from = i * FeedPayloads.CHUNK;
                send(new Upload(id, i, total, thumb.length, caption,
                        Arrays.copyOfRange(all, from, Math.min(all.length, from + FeedPayloads.CHUNK))));
            }
        }, Minecraft.getInstance());
    }

    // ------------------------------------------------------------ vom Server

    public static void onPosts(Posts msg) {
        enabled = msg.enabled();
        posts = new ArrayList<>(msg.posts());
        loaded = true;
    }

    public static void onChanged(Changed msg) {
        if (msg.gone()) posts.removeIf(p -> p.id() == msg.post().id());
        else replace(msg.post());
    }

    private static void replace(Post p) {
        for (int i = 0; i < posts.size(); i++) {
            if (posts.get(i).id() == p.id()) {
                posts.set(i, p);
                return;
            }
        }
    }

    public static void onComments(Comments msg) {
        if (msg.post() == commentsOf) comments = msg.list();
    }

    public static void onUploaded(Uploaded msg) {
        sending = switch (msg.result()) {
            case Uploaded.OK -> Sending.DONE;
            case Uploaded.TOO_FAST -> Sending.TOO_FAST;
            default -> Sending.FAILED;
        };
    }

    public static void onNews(News msg) {
        PhoneApps.notify(FeedApp.ID, msg.name(), msg.text().isEmpty() ? I18n.get("feed.mchandy.news_like") : msg.text());
    }

    public static void onPhoto(Photo msg) {
        int from = session;
        CompletableFuture.supplyAsync(() -> decode(msg.jpeg()), Util.backgroundExecutor()).thenAcceptAsync(img -> {
            if (img == null) return;
            if (from != session) {
                img.close();
                return;
            }
            LinkedHashMap<Integer, Photos.Image> cache = msg.small() ? SMALL : BIG;
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "feed/" + textures++);
            int w = img.getWidth(), h = img.getHeight();
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            release(cache.put(msg.post(), new Photos.Image(id, w, h)));
            Iterator<Photos.Image> it = cache.values().iterator();
            for (int n = cache.size() - (msg.small() ? KEEP_SMALL : KEEP_BIG); n > 0; n--) {
                release(it.next());
                it.remove();
            }
            ASKED.remove(msg.post() * 2L + (msg.small() ? 1 : 0));
        }, Minecraft.getInstance());
    }

    private static void release(Photos.Image img) {
        if (img != null) Minecraft.getInstance().getTextureManager().release(img.id());
    }

    private static NativeImage decode(byte[] jpeg) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(jpeg))) {
            var readers = ImageIO.getImageReadersByFormatName("jpg");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                // keine riesigen Bilder entpacken
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 2_000_000L) return null;
                BufferedImage bi = reader.read(0);
                NativeImage img = new NativeImage(bi.getWidth(), bi.getHeight(), false);
                for (int y = 0; y < bi.getHeight(); y++) {
                    for (int x = 0; x < bi.getWidth(); x++) {
                        int rgb = bi.getRGB(x, y);
                        img.setPixelRGBA(x, y, 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16) & 0xFF); // ABGR
                    }
                }
                return img;
            } finally {
                reader.dispose();
            }
        } catch (Exception e) {
            LOG.warn("MC-Handy: Blockfeed-Bild konnte nicht gelesen werden", e);
            return null;
        }
    }

    /** Beim Verlassen eines Servers/einer Welt: alles vergessen. */
    public static void clear() {
        session++;
        BIG.values().forEach(FeedClient::release);
        SMALL.values().forEach(FeedClient::release);
        BIG.clear();
        SMALL.clear();
        ASKED.clear();
        posts = new ArrayList<>();
        comments = null;
        commentsOf = 0;
        loaded = false;
        enabled = true;
        sending = Sending.NONE;
    }
}
