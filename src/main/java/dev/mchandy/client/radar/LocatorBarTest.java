package dev.mchandy.client.radar;

import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandyConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Nur fuer den Zwei-Fenster-Test: runClientTestLocator, danach runClientTestLocator2.
 * Geprueft wird: ohne Teilen keine Leiste; teilt Fenster 1 mit Fenster 2, hat nur Fenster 2 die Leiste;
 * nach Ablauf ist sie weg; mit der Server-Einstellung locatorBar haben sie beide.
 * Ergebnisse im Log mit "LOCATORTEST", Bilder in run-test(2)/screenshots.
 */
final class LocatorBarTest {
    private LocatorBarTest() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String ROLE = System.getProperty("mchandy.locatortest", "");
    private static int ticks, t;
    private static boolean was;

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
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "locator-" + ROLE + "_" + name + ".png", mc.getMainRenderTarget(), c -> {});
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
            server.publishServer(GameType.SURVIVAL, true, 25599);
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
            cmd(mc, "give @a mchandy:phone");
            cmd(mc, "tp Tester4 0 120 0 0 0");
            cmd(mc, "gamemode spectator Tester3");
            cmd(mc, "tp Tester3 20 120 60 180 0"); // von Tester4 aus etwas links
        }
        if (t == 105) cmd(mc, "gamemode creative Tester4");
        if (t == 110) cmd(mc, "gamemode creative Tester3");
        if (t == 160) { log("vor dem Teilen sichtbar: " + LocatorBar.visible()); grab(mc, "vorher"); }
        if (t == 200) { SharedLocations.share(other, 12_500); log("teile 12,5 Sekunden (250 Ticks) ab Spielzeit " + mc.level.getGameTime()); }
        if (t == 300) { log("waehrend des Teilens sichtbar (soll false): " + LocatorBar.visible()); grab(mc, "teilt"); }
        if (t == 540) MCHandyConfig.LOCATOR_BAR.set(true);
        if (t == 600) { log("Server-Einstellung an, sichtbar (soll true): " + LocatorBar.visible()); grab(mc, "alle"); }
        if (t == 660) MCHandyConfig.LOCATOR_BAR.set(false);
        if (t == 760) log("Server-Einstellung aus, sichtbar (soll false): " + LocatorBar.visible());
        if (t == 800) { log("FERTIG"); mc.stop(); }
    }

    private static void guest(Minecraft mc) {
        if (LocatorBar.visible()) t++;
        if (t == 0 && ticks % 200 == 0) grab(mc, "ohne");
        if (t == 40) grab(mc, "geteilt");
        if (t == 60) grab(mc, "geteilt2");
        if (t > 60 && !LocatorBar.visible() && t < 10_000) { t = 10_000; grab(mc, "danach"); }
        if (t == 10_040) grab(mc, "alle");
    }
}
