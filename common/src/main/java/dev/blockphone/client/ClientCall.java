package dev.blockphone.client;

import dev.blockphone.net.AvatarPose;
import dev.blockphone.net.Payloads;
import dev.blockphone.net.Payloads.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvents;
import dev.blockphone.net.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Anrufzustand auf dem Client (auch Gruppenanrufe) und die Handy-Anzeigen anderer Spieler. */
public final class ClientCall {
    private ClientCall() {}

    private static final long FINAL_SHOW_MS = 3000;
    private static final long NOTICE_MS = 3500;

    private static int callId;
    private static boolean minimized;

    static boolean minimized() { return minimized && state().isLive(); }
    static void minimize(boolean value) { minimized = value && state().isLive(); }

    private static CallState state = CallState.NONE;
    private static UUID partner;
    private static String partnerName = "";
    private static long startMs;
    private static long finalUntil;
    /** Alle anderen Teilnehmer, der wichtigste zuerst. */
    private static List<Member> members = List.of();
    private static boolean muted, cameraOff, speaker;

    private static String notice;
    private static long noticeUntil;

    /** Haltung eines anderen Teilnehmers, weich zwischen zwei Meldungen des Servers. */
    private static final class PoseTrack {
        AvatarPose prev = AvatarPose.NEUTRAL, cur = AvatarPose.NEUTRAL;
        long time;

        AvatarPose get() {
            float t = Math.min(1f, (System.currentTimeMillis() - time) / 50f);
            return prev.lerp(cur, t);
        }
    }

    private static final Map<UUID, PoseTrack> POSES = new HashMap<>();

    /** Anzeige eines anderen Spielers, mit Zeitpunkt fuer die Interpolation der Haltungen. */
    public record Display(PhoneDisplay msg, Map<UUID, AvatarPose> prevPoses, long receivedMs, long startMs) {
        public AvatarPose pose(UUID who) {
            for (Peer p : msg.peers()) {
                if (!p.member().id().equals(who)) continue;
                AvatarPose prev = prevPoses.getOrDefault(who, p.pose());
                float t = Math.min(1f, (System.currentTimeMillis() - receivedMs) / 100f);
                return prev.lerp(p.pose(), t);
            }
            return AvatarPose.NEUTRAL;
        }
    }

    private static final Map<UUID, Display> DISPLAYS = new HashMap<>();

    // ------------------------------------------------------------ Empfangen

    public static void onState(CallStateMsg msg) {
        CallState old = state();
        boolean newCall = msg.callId() != callId || !old.isLive();
        callId = msg.callId();
        partner = msg.partner();
        partnerName = msg.partnerName();
        members = List.copyOf(msg.members());
        startMs = System.currentTimeMillis() - msg.elapsedMs();
        state = msg.state();
        if (newCall) {
            minimized = false;
            speaker = false;
        }
        if (state.isLive() && newCall) {
            SelfieCamera.resetAngle();
            muted = false;
            cameraOff = false;
            POSES.clear();
            notice = null;
        }
        if (state.isFinal()) {
            finalUntil = System.currentTimeMillis() + FINAL_SHOW_MS;
            if (state == CallState.MISSED && old == CallState.RINGING_IN) {
                PhoneNotifications.missedCall(title());
            }
        }
    }

    public static void onPose(PartnerPose msg) {
        PoseTrack t = POSES.computeIfAbsent(msg.who(), id -> new PoseTrack());
        t.prev = t.get();
        t.cur = msg.pose();
        t.time = System.currentTimeMillis();
    }

    public static void onDisplay(PhoneDisplay msg) {
        Display old = DISPLAYS.get(msg.holder());
        Map<UUID, AvatarPose> prev = new HashMap<>();
        for (Peer p : msg.peers()) {
            UUID id = p.member().id();
            prev.put(id, old != null ? old.pose(id) : p.pose());
        }
        long start = System.currentTimeMillis() - msg.elapsedMs();
        DISPLAYS.put(msg.holder(), new Display(msg, prev, System.currentTimeMillis(), start));
    }

    /** Kurzer Hinweis im Anruf ("Tester5 ist beigetreten"), mit einem leisen Ton. */
    public static void onEvent(CallEvent e) {
        String key = switch (e.kind()) {
            case CallEvent.JOINED -> "call.blockphone.event.joined";
            case CallEvent.LEFT -> "call.blockphone.event.left";
            case CallEvent.DECLINED -> "call.blockphone.event.declined";
            case CallEvent.BUSY -> "call.blockphone.event.busy";
            case CallEvent.UNAVAILABLE -> "call.blockphone.event.unavailable";
            case CallEvent.NO_ANSWER -> "call.blockphone.event.no_answer";
            case CallEvent.FULL -> "call.blockphone.event.full";
            case CallEvent.INVITED -> "call.blockphone.event.invited";
            default -> null;
        };
        if (key == null) return;
        notice = I18n.get(key, e.name());
        noticeUntil = System.currentTimeMillis() + NOTICE_MS;
        float pitch = e.kind() == CallEvent.JOINED ? 1.6f : e.kind() == CallEvent.INVITED ? 1.3f : 0.8f;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 0.5f));
    }

    public static void reset() {
        state = CallState.NONE;
        callId = 0;
        minimized = false;
        partner = null;
        partnerName = "";
        members = List.of();
        muted = false;
        cameraOff = false;
        speaker = false;
        notice = null;
        POSES.clear();
        DISPLAYS.clear();
    }

    // ------------------------------------------------------------ Abfragen

    public static CallState state() {
        if (state.isFinal() && System.currentTimeMillis() > finalUntil) {
            state = CallState.NONE;
            members = List.of();
        }
        return state;
    }

    public static int callId() { return callId; }
    public static UUID partner() { return partner; }
    public static String partnerName() { return partnerName; }
    public static long startMs() { return startMs; }

    /** Alle anderen Teilnehmer (im Gespraech und angeklingelt), der wichtigste zuerst. */
    public static List<Member> members() {
        state();
        return members;
    }

    /** Die anderen, die schon im Gespraech sind. */
    public static List<Member> joined() {
        List<Member> list = new ArrayList<>();
        for (Member m : members()) if (!m.ringing()) list.add(m);
        return list;
    }

    /** true bei mehr als einer anderen Person im Anruf. */
    public static boolean isGroup() {
        return members().size() >= 2;
    }

    /** Name fuer die Anzeige: eine Person oder "A, B, C" (bei vielen "A, B +2"). */
    public static String title() {
        List<Member> list = members();
        if (list.size() <= 1) return partnerName;
        return groupTitle(list.stream().map(Member::name).toList());
    }

    static String groupTitle(List<String> names) {
        if (names.size() <= 3) return String.join(", ", names);
        return String.join(", ", names.subList(0, 2)) + " +" + (names.size() - 2);
    }

    /** Noch Platz fuer eine weitere Person? */
    public static boolean canInvite() {
        return state() == CallState.ACTIVE && members().size() + 1 < Payloads.MAX_MEMBERS;
    }

    public static boolean isMember(UUID id) {
        for (Member m : members()) if (m.id().equals(id)) return true;
        return false;
    }

    public static AvatarPose pose(UUID who) {
        PoseTrack t = who == null ? null : POSES.get(who);
        return t == null ? AvatarPose.NEUTRAL : t.get();
    }

    public static AvatarPose partnerPose() {
        return pose(partner);
    }

    public static boolean isMuted() { return muted; }
    public static boolean isCameraOff() { return cameraOff; }

    /** Hinweis im Anruf oder null. */
    public static String notice() {
        if (notice == null || System.currentTimeMillis() > noticeUntil) return null;
        return notice;
    }

    /** Anzeige eines anderen Spielers oder null, wenn sie veraltet ist. */
    public static Display display(UUID holder) {
        Display d = DISPLAYS.get(holder);
        if (d == null) return null;
        if (System.currentTimeMillis() - d.receivedMs() > 2000) {
            DISPLAYS.remove(holder);
            return null;
        }
        return d;
    }

    // ------------------------------------------------------------ Senden

    /** Anrufen; im laufenden Gespraech wird die Person dazugeholt (Gruppenanruf). */
    public static void call(UUID target) {
        send(new CallRequest(target));
    }

    public static void accept() {
        if (state() == CallState.RINGING_IN) send(new CallAnswer(callId, true));
    }

    /** Ablehnen, wenn es klingelt, sonst auflegen. */
    public static void declineOrHangUp() {
        CallState s = state();
        if (s == CallState.RINGING_IN) send(new CallAnswer(callId, false));
        else if (s == CallState.RINGING_OUT || s == CallState.ACTIVE) send(new HangUp(callId));
    }

    public static void setMuted(boolean on) {
        muted = on;
        sendMedia();
    }

    public static void setCameraOff(boolean on) {
        cameraOff = on;
        sendMedia();
    }

    public static boolean canUseSpeaker() {
        return state() == CallState.ACTIVE && dev.blockphone.Platform.loaded("voicechat")
                && PacketDistributor.canSendToServer(CallSpeaker.TYPE);
    }

    public static boolean speakerEnabled() {
        return state() == CallState.ACTIVE && speaker;
    }

    public static void toggleSpeaker() {
        if (!canUseSpeaker()) return;
        speaker = !speaker;
        send(new CallSpeaker(callId, speaker));
    }

    private static void sendMedia() {
        if (state().isLive()) send(new CallMedia(muted, cameraOff));
    }

    /** Foto-Modus an/aus melden (andere sehen das Handy hochgehalten). */
    public static void cameraMode(boolean on) {
        send(new CameraUse(on));
    }

    public static void syncNotes(List<Note> notes) {
        send(new NotesSync(notes));
    }

    public static boolean serverHasMod() {
        var conn = Minecraft.getInstance().getConnection();
        return conn != null && PacketDistributor.canSendToServer(CallRequest.TYPE);
    }

    private static void send(CustomPacketPayload payload) {
        if (serverHasMod()) PacketDistributor.sendToServer(payload);
    }
}
