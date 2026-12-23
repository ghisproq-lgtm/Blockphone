package dev.blockphone.server.call.voice;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import dev.blockphone.Blockphone;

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
        return Blockphone.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
        LOGGER.info("Blockphone: call audio via Simple Voice Chat active");
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        if (sender != null) Speakerphone.forward(event.getVoicechat(), sender, event.getPacket());
    }
}
