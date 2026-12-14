package dev.mchandy.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Die Fotos des Handys: PNG-Dateien in screenshots/handy. Vorschaubilder und die grosse Ansicht
 * werden im Hintergrund geladen (verkleinert), damit das Spiel nicht ruckelt.
 */
public final class Photos {
    private Photos() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");
    /** Vorschaubilder: doppelt so viele Pixel, wenn der Bildschirm scharf ist. */
    public static int thumbW() {
        return PhoneHd.enabled() ? 144 : 72;
    }

    public static int thumbH() {
        return thumbW() * 16 / 9;
    }
    private static final int FULL_W = 540, FULL_H = 960;

    /** Ein geladenes Bild als Textur. */
    public record Image(ResourceLocation id, int width, int height) {}

    private static List<File> files;
    private static final Map<String, Image> THUMBS = new HashMap<>();
    private static final Set<String> LOADING = new HashSet<>();
    private static Image full;
    private static String fullKey;
    private static int counter;

    public static File dir() {
        return new File(Minecraft.getInstance().gameDirectory, "screenshots/handy");
    }

    /** Neuer, noch freier Dateiname fuer ein Foto. */
    public static File newFile() {
        File d = dir();
        d.mkdirs();
        String base = "foto_" + LocalDateTime.now().format(NAME);
        File f = new File(d, base + ".png");
        for (int i = 2; f.exists(); i++) f = new File(d, base + "_" + i + ".png");
        rememberTime(f, dev.mchandy.api.client.GameClock.now());
        return f;
    }

    // ------------------------------------------------------------ Minecraft-Uhrzeit der Fotos

    /** Datei neben den Fotos: Dateiname = Minecraft-Tageszeit (Ticks) bei der Aufnahme. */
    private static java.util.Properties times;

    private static File timesFile() {
        return new File(dir(), "ingame-zeiten.properties");
    }

    private static java.util.Properties times() {
        if (times == null) {
            times = new java.util.Properties();
            File f = timesFile();
            if (f.exists()) {
                try (InputStream in = Files.newInputStream(f.toPath())) {
                    times.load(in);
                } catch (Exception e) {
                    LOG.warn("MC-Handy: Foto-Zeiten konnten nicht geladen werden", e);
                }
            }
        }
        return times;
    }

    /** Minecraft-Tageszeit eines Fotos merken (Anzeige in der Fotos-App). */
    public static void rememberTime(File photo, long gameTime) {
        times().setProperty(photo.getName(), Long.toString(gameTime));
        saveTimes();
    }

    /** Minecraft-Tageszeit der Aufnahme oder null, wenn unbekannt (aeltere Fotos). */
    public static Long gameTime(File photo) {
        String v = times().getProperty(photo.getName());
        if (v == null) return null;
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void saveTimes() {
        try {
            dir().mkdirs();
            try (java.io.OutputStream out = Files.newOutputStream(timesFile().toPath())) {
                times().store(out, "MC-Handy: Minecraft-Uhrzeit der Fotos");
            }
        } catch (Exception e) {
            LOG.warn("MC-Handy: Foto-Zeiten konnten nicht gespeichert werden", e);
        }
    }

    /** Liste neu einlesen (nach neuem Foto oder Loeschen). Nur im Render-Thread aufrufen. */
    public static void changed() {
        files = null;
    }

    /** Alle Fotos, neueste zuerst. */
    public static List<File> list() {
        if (files == null) {
            File[] arr = dir().listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".png"));
            files = arr == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(arr));
            files.sort(Comparator.comparingLong(File::lastModified).reversed()
                    .thenComparing(File::getName, Comparator.reverseOrder()));
        }
        return files;
    }

    /** Vorschaubild oder null, solange es noch laedt. */
    public static Image thumb(File f) {
        String key = key(f);
        Image img = THUMBS.get(key);
        if (img != null) return img;
        if (LOADING.add(key)) {
            load(f, thumbW(), thumbH()).thenAcceptAsync(n -> {
                LOADING.remove(key);
                if (n != null) THUMBS.put(key, register("thumb", n));
            }, Minecraft.getInstance());
        }
        return null;
    }

    /** Grosse Ansicht eines Fotos oder null, solange es noch laedt. */
    public static Image full(File f) {
        String key = key(f);
        if (key.equals(fullKey)) return full;
        releaseFull();
        fullKey = key;
        load(f, FULL_W, FULL_H).thenAcceptAsync(n -> {
            if (n == null) return;
            if (!key.equals(fullKey)) { n.close(); return; }
            full = register("full", n);
        }, Minecraft.getInstance());
        return null;
    }

    /** Foto als Textur ablegen, wenn es gerade frisch aufgenommen wurde (spart das Neuladen). */
    public static Image putThumb(File f, NativeImage small) {
        Image img = register("thumb", small);
        Image old = THUMBS.put(key(f), img);
        if (old != null) Minecraft.getInstance().getTextureManager().release(old.id());
        return img;
    }

    public static boolean delete(File f) {
        try {
            Files.deleteIfExists(f.toPath());
        } catch (Exception e) {
            LOG.warn("MC-Handy: Foto konnte nicht geloescht werden ({})", f, e);
            return false;
        }
        if (times().remove(f.getName()) != null) saveTimes();
        Image t = THUMBS.remove(key(f));
        if (t != null) Minecraft.getInstance().getTextureManager().release(t.id());
        if (key(f).equals(fullKey)) releaseFull();
        changed();
        return true;
    }

    public static void releaseFull() {
        if (full != null) Minecraft.getInstance().getTextureManager().release(full.id());
        full = null;
        fullKey = null;
    }

    public static void clear() {
        for (Image t : THUMBS.values()) Minecraft.getInstance().getTextureManager().release(t.id());
        THUMBS.clear();
        releaseFull();
        files = null;
    }

    // ------------------------------------------------------------ Laden

    private static String key(File f) {
        return f.getName() + "@" + f.lastModified();
    }

    private static Image register(String kind, NativeImage img) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "photo/" + kind + "_" + (counter++));
        int w = img.getWidth(), h = img.getHeight();
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
        return new Image(id, w, h);
    }

    private static CompletableFuture<NativeImage> load(File f, int maxW, int maxH) {
        return CompletableFuture.supplyAsync(() -> {
            try (InputStream in = Files.newInputStream(f.toPath()); NativeImage src = NativeImage.read(in)) {
                return scaleToFit(src, maxW, maxH);
            } catch (Exception e) {
                LOG.warn("MC-Handy: Foto konnte nicht geladen werden ({})", f, e);
                return null;
            }
        }, Util.backgroundExecutor());
    }

    /** Verkleinert (Mittelwert ueber die Quellpixel), Seitenverhaeltnis bleibt. */
    public static NativeImage scaleToFit(NativeImage src, int maxW, int maxH) {
        int sw = src.getWidth(), sh = src.getHeight();
        double s = Math.min(1.0, Math.min(maxW / (double) sw, maxH / (double) sh));
        int w = Math.max(1, (int) Math.round(sw * s)), h = Math.max(1, (int) Math.round(sh * s));
        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            int y0 = y * sh / h, y1 = Math.max(y0 + 1, (y + 1) * sh / h);
            int ys = Math.max(1, (y1 - y0) / 3);
            for (int x = 0; x < w; x++) {
                int x0 = x * sw / w, x1 = Math.max(x0 + 1, (x + 1) * sw / w);
                int xs = Math.max(1, (x1 - x0) / 3);
                long r = 0, g = 0, b = 0, n = 0;
                for (int yy = y0; yy < y1; yy += ys) {
                    for (int xx = x0; xx < x1; xx += xs) {
                        int c = src.getPixelRGBA(xx, yy); // ABGR
                        r += c & 0xFF;
                        g += (c >> 8) & 0xFF;
                        b += (c >> 16) & 0xFF;
                        n++;
                    }
                }
                out.setPixelRGBA(x, y, 0xFF000000 | (int) (b / n) << 16 | (int) (g / n) << 8 | (int) (r / n));
            }
        }
        return out;
    }
}
