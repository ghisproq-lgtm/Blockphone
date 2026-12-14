package dev.mchandy.client.radar;

import com.mojang.logging.LogUtils;
import dev.mchandy.net.RadarPayloads;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Nur fuer den Zwei-Fenster-Test (erst gradlew runServer mit online-mode=false, server-port=25611 und
 * Tester3/Tester4 als OP, dann runClientTestRadar und runClientTestRadar2):
 * Fenster 1 teilt 12,5 Sekunden (etwa 250 Ticks) mit Fenster 2 und laeuft herum, Fenster 2 teilt Live zurueck.
 * Geprueft wird: Ort kommt an, wird bei Bewegung aktualisiert, Teilen endet nach Ablauf, Stopp kommt an.
 * Ergebnisse stehen im Log als Zeilen mit "RADARTEST", Bilder in run-test/screenshots und run-test2/screenshots.
 */
final class RadarTest {
    private RadarTest() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String ROLE = System.getProperty("mchandy.radartest", "");

    private static int ticks, phase, phaseTicks, updates;
    private static long shareTick;
    private static double lastX = Double.NaN;

    static void tick(Minecraft mc) {
        if (ROLE.isEmpty() || mc.player == null || mc.level == null) return;
        ticks++;
        if (ROLE.equals("host")) host(mc);
        else if (ROLE.equals("guest")) guest(mc);
    }

    private static void log(String text) {
        LOGGER.info("RADARTEST {}: {}", ROLE, text);
    }

    private static UUID other(Minecraft mc) {
        if (mc.getConnection() == null) return null;
        for (var info : mc.getConnection().getOnlinePlayers()) {
            if (!info.getProfile().getId().equals(mc.player.getUUID())) return info.getProfile().getId();
        }
        return null;
    }

    private static void grab(Minecraft mc, String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "radartest-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    /** Fenster 1: Handys verteilen, 15 Spielminuten teilen, herumlaufen (Befehle, beide sind OP auf dem Testserver). */
    private static void host(Minecraft mc) {
        UUID other = other(mc);
        if (other != null && !gaveOther) {
            gaveOther = true;
            mc.player.connection.sendCommand("give @a mchandy:phone");
        }
        // herumlaufen (alle 2 s drei Bloecke), damit neue Orte rausgehen
        if (ticks % 40 == 0 && phase >= 1 && phase < 4) mc.player.connection.sendCommand("tp @s ~3 ~ ~");
        phaseTicks++;
        switch (phase) {
            case 0 -> {
                if (other != null && gaveOther && joinedTicks > 100) {
                    SharedLocations.share(other, 12_500); // 12,5 Sekunden
                    shareTick = mc.level.getGameTime();
                    log("teile 12,5 Sekunden mit dem anderen Spieler");
                    // weit weg, damit der andere mich nicht sieht und die Karte den Radar-Punkt zeigt
                    mc.player.connection.sendCommand("tp @s ~400 ~ ~");
                    next();
                }
            }
            case 1 -> {
                if (!SharedLocations.sharing().isEmpty() && phaseTicks == 10) log("Server bestaetigt: ich teile mit "
                        + SharedLocations.sharing().get(0).name() + ", noch "
                        + SharedLocations.formatDuration(SharedLocations.sharing().get(0).end() - SharedLocations.now()));
                SharedLocations.Friend f = other != null ? SharedLocations.friend(other) : null;
                if (f != null && f.location() != null) {
                    log("Standort von " + f.name() + " angekommen (Live=" + f.live() + "): "
                            + SharedLocations.dimensionName(f.location().dimension()) + " "
                            + Math.round(f.location().x()) + " " + Math.round(f.location().y()) + " " + Math.round(f.location().z()));
                    dev.mchandy.api.client.PhoneApps.open(RadarApp.ID);
                    next();
                }
            }
            case 2 -> {
                if (phaseTicks == 30) grab(mc, "host_list");
                if (phaseTicks == 40 && other != null) RadarApp.openDetail(other, "Tester4");
                if (phaseTicks == 70) grab(mc, "host_detail");
                if (phaseTicks == 80) {
                    mc.setScreen(null);
                    next();
                }
            }
            case 3 -> {
                if (SharedLocations.sharing().isEmpty()) {
                    log("eigenes Teilen beendet nach " + (mc.level.getGameTime() - shareTick) + " Ticks (erwartet ca. 250)");
                    next();
                }
            }
            case 4 -> {
                if (other == null || SharedLocations.friend(other) == null) {
                    log("Live-Teilen vom anderen Spieler ist weg (Stopp angekommen)");
                    next();
                }
            }
            case 5 -> {
                if (phaseTicks == 40) {
                    log("FERTIG");
                    mc.stop();
                }
            }
            default -> {}
        }
        // Das zweite Fenster braucht beim Start oft mehrere Minuten: erst ab seinem Beitritt zaehlen
        if (other != null) joinedTicks++;
        if (joinedTicks > 6000 || ticks > 30_000) {
            log("ABBRUCH: Zeit um in Schritt " + phase);
            mc.stop();
        }
    }

    private static int joinedTicks;
    private static boolean gaveOther;

    /** Fenster 2: Ort von Fenster 1 beobachten, Live zurueck teilen, Ablauf abwarten, dann stoppen. */
    private static void guest(Minecraft mc) {
        UUID other = other(mc);
        SharedLocations.Friend f = other != null ? SharedLocations.friend(other) : null;
        phaseTicks++;
        if (f != null && f.location() != null && f.location().x() != lastX) {
            if (!Double.isNaN(lastX)) updates++;
            lastX = f.location().x();
        }
        switch (phase) {
            case 0 -> {
                if (f != null && f.location() != null && other != null) {
                    log("Mitteilung/Teilen von " + f.name() + " angekommen, noch "
                            + SharedLocations.formatDuration(f.end() - SharedLocations.now())
                            + ", Ort " + Math.round(f.location().x()) + " " + Math.round(f.location().y()) + " " + Math.round(f.location().z()));
                    SharedLocations.share(other, RadarPayloads.LIVE);
                    dev.mchandy.api.client.PhoneApps.open(RadarApp.ID);
                    next();
                }
            }
            case 1 -> {
                if (phaseTicks == 40) grab(mc, "guest_list");
                if (phaseTicks == 50 && other != null) RadarApp.openDetail(other, "Tester3");
                if (phaseTicks == 80) grab(mc, "guest_detail");
                if (phaseTicks == 85 && other != null) {
                    // Radar-Punkt auf der Karte (Maps-App)?
                    long n = dev.mchandy.api.client.MapMarkers.collectAll().stream()
                            .filter(m -> other.equals(m.playerHead())).count();
                    log(n > 0 ? "Punkt von Tester3 auf der Karte: ja" : "Punkt von Tester3 auf der Karte: NEIN");
                    if (f != null && f.location() != null) SharedLocations.showOnMap(f.location());
                }
                if (phaseTicks == 120) grab(mc, "guest_map");
                if (phaseTicks == 125) next();
            }
            case 2 -> {
                if (f == null) {
                    log("Teilen von Tester3 ist abgelaufen und aus der Liste verschwunden; Ort wurde "
                            + updates + "x aktualisiert");
                    if (mc.screen == null) dev.mchandy.api.client.PhoneApps.open(RadarApp.ID);
                    next();
                }
            }
            case 3 -> {
                if (phaseTicks == 30) grab(mc, "guest_after");
                if (phaseTicks == 40 && other != null) {
                    SharedLocations.stop(other);
                    log("Live-Teilen gestoppt");
                }
                if (phaseTicks == 60 && SharedLocations.sharing().isEmpty()) log("Server bestaetigt: ich teile mit niemandem mehr");
                if (phaseTicks == 100) {
                    log("FERTIG");
                    mc.stop();
                }
            }
            default -> {}
        }
        if (ticks > 6000) {
            log("ABBRUCH: Zeit um in Schritt " + phase);
            mc.stop();
        }
    }

    private static void next() {
        phase++;
        phaseTicks = 0;
    }
}
