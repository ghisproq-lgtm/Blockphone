package dev.blockphone.server;

import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.BlockphoneConfig;
import dev.blockphone.api.PhoneServerApi;
import dev.blockphone.net.FeedPayloads;
import dev.blockphone.net.FeedPayloads.AskComments;
import dev.blockphone.net.FeedPayloads.AskPhoto;
import dev.blockphone.net.FeedPayloads.Changed;
import dev.blockphone.net.FeedPayloads.Comment;
import dev.blockphone.net.FeedPayloads.Comments;
import dev.blockphone.net.FeedPayloads.Delete;
import dev.blockphone.net.FeedPayloads.Like;
import dev.blockphone.net.FeedPayloads.News;
import dev.blockphone.net.FeedPayloads.Photo;
import dev.blockphone.net.FeedPayloads.Post;
import dev.blockphone.net.FeedPayloads.Posts;
import dev.blockphone.net.FeedPayloads.Upload;
import dev.blockphone.net.FeedPayloads.Uploaded;
import dev.blockphone.net.FeedPayloads.Write;
import net.minecraft.Util;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import dev.blockphone.net.PacketDistributor;
import org.slf4j.Logger;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Blockfeed auf dem Server: Beitraege mit Foto, Herzen und Kommentare, fuer alle gleich.
 *
 * <ul>
 *   <li>Beitraege, Herzen und Kommentare stehen in der Welt ({@code data/blockphone_feed.dat}).</li>
 *   <li>Die Bilder liegen daneben im Ordner {@code blockphone_feed} ({@code <id>.jpg} und {@code <id>_klein.jpg})
 *       und werden im Hintergrund gelesen und geschrieben.</li>
 *   <li>Hat einer der beiden den anderen blockiert, sehen sie voneinander keine Beitraege und Kommentare.</li>
 *   <li>Loeschen duerfen der Autor und Operatoren (Stufe 2).</li>
 *   <li>Mit {@code blockfeed = false} in der Config ist alles aus.</li>
 * </ul>
 */
public final class FeedManager {
    private FeedManager() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final long MIN_POST_GAP_MS = 10_000, MIN_COMMENT_GAP_MS = 1000;
    /** Hoechstens so viele Anfragen (Liste, Bild, Kommentare, Herz) in {@link #ASK_WINDOW_MS}. */
    private static final int MAX_ASKS = 60;
    private static final long ASK_WINDOW_MS = 5000;
    /** Groesste erlaubte Bildflaeche in Pixeln. */
    private static final long MAX_PIXELS = 1_000_000;

    // ------------------------------------------------------------ gespeicherte Daten

    private static final class CommentEntry {
        int id;
        UUID author;
        String name, text;
        long time;
    }

    private static final class PostEntry {
        int id;
        UUID author;
        String name, caption;
        long time;
        final Set<UUID> likes = new LinkedHashSet<>();
        /** Wer schon einmal ein Herz gegeben hat: der Autor bekommt pro Person nur eine Mitteilung. */
        final Set<UUID> announced = new HashSet<>();
        final List<CommentEntry> comments = new ArrayList<>();
        int nextComment = 1;
    }

    private static final class Data extends SavedData {
        /** Neueste zuerst. */
        final List<PostEntry> posts = new ArrayList<>();
        int nextId = 1;

//? if <26.4 {
        static Data load(CompoundTag tag, HolderLookup.Provider lookup) {
            return load(tag);
        }

//?}
        static Data load(CompoundTag tag) {
            Data d = new Data();
            d.nextId = Math.max(1, SavedTags.getInt(tag, "nextId"));
            ListTag posts = SavedTags.getList(tag, "posts", Tag.TAG_COMPOUND);
            for (int i = 0; i < posts.size(); i++) {
                CompoundTag t = SavedTags.getCompound(posts, i);
                if (!SavedTags.hasUUID(t, "author")) continue;
                PostEntry p = new PostEntry();
                p.id = SavedTags.getInt(t, "id");
                p.author = SavedTags.getUUID(t, "author");
                p.name = SavedTags.getString(t, "name");
                p.caption = SavedTags.getString(t, "caption");
                p.time = SavedTags.getLong(t, "time");
                p.nextComment = Math.max(1, SavedTags.getInt(t, "nextComment"));
                readIds(t, "likes", p.likes);
                readIds(t, "announced", p.announced);
                ListTag comments = SavedTags.getList(t, "comments", Tag.TAG_COMPOUND);
                for (int k = 0; k < comments.size(); k++) {
                    CompoundTag ct = SavedTags.getCompound(comments, k);
                    if (!SavedTags.hasUUID(ct, "author")) continue;
                    CommentEntry c = new CommentEntry();
                    c.id = SavedTags.getInt(ct, "id");
                    c.author = SavedTags.getUUID(ct, "author");
                    c.name = SavedTags.getString(ct, "name");
                    c.text = SavedTags.getString(ct, "text");
                    c.time = SavedTags.getLong(ct, "time");
                    p.comments.add(c);
                }
                d.posts.add(p);
            }
            return d;
        }

//? if >=26.4 {
/*        private CompoundTag writeTag() {
            return writeTag(new CompoundTag());
        }
*///?} else {
        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            return writeTag(tag);
        }
//?}

        private CompoundTag writeTag(CompoundTag tag) {
            tag.putInt("nextId", nextId);
            ListTag list = new ListTag();
            for (PostEntry p : posts) {
                CompoundTag t = new CompoundTag();
                t.putInt("id", p.id);
                SavedTags.putUUID(t, "author", p.author);
                t.putString("name", p.name);
                t.putString("caption", p.caption);
                t.putLong("time", p.time);
                t.putInt("nextComment", p.nextComment);
                t.put("likes", writeIds(p.likes));
                t.put("announced", writeIds(p.announced));
                ListTag comments = new ListTag();
                for (CommentEntry c : p.comments) {
                    CompoundTag ct = new CompoundTag();
                    ct.putInt("id", c.id);
                    SavedTags.putUUID(ct, "author", c.author);
                    ct.putString("name", c.name);
                    ct.putString("text", c.text);
                    ct.putLong("time", c.time);
                    comments.add(ct);
                }
                t.put("comments", comments);
                list.add(t);
            }
            tag.put("posts", list);
            return tag;
        }

        private static void readIds(CompoundTag t, String key, Set<UUID> out) {
//? if >=26.4 {
/*            for (Tag id : SavedTags.getList(t, key, Tag.TAG_INT_ARRAY)) {
                net.minecraft.core.UUIDUtil.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, id).result().ifPresent(out::add);
            }
*///?} else {
            for (Tag id : SavedTags.getList(t, key, Tag.TAG_INT_ARRAY)) out.add(NbtUtils.loadUUID(id));
//?}
        }

        private static ListTag writeIds(Set<UUID> ids) {
            ListTag list = new ListTag();
//? if >=26.4 {
/*            for (UUID id : ids) {
                list.add(net.minecraft.core.UUIDUtil.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, id).getOrThrow());
            }
*///?} else {
            for (UUID id : ids) list.add(NbtUtils.createUUID(id));
//?}
            return list;
        }

        PostEntry get(int id) {
            for (PostEntry p : posts) if (p.id == id) return p;
            return null;
        }
    }

//? if >=26.4 {
/*    private static final net.minecraft.world.level.saveddata.SavedDataType<Data> FACTORY =
            new net.minecraft.world.level.saveddata.SavedDataType<>(net.minecraft.resources.Identifier.withDefaultNamespace("blockphone_feed"),
                    Data::new, CompoundTag.CODEC.xmap(Data::load, Data::writeTag),
                    net.minecraft.util.datafix.DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
*///?} else {
    private static final SavedData.Factory<Data> FACTORY = new SavedData.Factory<>(Data::new, Data::load, null);
//?}

    private static Data data(MinecraftServer server) {
//? if >=26.4 {
/*        WorldUpgrade.run(server);
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY);
*///?} else {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "blockphone_feed");
//?}
    }

    private static Path file(MinecraftServer server, int post, boolean small) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockphone_feed").resolve(post + (small ? "_klein.jpg" : ".jpg"));
    }

    // ------------------------------------------------------------ Regeln

    /** Ein Foto, das gerade in Teilen ankommt. */
    private static final class Incoming {
        final int transfer;
        final byte[][] parts;
        int received, bytes;

        Incoming(int transfer, int total) {
            this.transfer = transfer;
            this.parts = new byte[total][];
        }
    }

    private static final Map<UUID, Incoming> UPLOADS = new HashMap<>();
    private static final Map<UUID, Long> LAST_POST = new HashMap<>(), LAST_COMMENT = new HashMap<>();
    /** Anfragen im laufenden Zeitfenster: {Beginn, Anzahl}. */
    private static final Map<UUID, long[]> ASKS = new HashMap<>();

    private static boolean enabled() {
        return BlockphoneConfig.BLOCKFEED.get();
    }

    private static boolean tooManyAsks(ServerPlayer p) {
        long now = System.currentTimeMillis();
        long[] w = ASKS.computeIfAbsent(p.getUUID(), k -> new long[] {now, 0});
        if (now - w[0] > ASK_WINDOW_MS) {
            w[0] = now;
            w[1] = 0;
        }
        return ++w[1] > MAX_ASKS;
    }

    private static boolean tooSoon(Map<UUID, Long> last, ServerPlayer p, long gap) {
        long now = System.currentTimeMillis();
        Long before = last.get(p.getUUID());
        if (before != null && now - before < gap) return true;
        last.put(p.getUUID(), now);
        return false;
    }

    private static boolean visible(ServerPlayer viewer, UUID author) {
        return viewer.getUUID().equals(author) || !PrivacyManager.eitherBlocked(viewer.getUUID(), author);
    }

    private static boolean mayDelete(ServerPlayer p, UUID author) {
        return p.getUUID().equals(author) || p.hasPermissions(2);
    }

    /** Beitrag, den dieser Spieler sehen darf, oder null. */
    private static PostEntry find(ServerPlayer p, int id) {
        if (!enabled()) return null;
        PostEntry e = data(p.server).get(id);
        return e != null && visible(p, e.author) ? e : null;
    }

    /** Eine Zeile ohne Steuerzeichen und ohne Farbcodes. */
    private static String clean(String s) {
        return StringUtil.filterText(s).strip();
    }

    // ------------------------------------------------------------ vom Client

    public static void onAsk(ServerPlayer p) {
        if (!tooManyAsks(p)) sendPosts(p);
    }

    private static void sendPosts(ServerPlayer p) {
        List<Post> list = new ArrayList<>();
        if (enabled()) {
            for (PostEntry e : data(p.server).posts) if (visible(p, e.author)) list.add(info(p, e));
        }
        send(p, new Posts(enabled(), list));
    }

    public static void onAskPhoto(ServerPlayer p, AskPhoto msg) {
        if (tooManyAsks(p) || find(p, msg.post()) == null) return;
        MinecraftServer server = p.server;
        Path f = file(server, msg.post(), msg.small());
        CompletableFuture.supplyAsync(() -> {
            try {
                return Files.size(f) <= FeedPayloads.MAX_BYTES ? Files.readAllBytes(f) : null;
            } catch (IOException e) {
                LOG.warn("Blockphone: Blockfeed image {} is missing", f);
                return null;
            }
        }, Util.ioPool()).thenAcceptAsync(jpeg -> {
            if (jpeg != null && !p.hasDisconnected()) send(p, new Photo(msg.post(), msg.small(), jpeg));
        }, server);
    }

    public static void onAskComments(ServerPlayer p, AskComments msg) {
        if (tooManyAsks(p)) return;
        PostEntry e = find(p, msg.post());
        if (e == null) sendGone(p, msg.post());
        else sendComments(p, e);
    }

    public static void onUpload(ServerPlayer p, Upload part) {
        if (!enabled() || !PhoneServerApi.hasPhone(p)) {
            // nur einmal pro Foto antworten, sonst wartet der Client ewig
            if (part.index() == 0) send(p, new Uploaded(Uploaded.FAILED));
            return;
        }
        if (part.total() < 1 || part.total() > FeedPayloads.MAX_CHUNKS || part.index() < 0 || part.index() >= part.total()
                || part.data().length == 0) return;
        Incoming in = UPLOADS.get(p.getUUID());
        if (part.index() == 0) {
            in = new Incoming(part.transfer(), part.total());
            UPLOADS.put(p.getUUID(), in);
        }
        if (in == null || in.transfer != part.transfer() || in.parts.length != part.total() || in.parts[part.index()] != null) return;
        in.parts[part.index()] = part.data();
        in.bytes += part.data().length;
        if (++in.received < in.parts.length) return;

        UPLOADS.remove(p.getUUID());
        if (in.bytes > FeedPayloads.MAX_BYTES || part.thumbBytes() <= 0 || part.thumbBytes() > FeedPayloads.MAX_THUMB_BYTES
                || part.thumbBytes() >= in.bytes) {
            send(p, new Uploaded(Uploaded.FAILED));
            return;
        }
        if (tooSoon(LAST_POST, p, MIN_POST_GAP_MS)) {
            send(p, new Uploaded(Uploaded.TOO_FAST));
            return;
        }
        ByteArrayOutputStream all = new ByteArrayOutputStream(in.bytes);
        for (byte[] b : in.parts) all.writeBytes(b);
        byte[] bytes = all.toByteArray();
        publish(p, clean(part.caption()), Arrays.copyOfRange(bytes, 0, part.thumbBytes()),
                Arrays.copyOfRange(bytes, part.thumbBytes(), bytes.length));
    }

    /** Erst die Bilder pruefen und schreiben (im Hintergrund), dann den Beitrag eintragen. */
    private static void publish(ServerPlayer p, String caption, byte[] thumb, byte[] photo) {
        MinecraftServer server = p.server;
        Data d = data(server);
        int id = d.nextId++;
        d.setDirty();
        UUID author = p.getUUID();
        String name = p.getGameProfile().getName();
        long time = server.overworld().getDayTime();
        Path big = file(server, id, false), small = file(server, id, true);
        CompletableFuture.supplyAsync(() -> {
            if (!isJpeg(thumb) || !isJpeg(photo)) return false;
            try {
                Files.createDirectories(big.getParent());
                Files.write(big, photo);
                Files.write(small, thumb);
                return true;
            } catch (IOException e) {
                LOG.warn("Blockphone: could not save Blockfeed image ({})", big, e);
                return false;
            }
        }, Util.ioPool()).thenAcceptAsync(ok -> {
            if (ok) {
                PostEntry e = new PostEntry();
                e.id = id;
                e.author = author;
                e.name = name;
                e.caption = caption;
                e.time = time;
                d.posts.add(0, e);
                while (d.posts.size() > FeedPayloads.MAX_POSTS) deleteFiles(server, d.posts.remove(d.posts.size() - 1).id);
                d.setDirty();
            }
            if (p.hasDisconnected()) return;
            if (ok) PhoneAdvancements.award(p, PhoneAdvancements.FEED_POST);
            send(p, new Uploaded(ok ? Uploaded.OK : Uploaded.FAILED));
            if (ok) sendPosts(p);
        }, server);
    }

    /** Nur echte JPEG-Bilder in vernuenftiger Groesse. Liest nur den Kopf, entpackt nichts. */
    private static boolean isJpeg(byte[] data) {
        if (data.length < 4 || (data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8) return false;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReadersByFormatName("jpg");
            if (!readers.hasNext()) return false;
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                long w = reader.getWidth(0), h = reader.getHeight(0);
                return w > 0 && h > 0 && w * h <= MAX_PIXELS;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    public static void onLike(ServerPlayer p, Like msg) {
        if (tooManyAsks(p) || !PhoneServerApi.hasPhone(p)) return;
        PostEntry e = find(p, msg.post());
        if (e == null) {
            sendGone(p, msg.post());
            return;
        }
        boolean changed = msg.on() ? e.likes.add(p.getUUID()) : e.likes.remove(p.getUUID());
        if (changed) data(p.server).setDirty();
        if (changed && msg.on() && e.announced.add(p.getUUID())) tellAuthor(p, e, "");
        send(p, new Changed(info(p, e), false));
    }

    public static void onWrite(ServerPlayer p, Write msg) {
        if (!PhoneServerApi.hasPhone(p)) return;
        PostEntry e = find(p, msg.post());
        if (e == null) {
            sendGone(p, msg.post());
            return;
        }
        String text = clean(msg.text());
        if (text.isEmpty() || tooSoon(LAST_COMMENT, p, MIN_COMMENT_GAP_MS)) return;
        CommentEntry c = new CommentEntry();
        c.id = e.nextComment++;
        c.author = p.getUUID();
        c.name = p.getGameProfile().getName();
        c.text = text;
        c.time = p.server.overworld().getDayTime();
        e.comments.add(c);
        while (e.comments.size() > FeedPayloads.MAX_COMMENTS) e.comments.remove(0);
        data(p.server).setDirty();
        tellAuthor(p, e, text);
        sendComments(p, e);
        send(p, new Changed(info(p, e), false));
    }

    public static void onDelete(ServerPlayer p, Delete msg) {
        PostEntry e = find(p, msg.post());
        if (e == null) {
            sendGone(p, msg.post());
            return;
        }
        Data d = data(p.server);
        if (msg.comment() == 0) {
            if (!mayDelete(p, e.author)) return;
            d.posts.remove(e);
            deleteFiles(p.server, e.id);
            sendGone(p, e.id);
        } else {
            // eigene Kommentare, unter dem eigenen Beitrag auch fremde
            if (!e.comments.removeIf(c -> c.id == msg.comment() && (mayDelete(p, c.author) || mayDelete(p, e.author)))) return;
            sendComments(p, e);
            send(p, new Changed(info(p, e), false));
        }
        d.setDirty();
    }

    private static void deleteFiles(MinecraftServer server, int id) {
        Path big = file(server, id, false), small = file(server, id, true);
        Util.ioPool().execute(() -> {
            try {
                Files.deleteIfExists(big);
                Files.deleteIfExists(small);
            } catch (IOException e) {
                LOG.warn("Blockphone: could not delete Blockfeed image ({})", big, e);
            }
        });
    }

    // ------------------------------------------------------------ an den Client

    private static void send(ServerPlayer p, CustomPacketPayload msg) {
        if (PacketDistributor.canSend(p, msg.type())) PacketDistributor.sendToPlayer(p, msg);
    }

    private static Post info(ServerPlayer viewer, PostEntry e) {
        int comments = 0;
        for (CommentEntry c : e.comments) if (visible(viewer, c.author)) comments++;
        return new Post(e.id, e.author, e.name, e.caption, e.time, e.likes.size(), comments,
                e.likes.contains(viewer.getUUID()), mayDelete(viewer, e.author));
    }

    private static void sendGone(ServerPlayer p, int post) {
        send(p, new Changed(new Post(Math.max(0, post), Util.NIL_UUID, "", "", 0, 0, 0, false, false), true));
    }

    private static void sendComments(ServerPlayer p, PostEntry e) {
        List<Comment> list = new ArrayList<>();
        for (CommentEntry c : e.comments) {
            if (visible(p, c.author)) list.add(new Comment(c.id, c.author, c.name, c.text, c.time,
                    mayDelete(p, c.author) || mayDelete(p, e.author)));
        }
        send(p, new Comments(e.id, list));
    }

    /** Mitteilung an den Autor, wenn er online ist (nicht bei eigenen Herzen und Kommentaren). */
    private static void tellAuthor(ServerPlayer from, PostEntry e, String text) {
        if (from.getUUID().equals(e.author)) return;
        ServerPlayer author = from.server.getPlayerList().getPlayer(e.author);
        if (author != null) send(author, new News(from.getGameProfile().getName(), text));
    }

    // ------------------------------------------------------------ Ereignisse

    public static void onLogout(ServerPlayer p) {
        UUID id = p.getUUID();
        UPLOADS.remove(id);
        ASKS.remove(id);
        LAST_COMMENT.remove(id);
        // LAST_POST bleibt, sonst koennte man die Pause mit Aus- und Einloggen umgehen
    }

    public static void onServerStopped() {
        UPLOADS.clear();
        ASKS.clear();
        LAST_POST.clear();
        LAST_COMMENT.clear();
    }
}
