package dev.blockphone.server.call.voice;

import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.packets.MicrophonePacket;
import dev.blockphone.server.PrivacyManager;
import dev.blockphone.server.call.CallManager;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Audio bleibt auf dem Voice-Chat-Thread. Spielwelt und Spielerobjekte werden hier nie gelesen. */
public final class Speakerphone {
    private static final float RANGE = 10;
    private static final double RANGE_SQUARED = RANGE * RANGE;
    private Speakerphone() {}

    public static void forward(VoicechatServerApi api, VoicechatConnection connection, MicrophonePacket packet) {
        UUID sender = connection.getPlayer().getUuid();
        Set<UUID> peers = CallManager.activePeers(sender);
        if (CallManager.isMuted(sender) || (peers.isEmpty() && !CallManager.anySpeaker())) return;
        var view = VoicePositions.view();
        var source = view.players().get(sender);
        if (source == null) return;
        Map<UUID, VoicePositions.Point> anchors = new HashMap<>();
        for (var entry : view.anchors().entrySet()) {
            UUID owner = entry.getKey();
            if (!CallManager.isSpeaker(owner) || CallManager.activePeers(owner).isEmpty()) continue;
            VoicechatConnection endpoint = api.getConnectionOf(owner);
            if (endpoint != null && endpoint.isConnected() && !endpoint.isDisabled() && endpoint.getGroup() == null)
                anchors.put(owner, entry.getValue());
        }
        boolean grouped = connection.getGroup() != null;
        Set<UUID> delivered = new HashSet<>();
        for (UUID peer : peers) {
            var pos = view.players().get(peer);
            var speaker = anchors.get(peer);
            if (speaker != null && speaker.distanceTo(pos) < RANGE_SQUARED && !grouped) {
                send(api, packet, connection, sender, peer, speaker.position(), view, delivered);
            } else {
                send(api, packet, connection, sender, peer, null, view, delivered);
            }
        }
        if (grouped || anchors.isEmpty()) return;
        for (UUID peer : peers) {
            var speaker = anchors.get(peer);
            if (speaker == null) continue;
            for (var bystander : view.players().entrySet()) {
                UUID listener = bystander.getKey();
                if (!peers.contains(listener) && speaker.distanceTo(bystander.getValue()) < RANGE_SQUARED
                        && !PrivacyManager.eitherBlocked(peer, listener)) {
                    send(api, packet, connection, sender, listener, speaker.position(), view, delivered);
                }
            }
        }
        if (!peers.isEmpty()) return;
        UUID nearest = null;
        double best = RANGE_SQUARED;
        for (var entry : anchors.entrySet()) {
            UUID owner = entry.getKey();
            if (CallManager.isMuted(owner) || PrivacyManager.eitherBlocked(sender, owner)) continue;
            double d = entry.getValue().distanceTo(source);
            if (d < best) { best = d; nearest = owner; }
        }
        if (nearest == null) return;
        Vec3 offset = source.position().subtract(anchors.get(nearest).position());
        for (UUID peer : CallManager.activePeers(nearest)) {
            var pos = view.players().get(peer);
            if (pos != null && !PrivacyManager.eitherBlocked(nearest, peer))
                send(api, packet, connection, sender, peer, pos.position().add(offset), view, delivered);
        }
    }

    private static void send(VoicechatServerApi api, MicrophonePacket packet, VoicechatConnection source,
                             UUID sender, UUID listenerId, Vec3 origin, VoicePositions.Snapshot view, Set<UUID> delivered) {
        if (sender.equals(listenerId) || delivered.contains(listenerId)
                || PrivacyManager.eitherBlocked(sender, listenerId)) return;
        VoicechatConnection listener = api.getConnectionOf(listenerId);
        if (listener == null || !listener.isConnected() || listener.isDisabled()) return;
        var sg = source.getGroup();
        var lg = listener.getGroup();
        if ((origin != null && lg != null) || (sg != null && lg != null && sg.getId().equals(lg.getId()))) return;
        var sourcePos = view.players().get(sender);
        var listenerPos = view.players().get(listenerId);
        if (sourcePos == null || listenerPos == null) return;
        double range = api.getVoiceChatDistance();
        if (sg == null && sourcePos.distanceTo(listenerPos) < range * range) return;
        if (origin == null) api.sendStaticSoundPacketTo(listener, packet.staticSoundPacketBuilder().build());
        else api.sendLocationalSoundPacketTo(listener, packet.locationalSoundPacketBuilder()
                .position(api.createPosition(origin.x, origin.y, origin.z)).distance(RANGE).build());
        delivered.add(listenerId);
    }
}
