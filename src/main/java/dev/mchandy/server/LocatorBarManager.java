package dev.mchandy.server;

import dev.mchandy.MCHandy;
import dev.mchandy.MCHandyConfig;
import dev.mchandy.net.RadarPayloads;
import dev.mchandy.net.RadarPayloads.Everyone;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Locator Bar fuer alle (Server-Einstellung {@code locatorBar}, normal aus): schickt jedem Spieler
 * zweimal pro Sekunde die Orte der anderen in seiner Dimension. Ist die Einstellung aus, geht nichts
 * raus; die Leiste zeigt dann nur Leute, die ihren Standort in der Radar-App teilen ({@link RadarManager}).
 */
@EventBusSubscriber(modid = MCHandy.MOD_ID)
public final class LocatorBarManager {
    private LocatorBarManager() {}

    private static final int SEND_EVERY = 10;

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % SEND_EVERY != 0) return;
        if (!MCHandyConfig.SERVER_SPEC.isLoaded() || !MCHandyConfig.LOCATOR_BAR.get()) return;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.size() < 2) return;
        for (ServerPlayer to : players) {
            if (!to.connection.hasChannel(Everyone.TYPE)) continue;
            List<RadarPayloads.Dot> dots = new ArrayList<>();
            for (ServerPlayer p : players) {
                if (p == to || p.level() != to.level() || hides(p)) continue;
                if (dots.size() >= RadarPayloads.MAX_ENTRIES) break;
                dots.add(new RadarPayloads.Dot(p.getUUID(), p.getX(), p.getY(), p.getZ()));
            }
            PacketDistributor.sendToPlayer(to, new Everyone(dots)); // auch leer, damit Punkte sofort verschwinden
        }
    }

    /** Wie im normalen Minecraft: wer schleicht, unsichtbar oder Zuschauer ist, erscheint nicht. */
    private static boolean hides(ServerPlayer p) {
        return p.isSpectator() || p.isCrouching() || p.isInvisible();
    }
}
