package dev.mchandy.client;

import dev.mchandy.MCHandy;
import dev.mchandy.api.client.PhoneApp;
import dev.mchandy.api.client.PhoneIcon;
import dev.mchandy.api.client.PhoneUi;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

/** Die eingebauten Apps laufen ueber dieselbe Schnittstelle wie Apps von Zusatzmods. */
final class BuiltinApps {
    static final ResourceLocation FACETIME = id("facetime");
    static final ResourceLocation MESSAGES = id("messages");
    static final ResourceLocation CAMERA = id("camera");
    static final ResourceLocation PHOTOS = id("photos");

    private static final String[] FACETIME_ICON = {
            "..............",
            "..............",
            "..............",
            "..............",
            "..######..##..",
            "..######.###..",
            "..##########..",
            "..##########..",
            "..######.###..",
            "..######..##..",
            "..............",
            "..............",
            "..............",
            "..............",
    };

    private static final String[] MESSAGES_ICON = {
            "..............",
            "..............",
            "..............",
            "...########...",
            "..##########..",
            "..##########..",
            "..##########..",
            "..##########..",
            "..##########..",
            "...########...",
            "...##.........",
            "..#...........",
            "..............",
            "..............",
    };

    private static final String[] CAMERA_ICON = {
            "..............",
            "..............",
            "..............",
            ".....####.....",
            "..##########..",
            "..###LLLL#Y#..",
            "..##LL##LL##..",
            "..##L####L##..",
            "..##L####L##..",
            "..##LL##LL##..",
            "..###LLLL###..",
            "..##########..",
            "..............",
            "..............",
    };

    private static final String[] PHOTOS_ICON = {
            "..............",
            "..............",
            "......OO......",
            ".....OOOO.....",
            ".....OOOO.....",
            "...PP.OO.GG...",
            "..PPPPYYGGGG..",
            "..PPPPYYGGGG..",
            "...PP.BB.GG...",
            ".....BBBB.....",
            ".....BBBB.....",
            "......BB......",
            "..............",
            "..............",
    };

    private BuiltinApps() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, path);
    }

    static void register() {
        PhoneAppsImpl.register(PhoneApp.builder(FACETIME)
                .name(Component.literal("FaceTime"))
                .icon(PhoneIcon.pixelArt(PhoneUi.GREEN, FACETIME_ICON, c -> c == '#' ? PhoneUi.WHITE : 0))
                .action(onPhone(PhoneScreen::showContacts))
                .order(0)
                .build());
        PhoneAppsImpl.register(PhoneApp.builder(MESSAGES)
                .name(Component.translatable("screen.mchandy.messages"))
                .icon(PhoneIcon.pixelArt(PhoneUi.GREEN, MESSAGES_ICON, c -> c == '#' ? PhoneUi.WHITE : 0))
                .action(onPhone(PhoneScreen::showMessages))
                .badge(Messages::unreadTotal)
                .order(10)
                .build());
        PhoneAppsImpl.register(PhoneApp.builder(CAMERA)
                .name(Component.translatable("screen.mchandy.camera"))
                .icon(PhoneIcon.pixelArt(PhoneUi.GREY, CAMERA_ICON, c -> switch (c) {
                    case '#' -> 0xFF1C1C1E;
                    case 'L' -> 0xFFD1D1D6;
                    case 'Y' -> PhoneUi.YELLOW;
                    default -> 0;
                }))
                .action(CameraMode::enter)
                .order(20)
                .build());
        PhoneAppsImpl.register(PhoneApp.builder(PHOTOS)
                .name(Component.translatable("screen.mchandy.photos"))
                .icon(PhoneIcon.pixelArt(PhoneUi.WHITE, PhoneUi.HOVER, PhoneUi.ORANGE, PHOTOS_ICON, c -> switch (c) {
                    case 'O' -> PhoneUi.ORANGE;
                    case 'G' -> PhoneUi.GREEN;
                    case 'B' -> PhoneUi.BLUE;
                    case 'P' -> PhoneUi.PINK;
                    case 'Y' -> PhoneUi.YELLOW;
                    default -> 0;
                }))
                .action(onPhone(PhoneScreen::showGallery))
                .order(30)
                .build());
        PhoneAppsImpl.register(PhoneApp.builder(dev.mchandy.api.client.MapMarkers.APP_ID)
                .name(Component.translatable("app.mchandy.maps"))
                .icon(dev.mchandy.client.maps.MapsApp.ICON)
                .screen(dev.mchandy.client.maps.MapsApp::new)
                .order(40)
                .build());
        dev.mchandy.client.radar.RadarApp.register(); // Radar: Standort teilen
        dev.mchandy.client.feed.FeedApp.register(); // Blockfeed: Fotos posten
        dev.mchandy.client.games.GamesApp.register(); // Spiele: Blocksturz, Ssschlange, Baufeld
    }

    /** Aktion fuer den gerade offenen Handy-Bildschirm. */
    private static Runnable onPhone(Consumer<PhoneScreen> action) {
        return () -> {
            if (Minecraft.getInstance().screen instanceof PhoneScreen ps) action.accept(ps);
        };
    }
}
