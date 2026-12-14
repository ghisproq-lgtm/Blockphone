package dev.mchandy.voice;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.ServerPlayer;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;
import dev.mchandy.MCHandy;
import dev.mchandy.server.CallManager;
import net.minecraft.world.entity.Entity;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Ton im Anruf ueber Simple Voice Chat. Wird nur von Simple Voice Chat geladen,
 * ohne Simple Voice Chat bleibt diese Klasse unberuehrt.
 *
 * Wer im angenommenen Anruf spricht, wird bei allen anderen im Anruf direkt hoerbar
 * (wie ein Telefon, ohne Entfernung), auch im Gruppenanruf. Stehen zwei nah genug
 * beieinander oder sind in derselben Voice-Chat-Gruppe, hoeren sie sich ohnehin und es
 * wird nichts doppelt geschickt. Wer sich im Anruf stumm geschaltet hat, wird nicht
 * weitergeleitet; in der Naehe des Sprechers hoert man ihn wie immer ganz normal.
 */
@ForgeVoicechatPlugin
public class PhoneVoicePlugin implements VoicechatPlugin {

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    @Override
    public String getPluginId() {
        return MCHandy.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
        LOGGER.info("MC-Handy: Ton im Anruf ueber Simple Voice Chat aktiv");
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        if (sender == null) return;
        ServerPlayer senderPlayer = sender.getPlayer();
        UUID senderId = senderPlayer.getUuid();
        Set<UUID> peers = CallManager.activePeers(senderId);
        if (peers.isEmpty() || CallManager.isMuted(senderId)) return;

        VoicechatServerApi api = event.getVoicechat();
        StaticSoundPacket packet = null;
        for (UUID peerId : peers) {
            VoicechatConnection peer = api.getConnectionOf(peerId);
            if (peer == null || !peer.isConnected() || peer.isDisabled()) continue;
            if (hearEachOtherAnyway(api, sender, peer)) continue;
            if (packet == null) packet = event.getPacket().staticSoundPacketBuilder().build();
            api.sendStaticSoundPacketTo(peer, packet);
        }
    }

    private static boolean hearEachOtherAnyway(VoicechatServerApi api, VoicechatConnection a, VoicechatConnection b) {
        Group ga = a.getGroup();
        Group gb = b.getGroup();
        if (ga != null && gb != null && Objects.equals(ga.getId(), gb.getId())) return true;
        if (ga != null) return false; // in einer Gruppe hoert man Leute in der Naehe nicht immer
        if (a.getPlayer().getPlayer() instanceof Entity ea && b.getPlayer().getPlayer() instanceof Entity eb) {
            double range = api.getVoiceChatDistance();
            return ea.level() == eb.level() && ea.distanceToSqr(eb) < range * range * 0.8;
        }
        return false;
    }
}
