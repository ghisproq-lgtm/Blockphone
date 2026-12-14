package dev.mchandy.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mchandy.MCHandy;
import dev.mchandy.net.Payloads.VideoDown;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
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

    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MC-Handy video decoder");
        t.setDaemon(true);
        return t;
    });

    private static final class Video {
        DynamicTexture texture;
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
                BufferedImage bi = ImageIO.read(new ByteArrayInputStream(jpeg));
                if (bi != null) {
                    img = new NativeImage(bi.getWidth(), bi.getHeight(), false);
                    for (int y = 0; y < bi.getHeight(); y++) {
                        for (int x = 0; x < bi.getWidth(); x++) {
                            int rgb = bi.getRGB(x, y);
                            int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                            img.setPixelRGBA(x, y, 0xFF000000 | (b << 16) | (g << 8) | r); // ABGR
                        }
                    }
                }
            } catch (Exception e) {
                if (img != null) img.close();
                img = null;
            }
            NativeImage done = img;
            Minecraft.getInstance().execute(() -> {
                v.decoding.set(false);
                if (done != null) upload(frame.sender(), v, done);
            });
        });
    }

    private static void upload(UUID sender, Video v, NativeImage img) {
        Minecraft mc = Minecraft.getInstance();
        if (v.texture == null || v.width != img.getWidth() || v.height != img.getHeight()) {
            if (v.texture != null) mc.getTextureManager().release(v.id);
            v.id = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID,
                    "video/" + sender.toString().toLowerCase(Locale.ROOT));
            v.texture = new DynamicTexture(img);
            v.width = img.getWidth();
            v.height = img.getHeight();
            mc.getTextureManager().register(v.id, v.texture);
        } else {
            v.texture.setPixels(img);
            v.texture.upload();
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
        Minecraft mc = Minecraft.getInstance();
        for (Video v : VIDEOS.values()) {
            if (v.texture != null) mc.getTextureManager().release(v.id);
        }
        VIDEOS.clear();
    }
}
