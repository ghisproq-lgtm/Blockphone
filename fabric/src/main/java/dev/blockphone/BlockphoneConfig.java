package dev.blockphone;

import java.nio.file.Files;
import java.util.Properties;
import java.util.function.Function;

public final class BlockphoneConfig {
    public enum Quality {
        LOW(128, 256), MEDIUM(240, 480), HIGH(360, 720);
        public final int width, height;
        Quality(int w, int h) { width = w; height = h; }
    }

    private static final Properties values = new Properties();
    private static final java.nio.file.Path file = Platform.configDir().resolve("blockphone.properties");
    static {
        if (Files.exists(file)) try (var in = Files.newInputStream(file)) {
            values.load(in);
        } catch (Exception e) { com.mojang.logging.LogUtils.getLogger().warn("Blockphone config", e); }
    }
    public static final class Value<T> {
        private final String key;
        private T value;
        Value(String key, T fallback, Function<String,T> parse) {
            this.key = key;
            try { value = parse.apply(values.getProperty(key, fallback.toString())); }
            catch (IllegalArgumentException e) { value = fallback; }
            set(value);
        }
        public T get() { return value; }
        public void set(T v) { value = v; values.setProperty(key, v.toString()); }
        public void save() {
            try (var out = Files.newOutputStream(file)) { values.store(out, "Blockphone"); }
            catch (java.io.IOException e) { com.mojang.logging.LogUtils.getLogger().warn("Blockphone config", e); }
        }
    }
    public static final BlockphoneConfig SERVER_SPEC = new BlockphoneConfig();
    public boolean isLoaded() { return true; }
    public static final Value<Boolean> SHARP_SCREEN = new Value<>("sharpScreen", true, Boolean::valueOf);
    public static final Value<Boolean> SEND_VIDEO = new Value<>("sendVideo", true, Boolean::valueOf);
    public static final Value<Boolean> KEEP_PHONE_ON_DEATH = new Value<>("keepPhoneOnDeath", true, Boolean::valueOf);
    public static final Value<Boolean> LOCATOR_BAR = new Value<>("locatorBar", false, Boolean::valueOf);
    public static final Value<Boolean> BLOCKFEED = new Value<>("blockfeed", true, Boolean::valueOf);
    public static final Value<Boolean> TOTEM_IN_PHONE = new Value<>("totemInPhone", true, Boolean::valueOf);
    public static final Value<Quality> VIDEO_QUALITY = new Value<>("quality", Quality.MEDIUM, Quality::valueOf);
    public static final Value<Integer> VIDEO_FPS = new Value<>("fps", 10, s -> Math.clamp(Integer.parseInt(s), 1, 20));
    public static final Value<Integer> FRONT_FOV = new Value<>("frontCameraFov", 100, s -> Math.clamp(Integer.parseInt(s), 60, 130));
    public static final Value<Integer> BACK_FOV = new Value<>("backCameraFov", 90, s -> Math.clamp(Integer.parseInt(s), 60, 130));
    public static final Value<Double> JPEG_QUALITY = new Value<>("jpegQuality", 0.6, s -> Math.clamp(Double.parseDouble(s), 0.1, 1));
    static { if (!Files.exists(file)) SHARP_SCREEN.save(); }
}
