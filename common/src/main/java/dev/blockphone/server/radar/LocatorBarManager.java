package dev.blockphone.server.radar;

import dev.blockphone.BlockphoneConfig;
import dev.blockphone.net.RadarPayloads;
import dev.blockphone.net.RadarPayloads.Everyone;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import dev.blockphone.net.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Locator Bar fuer alle (Server-Einstellung {@code locatorBar}, normal aus): schickt jedem Spieler
 * zweimal pro Sekunde die Orte der anderen in seiner Dimension. Ist die Einstellung aus, geht nichts
 * raus; die Leiste zeigt dann nur Leute, die ihren Standort in der Radar-App teilen ({@link RadarManager}).
 */
public final class LocatorBarManager {
    private LocatorBarManager() {}

    private static final int SEND_EVERY = 10;

    public static void onServerTick(MinecraftServer server) {
        if (server.getTickCount() % SEND_EVERY != 0) return;
        if (!BlockphoneConfig.SERVER_SPEC.isLoaded() || !BlockphoneConfig.LOCATOR_BAR.get()) return;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.size() < 2) return;
        for (ServerPlayer to : players) {
            if (!PacketDistributor.canSend(to, Everyone.TYPE)) continue;
            List<RadarPayloads.Dot> dots = new ArrayList<>();
            for (ServerPlayer p : players) {
                if (p == to || p.level() != to.level() || hides(p)) continue;
                if (dev.blockphone.server.PrivacyManager.eitherBlocked(p.getUUID(), to.getUUID())) continue;
                if (dots.size() >= RadarPayloads.MAX_ENTRIES) break;
                dots.add(new RadarPayloads.Dot(p.getUUID(), p.getX(), p.getY(), p.getZ()));
            }
            PacketDistributor.sendToPlayer(to, new Everyone(dots)); // auch leer, damit Punkte sofort verschwinden
        }
    }

    /** Wie im normalen Minecraft: wer schleicht, unsichtbar oder Zuschauer ist, erscheint nicht. */
    private static boolean hides(ServerPlayer p) {
        return p.isSpectator() || dev.blockphone.LocationVisibility.sneaking(p) || p.isInvisible();
    }
}
