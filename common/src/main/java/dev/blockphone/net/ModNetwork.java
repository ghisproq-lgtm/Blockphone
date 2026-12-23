package dev.blockphone.net;

import dev.blockphone.net.Payloads.*;
import dev.blockphone.server.call.CallManager;

/** Meldet alle Nachrichten an. Client-Handler werden nur ueber Lambdas erreicht (sicher auf dem Server). */
public final class ModNetwork {
    public static final String VERSION = "11";
    private ModNetwork() {}

    public static void register(PayloadRegistrar r) {

        r.playToServer(CallRequest.TYPE, CallRequest.CODEC,
                (p, ctx) -> CallManager.onRequest(ctx, p));
        r.playToServer(CallAnswer.TYPE, CallAnswer.CODEC,
                (p, ctx) -> CallManager.onAnswer(ctx, p));
        r.playToServer(HangUp.TYPE, HangUp.CODEC,
                (p, ctx) -> CallManager.onHangUp(ctx, p));
        r.playToServer(NotesSync.TYPE, NotesSync.CODEC,
                (p, ctx) -> CallManager.onNotes(ctx, p));
        r.playToServer(CameraUse.TYPE, CameraUse.CODEC,
                (p, ctx) -> CallManager.onCamera(ctx, p));
        r.playToServer(CallSpeaker.TYPE, CallSpeaker.CODEC, (p, ctx) -> CallManager.onSpeaker(ctx, p));
        r.playToServer(CallMedia.TYPE, CallMedia.CODEC,
                (p, ctx) -> CallManager.onMedia(ctx, p));
        r.playToClient(CallEvent.TYPE, CallEvent.CODEC,
                (p, ctx) -> dev.blockphone.client.ClientCall.onEvent(p));
        r.playToServer(VideoUp.TYPE, VideoUp.CODEC,
                (p, ctx) -> CallManager.onVideo(ctx, p));
        r.playToClient(VideoDown.TYPE, VideoDown.CODEC,
                (p, ctx) -> dev.blockphone.client.VideoCache.onFrame(p));

        r.playToServer(SendMessage.TYPE, SendMessage.CODEC,
                (p, ctx) -> dev.blockphone.server.MessageManager.onSend(ctx, p));
        r.playToClient(IncomingMessage.TYPE, IncomingMessage.CODEC,
                (p, ctx) -> dev.blockphone.client.Messages.onIncoming(p));
        r.playToServer(PhotoChunk.TYPE, PhotoChunk.CODEC,
                (p, ctx) -> dev.blockphone.server.MessageManager.onPhotoChunk(ctx, p));
        r.playToClient(IncomingPhoto.TYPE, IncomingPhoto.CODEC,
                (p, ctx) -> dev.blockphone.client.Messages.onIncomingPhoto(p));

        r.playToClient(CallStateMsg.TYPE, CallStateMsg.CODEC,
                (p, ctx) -> dev.blockphone.client.ClientCall.onState(p));
        r.playToClient(PartnerPose.TYPE, PartnerPose.CODEC,
                (p, ctx) -> dev.blockphone.client.ClientCall.onPose(p));
        r.playToClient(PhoneDisplay.TYPE, PhoneDisplay.CODEC,
                (p, ctx) -> dev.blockphone.client.ClientCall.onDisplay(p));
        r.playToClient(AppNotify.TYPE, AppNotify.CODEC,
                (p, ctx) -> dev.blockphone.api.client.PhoneApps.notify(p.app(), p.title(), p.text()));

        r.playToClient(ServerFeatureFlags.TYPE, ServerFeatureFlags.CODEC,
                (p, ctx) -> dev.blockphone.client.ServerFeatures.update(p));

        PrivacyPayloads.register(r); // Nicht stoeren, Blockieren (optionale Kanaele, gleiche Netzwerk-Version)
        RadarPayloads.register(r); // Radar-App (Standort teilen)
        TripodPayloads.register(r); // Stativ: wo das eigene Handy steht
        GamesPayloads.register(r); // Spiele-App (Bestenliste)
        FeedPayloads.register(r); // Blockfeed (Fotos posten, Herzen, Kommentare)
        TotemPayloads.register(r); // Totem im Handy (einsetzen, herausnehmen)
        MissedCallPayloads.register(r); // verpasste Anrufe, waehrend man offline war
    }
}
