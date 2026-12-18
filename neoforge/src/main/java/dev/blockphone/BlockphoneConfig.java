package dev.blockphone;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.Locale;

/** Client-Einstellungen (config/blockphone-client.toml). */
public final class BlockphoneConfig {
    private BlockphoneConfig() {}

    public static final ModConfigSpec CLIENT_SPEC;
    /** Aufloesung des Kamerabilds im Videoanruf. */
    public enum Quality implements TranslatableEnum {
        LOW(128, 256), MEDIUM(240, 480), HIGH(360, 720);

        public final int width, height;

        Quality(int width, int height) {
            this.width = width;
            this.height = height;
        }

        /** Name im Config-Bildschirm der Mod-Liste. */
        @Override
        public Component getTranslatedName() {
            return Component.translatable("blockphone.configuration.quality." + name().toLowerCase(Locale.ROOT));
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
        b.comment("Phone camera (video call)").push("camera");
        VIDEO_QUALITY = b.comment("Camera image resolution: LOW = 128x256, MEDIUM = 240x480, HIGH = 360x720",
                        "(higher = sharper, needs more upload: about 0.1 / 0.25 / 0.5 MB per second)")
                .defineEnum("quality", Quality.MEDIUM);
        VIDEO_FPS = b.comment("Frames per second for the camera").defineInRange("fps", 10, 1, 20);
        JPEG_QUALITY = b.comment("JPEG quality 0.1 to 1.0 (lower = less data)").defineInRange("jpegQuality", 0.6, 0.1, 1.0);
        SEND_VIDEO = b.comment("Send your own camera image to the other person").define("sendVideo", true);
        FRONT_FOV = b.comment("Field of view (vertical, degrees) of the front camera - large = wide angle").defineInRange("frontCameraFov", 100, 60, 130);
        BACK_FOV = b.comment("Field of view (vertical, degrees) of the back camera").defineInRange("backCameraFov", 90, 60, 130);
        b.pop();
        b.comment("Phone screen").push("screen");
        SHARP_SCREEN = b.comment("Sharp phone screen in Minecraft style: every phone pixel becomes whole screen pixels",
                        "(no uneven pixels, nothing blurred). false = old behavior")
                .define("sharpScreen", true);
        b.pop();
        CLIENT_SPEC = b.build();
    }

    // ------------------------------------------------------------ Server (serverconfig/blockphone-server.toml in der Welt)

    public static final ModConfigSpec SERVER_SPEC;
    public static final ModConfigSpec.BooleanValue KEEP_PHONE_ON_DEATH;
    public static final ModConfigSpec.BooleanValue LOCATOR_BAR;
    public static final ModConfigSpec.BooleanValue BLOCKFEED;
    public static final ModConfigSpec.BooleanValue TOTEM_IN_PHONE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Phone behavior on the server").push("phone");
        KEEP_PHONE_ON_DEATH = b.comment("Players keep their phone when they die (it does not drop, it is back after respawning)")
                .define("keepPhoneOnDeath", true);
        LOCATOR_BAR = b.comment("Locator Bar (bar above the hotbar showing the direction to other players) for everyone.",
                        "false = normally off. If someone shares their location with you in the Radar app, only you see it,",
                        "        only with that person and only while sharing is on.",
                        "true  = everyone always sees all players in their dimension, even without sharing")
                .define("locatorBar", false);
        BLOCKFEED = b.comment("Blockfeed (post photos, hearts, comments). false = off for everyone, existing posts stay saved")
                .define("blockfeed", true);
        TOTEM_IN_PHONE = b.comment("Totem in the phone: players can put a Totem of Undying into their phone (Totem app).",
                        "It saves them from death like a normal totem, but only while the phone is in the off hand.",
                        "false = the Totem app cannot insert totems and totems already inside do nothing")
                .define("totemInPhone", true);
        b.pop();
        SERVER_SPEC = b.build();
    }
}
