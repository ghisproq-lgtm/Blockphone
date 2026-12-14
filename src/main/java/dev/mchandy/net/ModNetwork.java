package dev.mchandy.net;

import dev.mchandy.net.Payloads.*;
import dev.mchandy.server.CallManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Meldet alle Nachrichten an. Client-Handler werden nur ueber Lambdas erreicht (sicher auf dem Server). */
public final class ModNetwork {
    private ModNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("8").optional(); // "8": Blockfeed (7: Radar mit echter Zeit; 6: Spiele; 5: Stativ; 4: Maps, Radar, Nicht stoeren, Blockieren); alte Versionen bekommen eine klare Meldung

        r.playToServer(CallRequest.TYPE, CallRequest.CODEC,
                (p, ctx) -> CallManager.onRequest((ServerPlayer) ctx.player(), p));
        r.playToServer(CallAnswer.TYPE, CallAnswer.CODEC,
                (p, ctx) -> CallManager.onAnswer((ServerPlayer) ctx.player(), p));
        r.playToServer(HangUp.TYPE, HangUp.CODEC,
                (p, ctx) -> CallManager.onHangUp((ServerPlayer) ctx.player(), p));
        r.playToServer(NotesSync.TYPE, NotesSync.CODEC,
                (p, ctx) -> CallManager.onNotes((ServerPlayer) ctx.player(), p));
        r.playToServer(CameraUse.TYPE, CameraUse.CODEC,
                (p, ctx) -> CallManager.onCamera((ServerPlayer) ctx.player(), p));
        r.playToServer(CallMedia.TYPE, CallMedia.CODEC,
                (p, ctx) -> CallManager.onMedia((ServerPlayer) ctx.player(), p));
        r.playToClient(CallEvent.TYPE, CallEvent.CODEC,
                (p, ctx) -> dev.mchandy.client.ClientCall.onEvent(p));
        r.playToServer(VideoUp.TYPE, VideoUp.CODEC,
                (p, ctx) -> CallManager.onVideo((ServerPlayer) ctx.player(), p));
        r.playToClient(VideoDown.TYPE, VideoDown.CODEC,
                (p, ctx) -> dev.mchandy.client.VideoCache.onFrame(p));

        r.playToServer(SendMessage.TYPE, SendMessage.CODEC,
                (p, ctx) -> dev.mchandy.server.MessageManager.onSend((ServerPlayer) ctx.player(), p));
        r.playToClient(IncomingMessage.TYPE, IncomingMessage.CODEC,
                (p, ctx) -> dev.mchandy.client.Messages.onIncoming(p));
        r.playToServer(PhotoChunk.TYPE, PhotoChunk.CODEC,
                (p, ctx) -> dev.mchandy.server.MessageManager.onPhotoChunk((ServerPlayer) ctx.player(), p));
        r.playToClient(IncomingPhoto.TYPE, IncomingPhoto.CODEC,
                (p, ctx) -> dev.mchandy.client.Messages.onIncomingPhoto(p));

        r.playToClient(CallStateMsg.TYPE, CallStateMsg.CODEC,
                (p, ctx) -> dev.mchandy.client.ClientCall.onState(p));
        r.playToClient(PartnerPose.TYPE, PartnerPose.CODEC,
                (p, ctx) -> dev.mchandy.client.ClientCall.onPose(p));
        r.playToClient(PhoneDisplay.TYPE, PhoneDisplay.CODEC,
                (p, ctx) -> dev.mchandy.client.ClientCall.onDisplay(p));
        r.playToClient(AppNotify.TYPE, AppNotify.CODEC,
                (p, ctx) -> dev.mchandy.api.client.PhoneApps.notify(p.app(), p.title(), p.text()));

        PrivacyPayloads.register(r); // Nicht stoeren, Blockieren (optionale Kanaele, gleiche Netzwerk-Version)
        RadarPayloads.register(r); // Radar-App (Standort teilen)
        TripodPayloads.register(r); // Stativ: wo das eigene Handy steht
        GamesPayloads.register(r); // Spiele-App (Bestenliste)
        FeedPayloads.register(r); // Blockfeed (Fotos posten, Herzen, Kommentare)
    }
}
