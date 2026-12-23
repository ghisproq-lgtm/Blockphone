package dev.blockphone.server.call.voice;

import dev.blockphone.server.call.CallManager;
import dev.blockphone.tripod.TripodManager;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Der Server-Thread veroeffentlicht immutable Positionen. Keine Abhaengigkeit von Simple Voice Chat. */
public final class VoicePositions {
    private VoicePositions() {}

    public record Point(ResourceKey<Level> dimension, Vec3 position) {
        public double distanceTo(Point other) {
            return other == null || !dimension.equals(other.dimension)
                    ? Double.POSITIVE_INFINITY : position.distanceToSqr(other.position);
        }
    }

    public record Snapshot(Map<UUID, Point> players, Map<UUID, Point> anchors) {}
    private static final Snapshot EMPTY = new Snapshot(Map.of(), Map.of());
    private static volatile Snapshot current = EMPTY;

    public static Snapshot view() { return current; }
    public static void clear() { current = EMPTY; }

    public static void capture(MinecraftServer server) {
        if (!CallManager.hasActiveAudio() || !dev.blockphone.Platform.loaded("voicechat")) { clear(); return; }
        Map<UUID, Point> positions = new HashMap<>();
        Map<UUID, Point> anchors = new HashMap<>();
        Set<UUID> speakers = CallManager.speakerOwners();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            if (speakers.isEmpty() && CallManager.activePeers(id).isEmpty()) continue;
            positions.put(id, new Point(player.level().dimension(), player.position()));
            if (!speakers.contains(id) || CallManager.activePeers(id).isEmpty()) continue;
            GlobalPos mounted = TripodManager.where(server, id);
            if (mounted != null && server.getLevel(mounted.dimension()) != null) {
                anchors.put(id, new Point(mounted.dimension(), Vec3.atCenterOf(mounted.pos()).add(0, 1, 0)));
            } else if (CallManager.hasPhone(player)) {
                anchors.put(id, new Point(player.level().dimension(), player.getEyePosition()));
            }
        }
        current = new Snapshot(Map.copyOf(positions), Map.copyOf(anchors));
    }
}
