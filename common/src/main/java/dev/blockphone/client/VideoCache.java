package dev.blockphone.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.blockphone.Blockphone;
import dev.blockphone.net.Payloads.VideoDown;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Empfangene Kamerabilder anderer Spieler: JPEG entpacken und als Textur bereitstellen. */
public final class VideoCache {
    private VideoCache() {}

    private static final long STALE_MS = 3000;
    /** Groesstes Bild, das entpackt wird. Die hoechste Qualitaet (360 x 720) braucht ein Viertel davon. */
    private static final long MAX_PIXELS = 1_000_000L;

    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Blockphone video decoder");
        t.setDaemon(true);
        return t;
    });

    private static final class Video {
        PhoneImageTexture texture;
        ResourceLocation id;
        int width, height;
        long lastFrame;
        boolean backCamera;
        final AtomicBoolean decoding = new AtomicBoolean();
    }

    private static final Map<UUID, Video> VIDEOS = new HashMap<>();

    public static void onFrame(VideoDown frame) {
        Video v = VIDEOS.computeIfAbsent(frame.sender(), id -> new Video());
        v.backCamera = frame.backCamera();
        if (!v.decoding.compareAndSet(false, true)) return; // noch beim letzten Bild: dieses auslassen
        byte[] jpeg = frame.jpeg();
        DECODER.execute(() -> {
            NativeImage img = null;
            try {
                BufferedImage bi = read(jpeg);
                if (bi != null) {
                    img = new NativeImage(bi.getWidth(), bi.getHeight(), false);
                    for (int y = 0; y < bi.getHeight(); y++) {
                        for (int x = 0; x < bi.getWidth(); x++) {
                            int rgb = bi.getRGB(x, y);
                            int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                            PhoneImageTexture.putAbgr(img, x, y, 0xFF000000 | (b << 16) | (g << 8) | r); // ABGR
                        }
                    }
                }
            } catch (Exception | OutOfMemoryError e) { // kaputtes Bild: auslassen, das naechste wieder versuchen
                if (img != null) img.close();
                img = null;
            }
            NativeImage done = img;
            Minecraft.getInstance().execute(() -> {
                v.decoding.set(false);
                if (done != null) {
                    if (VIDEOS.get(frame.sender()) == v) upload(frame.sender(), v, done);
                    else done.close();
                }
            });
        });
    }

    /** Prueft erst die Groesse im Dateikopf: ein winziges JPEG kann sonst ein riesiges Bild ankuendigen. */
    static BufferedImage read(byte[] jpeg) throws java.io.IOException {
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(jpeg))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return null;
            var reader = readers.next();
            try {
                reader.setInput(in, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) return null;
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    private static void upload(UUID sender, Video v, NativeImage img) {
        if (v.texture == null || v.width != img.getWidth() || v.height != img.getHeight()) {
            v.id = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID,
                    "video/" + sender.toString().toLowerCase(Locale.ROOT));
            v.texture = PhoneImageTexture.register(v.id, img);
            v.width = img.getWidth();
            v.height = img.getHeight();
        } else {
            v.texture.replacePixels(img);
        }
        v.lastFrame = System.currentTimeMillis();
    }

    /** Aktuelles Kamerabild eines Spielers oder null, wenn keins (mehr) ankommt. */
    public static Tex get(UUID player) {
        if (player == null) return null;
        Video v = VIDEOS.get(player);
        if (v == null || v.texture == null || System.currentTimeMillis() - v.lastFrame > STALE_MS) return null;
        return new Tex(v.id, false);
    }

    /** true, wenn der Spieler gerade seine Rueckkamera sendet. */
    public static boolean isBackCamera(UUID player) {
        Video v = player == null ? null : VIDEOS.get(player);
        return v != null && v.backCamera && get(player) != null;
    }

    public static void clear() {
        for (Video v : VIDEOS.values()) {
            if (v.texture != null) PhoneImageTexture.release(v.id);
        }
        VIDEOS.clear();
    }
}
