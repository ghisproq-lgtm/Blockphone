package dev.mchandy;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client-Einstellungen (config/mchandy-client.toml). */
public final class MCHandyConfig {
    private MCHandyConfig() {}

    public static final ModConfigSpec CLIENT_SPEC;
    /** Aufloesung des Kamerabilds im Videoanruf. */
    public enum Quality {
        LOW(128, 256), MEDIUM(240, 480), HIGH(360, 720);

        public final int width, height;

        Quality(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }

    public static final ModConfigSpec.BooleanValue SHARP_SCREEN;
    public static final ModConfigSpec.EnumValue<Quality> VIDEO_QUALITY;
    public static final ModConfigSpec.IntValue VIDEO_FPS;
    public static final ModConfigSpec.DoubleValue JPEG_QUALITY;
    public static final ModConfigSpec.BooleanValue SEND_VIDEO;
    public static final ModConfigSpec.IntValue FRONT_FOV;
    public static final ModConfigSpec.IntValue BACK_FOV;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Handy-Kamera (Videoanruf)").push("camera");
        VIDEO_QUALITY = b.comment("Aufloesung des Kamerabilds: LOW = 128x256, MEDIUM = 240x480, HIGH = 360x720",
                        "(hoeher = schaerfer, braucht mehr Upload: etwa 0,1 / 0,25 / 0,5 MB pro Sekunde)")
                .defineEnum("quality", Quality.MEDIUM);
        VIDEO_FPS = b.comment("Bilder pro Sekunde fuer die Kamera").defineInRange("fps", 10, 1, 20);
        JPEG_QUALITY = b.comment("JPEG-Qualitaet 0.1 bis 1.0 (kleiner = weniger Daten)").defineInRange("jpegQuality", 0.6, 0.1, 1.0);
        SEND_VIDEO = b.comment("Eigenes Kamerabild an den Gespraechspartner senden").define("sendVideo", true);
        FRONT_FOV = b.comment("Sichtfeld (senkrecht, Grad) der Frontkamera - gross = Weitwinkel").defineInRange("frontCameraFov", 100, 60, 130);
        BACK_FOV = b.comment("Sichtfeld (senkrecht, Grad) der Rueckkamera").defineInRange("backCameraFov", 90, 60, 130);
        b.pop();
        b.comment("Handy-Bildschirm").push("screen");
        SHARP_SCREEN = b.comment("Scharfer Handy-Bildschirm im Minecraft-Stil: jeder Handy-Pixel wird zu ganzen Bildpunkten",
                        "(keine ungleich breiten Pixel, nichts weichgezeichnet). false = wie frueher")
                .define("sharpScreen", true);
        b.pop();
        CLIENT_SPEC = b.build();
    }

    // ------------------------------------------------------------ Server (serverconfig/mchandy-server.toml in der Welt)

    public static final ModConfigSpec SERVER_SPEC;
    public static final ModConfigSpec.BooleanValue KEEP_PHONE_ON_DEATH;
    public static final ModConfigSpec.BooleanValue LOCATOR_BAR;
    public static final ModConfigSpec.BooleanValue BLOCKFEED;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Verhalten des Handys auf dem Server").push("phone");
        KEEP_PHONE_ON_DEATH = b.comment("Beim Sterben behaelt man das Handy (faellt nicht auf den Boden, ist nach dem Respawn wieder da)")
                .define("keepPhoneOnDeath", true);
        LOCATOR_BAR = b.comment("Locator Bar (Leiste ueber der Schnellleiste mit der Richtung zu anderen Spielern) fuer alle.",
                        "false = normal aus. Teilt jemand in der Radar-App seinen Standort mit dir, siehst nur du sie,",
                        "        nur mit dieser Person und nur solange das Teilen laeuft.",
                        "true  = jeder sieht immer alle Spieler in seiner Dimension, auch ohne Teilen")
                .define("locatorBar", false);
        BLOCKFEED = b.comment("Blockfeed (Fotos posten, Herzen, Kommentare). false = fuer alle aus, vorhandene Beitraege bleiben gespeichert")
                .define("blockfeed", true);
        b.pop();
        SERVER_SPEC = b.build();
    }
}
