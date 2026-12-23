package dev.blockphone.client.maps;

import dev.blockphone.Blockphone;
import dev.blockphone.api.client.MapMarker;
import dev.blockphone.api.client.MapMarkers;
import dev.blockphone.api.client.PhoneApps;
import dev.blockphone.api.client.PhoneUi;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.util.Optional;
import java.util.UUID;

/**
 * Nur fuer das Testfenster (gradlew runClientTestMaps, -Dblockphone.mapstest=true):
 * legt die Welt "MapsTest" an (oder laedt sie), oeffnet die Maps-App, macht Testbilder
 * nach run-test-maps/screenshots/ und beendet das Spiel.
 */
final class MapsTest {
    static final boolean ENABLED = Boolean.getBoolean("blockphone.mapstest");
    private static final String WORLD = "MapsTest";
    private static int menuTicks, ticks;
    private static boolean started;

    private MapsTest() {}

    static void tick(Minecraft mc) {
        dev.blockphone.client.ClientPlatform.resize(mc); // -Dblockphone.autoshot.size=1920x1080 gilt auch hier
        if (mc.level == null || mc.player == null) {
            if (!started && ++menuTicks > 40 && mc.getOverlay() == null) {
                started = true;
                openWorld(mc);
            }
            return;
        }
        ticks++;
        // kein Pausenmenue, wenn das Testfenster den Fokus verliert (wuerde die Karte schliessen)
        if (ticks == 1) mc.options.pauseOnLostFocus = false;
        var server = mc.getSingleplayerServer();
        if (ticks == 20 && server != null) {
            UUID uuid = mc.player.getUUID();
            server.execute(() -> {
//? if >=26.4 {
/*                server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
*///?}
                ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
                if (sp == null) return;
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blockphone.PHONE.get()));
                // immer an derselben Stelle in der Oberwelt anfangen
                var overworld = server.overworld();
//? if >=26.4 {
/*                BlockPos spawn = overworld.getRespawnData().pos();
                int y = overworld.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                        spawn.getX() + 8, spawn.getZ() + 30);
                sp.teleportTo(overworld, spawn.getX() + 8.5, y, spawn.getZ() + 30.5, java.util.Set.of(), 35f, 10f, false);
*///?} else {
                BlockPos spawn = overworld.getSharedSpawnPos();
                int y = overworld.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                        spawn.getX() + 8, spawn.getZ() + 30);
                sp.teleportTo(overworld, spawn.getX() + 8.5, y, spawn.getZ() + 30.5, 35f, 10f);
//?}
            });
        }
        if (ticks == 60) {
            BlockPos p = mc.player.blockPosition();
            // ausgedachter Todesort und zwei Punkte ueber die Schnittstelle
            mc.player.setLastDeathLocation(Optional.of(GlobalPos.of(mc.level.dimension(), p.offset(-30, 0, 25))));
            UUID fake = UUID.fromString("00000000-0000-0000-0000-00000000beef");
            MapMarkers.register(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "test"), out -> {
                out.accept(MapMarker.player(fake, Component.literal("Tester2 (geteilt)"), p.getX() + 28, p.getZ() - 20));
                out.accept(MapMarker.point(p.getX() - 15, p.getZ() - 35, Component.literal("Basis"), PhoneUi.PURPLE));
            });
            if (Waypoints.all().isEmpty()) {
                Waypoints.add("Mine", p.getX() + 20, p.getY(), p.getZ() + 18, mc.level.dimension());
                Waypoints.add("Dorf", p.getX() + 260, p.getY(), p.getZ() - 40, mc.level.dimension());
            }
        }
        if (ticks == 200) PhoneApps.open(MapMarkers.APP_ID);
        if (ticks == 260) grab(mc, "maps_follow");
        if (ticks == 265) MapsApp.debugZoom(0.5f);
        if (ticks == 330) grab(mc, "maps_zoomed_out");
        if (ticks == 335) MapsApp.debugZoom(4f);
        if (ticks == 360) grab(mc, "maps_zoomed_in");
        if (ticks == 365) {
            MapsApp.debugZoom(1f);
            MapsApp.debugPan(120, 0);
        }
        if (ticks == 400) grab(mc, "maps_panned");
        if (ticks == 405) {
            MapsApp.debugPan(-120, 0);
            if (MapsApp.current != null) MapsApp.current.debugSelectFirstOwn();
        }
        if (ticks == 430) grab(mc, "maps_marker_sheet");
        if (ticks == 435 && MapsApp.current != null) {
            MapsApp.current.debugClose();
            MapsApp.current.debugNewWaypointAt(mc.player.getX() - 25, mc.player.getZ() + 5);
        }
        if (ticks == 460) grab(mc, "maps_new_marker");
        if (ticks == 465 && MapsApp.current != null) {
            MapsApp.current.debugClose();
            MapsApp.debugFollow();
        }
        // Xaero's Minimap / World Map (wenn im Testclient dabei)
        if (ticks == 5) XaeroSync.logKeys(mc);
        if (ticks == 468) {
            BlockPos p = mc.player.blockPosition();
            XaeroSync.debugAddXaeroWaypoint("Xaero-Haus", p.getX() - 40, p.getY(), p.getZ() - 10);
        }
        if (ticks == 470) mc.setScreen(null);
        if (ticks == 520) grab(mc, "xaero_hud");
        // nur Xaeros Taste "Weltkarte" druecken (M ist auch bei Simple Voice Chat belegt)
        if (ticks == 525 || ticks == 528) {
            for (net.minecraft.client.KeyMapping k : mc.options.keyMappings) {
                if (k.getName().equals("gui.xaero_open_map")) k.setDown(ticks == 525);
            }
        }
        if (ticks == 590) grab(mc, "xaero_worldmap");
        if (ticks == 595) mc.setScreen(null);
        if (ticks == 600) PhoneApps.open(MapMarkers.APP_ID);
        if (ticks == 640) grab(mc, "maps_with_xaero");
        if (ticks == 645) {
            mc.setScreen(null);
            XaeroSync.setEnabled(false); // Schalter aus: Handy-Punkte verschwinden aus Xaero
        }
        if (ticks == 700) grab(mc, "xaero_off");
        if (ticks == 705) XaeroSync.setEnabled(true);
        if (ticks == 710) {
            // Nether: Karte ab Hoehe des Spielers
            UUID uuid = mc.player.getUUID();
            if (server != null) server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
                var nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
//? if >=26.4 {
/*                if (sp != null && nether != null) sp.teleportTo(nether, sp.getX() / 8, 70, sp.getZ() / 8, java.util.Set.of(), 0f, 0f, false);
*///?} else {
                if (sp != null && nether != null) sp.teleportTo(nether, sp.getX() / 8, 70, sp.getZ() / 8, 0f, 0f);
//?}
            });
        }
        if (ticks == 860 && !(mc.screen instanceof dev.blockphone.client.PhoneScreen)) PhoneApps.open(MapMarkers.APP_ID);
        if (ticks == 920) grab(mc, "maps_nether");
        if (ticks == 940) mc.stop();
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(null));
            return;
        }
//? if >=26.4 {
/*        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
*///?} else {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                rules, WorldDataConfiguration.DEFAULT);
//?}
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261214L, true, false),
                WorldPresets::createNormalWorldDimensions, mc.screen);
    }

    private static void grab(Minecraft mc, String name) {
        org.slf4j.LoggerFactory.getLogger("MapsTest").info("MAPSTEST {} {}", name, MapsApp.debugState());
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "handyshot-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }
}
