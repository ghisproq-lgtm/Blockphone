package dev.blockphone.client.radar;

import com.mojang.logging.LogUtils;
import dev.blockphone.BlockphoneConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Nur fuer den Zwei-Fenster-Test: runClientTestLocator, danach runClientTestLocator2.
 * Geprueft wird: ohne Teilen keine Leiste; teilt Fenster 1 mit Fenster 2, hat nur Fenster 2 die Leiste;
 * Beim Schleichen verschwinden Ort und Leiste, beim Aufstehen kehren beide bis zum Ablauf zurueck.
 * Ergebnisse im Log mit "LOCATORTEST", Bilder in run-test(2)/screenshots.
 */
final class LocatorBarTest {
    private LocatorBarTest() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String ROLE = System.getProperty("blockphone.locatortest", "");
    private static int ticks, t;
    private static boolean was;
    private static int phase, phaseTicks;
    private static long originalEnd;

    static void tick(Minecraft mc) {
        if (ROLE.isEmpty() || mc.player == null || mc.level == null) return;
        ticks++;
        boolean now = LocatorBar.visible();
        if (now != was) log((now ? "Leiste AN" : "Leiste AUS") + " bei Spielzeit " + mc.level.getGameTime() + ", Punkte: " + LocatorBar.shown().size());
        was = now;
        if (ROLE.equals("host")) host(mc);
        else guest(mc);
        if (ticks > 8000) mc.stop();
    }

    private static void log(String s) { LOGGER.info("LOCATORTEST {}: {}", ROLE, s); }

    private static void cmd(Minecraft mc, String c) { mc.player.connection.sendCommand(c); }

    private static void grab(Minecraft mc, String name) {
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "locator-" + ROLE + "_" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    private static UUID other(Minecraft mc) {
        for (var i : mc.getConnection().getOnlinePlayers()) {
            if (!i.getProfile().getId().equals(mc.player.getUUID())) return i.getProfile().getId();
        }
        return null;
    }

    private static void host(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        if (ticks == 40) server.execute(() -> {
            server.setUsesAuthentication(false); // Testnamen haben kein Konto
//? if >=26.4 {
/*            server.setDefaultGameType(GameType.SURVIVAL);
            server.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, true, 25599);
*///?} else {
            server.publishServer(GameType.SURVIVAL, true, 25599);
//?}
        });
        UUID other = other(mc);
        if (other == null) {
            if (t > 0) mc.stop(); // Fenster 2 ist fertig
            return;
        }
        t++;
        if (t == 100) {
            cmd(mc, "time set day");
            cmd(mc, "gamemode creative Tester3");
            cmd(mc, "give @a blockphone:phone");
            cmd(mc, "tp Tester4 0 120 0 0 0");
            cmd(mc, "gamemode spectator Tester3");
            cmd(mc, "tp Tester3 20 120 60 180 0"); // von Tester4 aus etwas links
        }
        if (t == 105) cmd(mc, "gamemode creative Tester4");
        if (t == 110) cmd(mc, "gamemode creative Tester3");
        if (t == 160) { log("vor dem Teilen sichtbar: " + LocatorBar.visible()); grab(mc, "vorher"); }
        if (t == 200) { SharedLocations.share(other, 15_000); log("teile 15 Sekunden ab Spielzeit " + mc.level.getGameTime()); }
        if (t >= 280 && t <= 380) mc.options.keyShift.setDown(t < 380);
        if (t == 300) { log("waehrend des Teilens sichtbar (soll false): " + LocatorBar.visible()); grab(mc, "teilt"); }
        if (t == 540) BlockphoneConfig.LOCATOR_BAR.set(true);
        if (t == 600) { log("Server-Einstellung an, sichtbar (soll true): " + LocatorBar.visible()); grab(mc, "alle"); }
        if (t == 660) BlockphoneConfig.LOCATOR_BAR.set(false);
        if (t == 760) log("Server-Einstellung aus, sichtbar (soll false): " + LocatorBar.visible());
        if (t == 800) { log("FERTIG"); mc.stop(); }
    }

    private static void guest(Minecraft mc) {
        UUID id = other(mc);
        if (id == null) return;
        var friend = SharedLocations.friend(id);
        boolean point = LocatorBar.shown().contains(id);
        boolean location = SharedLocations.locations().stream().anyMatch(l -> l.player().equals(id));
        if (phase == 0 && friend != null && point && location) {
            originalEnd = friend.end();
            phase = 1;
        } else if (phase == 1 && friend == null && !point && !location && SharedLocations.now() < originalEnd) {
            log("Schleichen OK: Radar, Kartendaten und Leiste leer");
            phase = 2;
            dev.blockphone.api.client.PhoneApps.open(RadarApp.ID);
        } else if (phase == 2 && friend != null && point && location && friend.end() == originalEnd) {
            log("Aufstehen OK: gleicher Ablaufzeitpunkt");
            phase = 3;
            phaseTicks = 0;
        }
        if (phase == 2) {
            phaseTicks++;
            if (phaseTicks == 10) grab(mc, "radar_versteckt");
            if (phaseTicks == 20) dev.blockphone.api.client.PhoneApps.open(
                    dev.blockphone.api.client.MapMarkers.APP_ID);
            if (phaseTicks == 40) grab(mc, "karte_versteckt");
        } else if (phase == 3 && ++phaseTicks == 15) {
            grab(mc, "karte_sichtbar");
            mc.setScreen(null);
        }
        if (phase < 4 && originalEnd != 0 && SharedLocations.now() >= originalEnd + 1000) {
            log(phase == 3 && friend == null && !point && !location ? "Ablauf OK" : "FEHLER in Phase " + phase);
            phase = 4;
        }
        if (LocatorBar.visible()) t++;
        if (t == 0 && ticks % 200 == 0) grab(mc, "ohne");
        if (t == 40) grab(mc, "geteilt");
        if (t == 60) grab(mc, "geteilt2");
        if (phase >= 3 && t > 60 && !LocatorBar.visible() && t < 10_000) { t = 10_000; grab(mc, "danach"); }
        if (t == 10_040) grab(mc, "alle");
    }
}
