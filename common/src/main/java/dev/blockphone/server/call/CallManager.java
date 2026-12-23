package dev.blockphone.server.call;

import dev.blockphone.server.PrivacyManager;
import dev.blockphone.server.PhoneAdvancements;
import dev.blockphone.Blockphone;
import dev.blockphone.net.AvatarPose;
import dev.blockphone.net.Payloads;
import dev.blockphone.net.Payloads.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import dev.blockphone.net.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anrufe auf dem Server, auch Gruppenanrufe (bis {@link Payloads#MAX_MEMBERS} Leute). Der Server
 * entscheidet alles: wer wen anruft oder dazuholt, Annehmen, Ablehnen, Auflegen, verpasste Anrufe.
 *
 * Ein Anruf laeuft, solange mindestens zwei Leute drin sind. Ist nur noch einer drin, waehrend
 * noch jemand klingelt, wartet er auf diesen ("Ruft an"). Sonst ist der Anruf zu Ende.
 */
public final class CallManager {
    private CallManager() {}

    private static final long RING_TIMEOUT_MS = 30_000;

    private static final class Member {
        final UUID id;
        final String name;
        final UUID invitedBy;
        boolean joined;
        long invitedMs = System.currentTimeMillis();
        boolean muted, cameraOff;
        long speakerNoticeAt;

        Member(ServerPlayer p, boolean joined, UUID invitedBy) {
            this.id = p.getUUID();
            this.name = p.getGameProfile().getName();
            this.joined = joined;
            this.invitedBy = invitedBy;
        }

        Payloads.Member info() {
            return new Payloads.Member(id, name, !joined, muted, cameraOff);
        }
    }

    private static final class Call {
        final int id;
        final long createdMs = System.currentTimeMillis();
        long startMs;
        /** war schon einmal mit mindestens zwei Leuten verbunden */
        boolean active;
        final Map<UUID, Member> members = new LinkedHashMap<>();
        /** Schon gegangen, der Letzte hinten: Wer uebrig bleibt, soll noch sehen, mit wem der Anruf war. */
        final Map<UUID, Member> left = new LinkedHashMap<>();

        Call(int id) { this.id = id; }

        List<Member> joined() {
            List<Member> list = new ArrayList<>();
            for (Member m : members.values()) if (m.joined) list.add(m);
            return list;
        }

        int joinedCount() {
            int n = 0;
            for (Member m : members.values()) if (m.joined) n++;
            return n;
        }

        boolean hasRinging() {
            for (Member m : members.values()) if (!m.joined) return true;
            return false;
        }

        CallState stateFor(Member m) {
            if (!m.joined) return CallState.RINGING_IN;
            return joinedCount() >= 2 ? CallState.ACTIVE : CallState.RINGING_OUT;
        }

        /** Wichtigster anderer Teilnehmer: wer einlaedt (beim Klingeln), sonst der erste im Gespraech. */
        Member partnerFor(Member m) {
            if (!m.joined && m.invitedBy != null) {
                Member inviter = members.get(m.invitedBy);
                if (inviter != null && inviter != m) return inviter;
            }
            Member first = null;
            for (Member o : members.values()) {
                if (o == m) continue;
                if (o.joined) return o;
                if (first == null) first = o;
            }
            // Niemand mehr im Gespraech, der Anruf endet gerade: wer eingeladen hat, sonst wer zuletzt gegangen ist
            if (!m.joined && m.invitedBy != null && left.containsKey(m.invitedBy)) return left.get(m.invitedBy);
            if (first == null) {
                for (Member o : left.values()) if (!o.id.equals(m.id)) first = o;
            }
            return first;
        }

        /** Alle anderen Teilnehmer: der wichtigste zuerst, dann die im Gespraech, dann die, bei denen es klingelt. */
        List<Member> othersFor(Member m) {
            List<Member> list = new ArrayList<>();
            Member partner = partnerFor(m);
            if (partner != null) list.add(partner);
            for (Member o : members.values()) if (o != m && o != partner && o.joined) list.add(o);
            for (Member o : members.values()) if (o != m && o != partner && !o.joined) list.add(o);
            return list;
        }
    }

    /** Jeder Teilnehmer (im Gespraech oder angeklingelt) -> sein Anruf. */
    private static final Map<UUID, Call> CALLS = new HashMap<>();
    /** Leute im Gespraech -> die anderen im Gespraech. Auch von anderen Threads lesbar (Voice Chat). */
    private static final Map<UUID, Set<UUID>> ACTIVE_PEERS = new ConcurrentHashMap<>();
    private static final Set<UUID> SPEAKERS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> MUTED = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<Note>> NOTES = new HashMap<>();
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();
    private static int nextId = 1;
    private static int tick;

    public static boolean hasPhone(ServerPlayer p) {
        return p.getInventory().hasAnyMatching(s -> s.is(Blockphone.PHONE.get()))
                || dev.blockphone.tripod.TripodManager.hasPhoneOnTripod(p); // Handy auf dem Stativ: weiter erreichbar
    }

    private static boolean phoneInHand(ServerPlayer p) {
        return p.getMainHandItem().is(Blockphone.PHONE.get()) || p.getOffhandItem().is(Blockphone.PHONE.get());
    }

    private static boolean phoneInOffhand(ServerPlayer p) {
        return !p.getMainHandItem().is(Blockphone.PHONE.get()) && p.getOffhandItem().is(Blockphone.PHONE.get());
    }

    /** Die anderen im laufenden Gespraech (leer, wenn keins). Threadsicher. */
    public static Set<UUID> activePeers(UUID player) {
        return ACTIVE_PEERS.getOrDefault(player, Set.of());
    }

    /** true, wenn der Spieler sein Mikrofon im Anruf ausgeschaltet hat. Threadsicher. */
    public static boolean isMuted(UUID player) {
        return MUTED.contains(player);
    }

    // ------------------------------------------------------------ Senden

    private static List<Payloads.Member> infos(List<Member> members) {
        List<Payloads.Member> list = new ArrayList<>(members.size());
        for (Member m : members) list.add(m.info());
        return list;
    }

    private static void sendState(MinecraftServer server, Call c, Member m, CallState state) {
        ServerPlayer p = server.getPlayerList().getPlayer(m.id);
        if (p == null) return;
        Member partner = c.partnerFor(m);
        long elapsed = state == CallState.ACTIVE ? System.currentTimeMillis() - c.startMs : 0;
        PacketDistributor.sendToPlayer(p, new CallStateMsg(c.id, state,
                partner != null ? partner.id : m.id, partner != null ? partner.name : "", elapsed, infos(c.othersFor(m))));
    }

    /** Allen Teilnehmern ihren aktuellen Zustand schicken. */
    private static void broadcast(MinecraftServer server, Call c) {
        for (Member m : List.copyOf(c.members.values())) sendState(server, c, m, c.stateFor(m));
    }

    /** Einfacher Endzustand ohne Anruf (z. B. "Besetzt", bevor ein Anruf entsteht). */
    private static void sendSimple(ServerPlayer to, CallState state, UUID partner, String name) {
        PacketDistributor.sendToPlayer(to, new CallStateMsg(0, state, partner, name, 0, List.of()));
    }

    private static void event(MinecraftServer server, UUID to, byte kind, String name) {
        ServerPlayer p = server.getPlayerList().getPlayer(to);
        if (p != null) PacketDistributor.sendToPlayer(p, new CallEvent(kind, name));
    }

    /** Hinweis an alle, die (noch) im Gespraech sind. */
    private static void eventToJoined(MinecraftServer server, Call c, byte kind, String name, UUID except) {
        for (Member m : c.joined()) {
            if (!m.id.equals(except)) event(server, m.id, kind, name);
        }
    }

    // ------------------------------------------------------------ Teilnehmer

    private static void updatePeers(Call c) {
        List<Member> joined = c.joined();
        for (Member m : c.members.values()) ACTIVE_PEERS.remove(m.id);
        if (joined.size() < 2) return;
        for (Member m : joined) {
            Set<UUID> others = new HashSet<>();
            for (Member o : joined) if (o != m) others.add(o.id);
            ACTIVE_PEERS.put(m.id, Set.copyOf(others));
        }
    }

    /** Teilnehmer aus dem Anruf nehmen; er bekommt den Endzustand finalState. */
    private static void remove(MinecraftServer server, Call c, Member m, CallState finalState) {
        sendState(server, c, m, finalState); // vorher: Name und Teilnehmer stimmen noch
        c.members.remove(m.id);
        c.left.remove(m.id); // wieder ans Ende, falls jemand zweimal dabei war
        c.left.put(m.id, m);
        CALLS.remove(m.id, c);
        ACTIVE_PEERS.remove(m.id);
        MUTED.remove(m.id);
        SPEAKERS.remove(m.id);
        updatePeers(c);
    }

    /**
     * Nach dem Verlassen: weitermachen (mindestens zwei im Gespraech), warten (einer im Gespraech,
     * bei jemandem klingelt es noch) oder beenden. whyAlone = Endzustand fuer den Letzten, wenn
     * nie jemand angenommen hat (z. B. DECLINED oder MISSED).
     */
    private static void settle(MinecraftServer server, Call c, CallState whyAlone) {
        int joined = c.joinedCount();
        if (joined >= 2 || (joined == 1 && c.hasRinging())) {
            broadcast(server, c);
            return;
        }
        for (Member m : List.copyOf(c.members.values())) {
            CallState st = m.joined ? (c.active ? CallState.ENDED : whyAlone) : CallState.MISSED;
            remove(server, c, m, st);
        }
    }

    // ------------------------------------------------------------ Nachrichten vom Client

    /** Anrufen. Wer schon im Gespraech ist, holt damit eine weitere Person dazu (Gruppenanruf). */
    public static void onRequest(ServerPlayer from, CallRequest req) {
        if (!hasPhone(from) || req.target().equals(from.getUUID())) return;
        long now = System.nanoTime();
        Long previous = LAST_REQUEST.get(from.getUUID());
        if (previous != null && now - previous < 1_000_000_000L) return;
        LAST_REQUEST.put(from.getUUID(), now);
        MinecraftServer server = from.server;
        ServerPlayer target = server.getPlayerList().getPlayer(req.target());
        String targetName = target != null ? target.getGameProfile().getName() : "?";
        // Blockiert oder "Nicht stoeren": der Anrufer sieht nur "Nicht erreichbar"
        boolean reachable = target != null && target != from && hasPhone(target)
                && !PrivacyManager.refusesCall(from, target);
        if (target == null) MissedCalls.callToOffline(from, req.target()); // offline: beim Einloggen Mitteilung

        Call own = CALLS.get(from.getUUID());
        if (own != null) {
            Member me = own.members.get(from.getUUID());
            if (me == null || !me.joined) return; // erst annehmen
            if (!reachable) {
                event(server, from.getUUID(), CallEvent.UNAVAILABLE, targetName);
                return;
            }
            if (own.members.containsKey(target.getUUID())) return;
            if (PrivacyManager.blockedWithAny(target.getUUID(), own.members.keySet())) {
                event(server, from.getUUID(), CallEvent.UNAVAILABLE, targetName);
                return;
            }
            if (CALLS.containsKey(target.getUUID())) {
                event(server, from.getUUID(), CallEvent.BUSY, targetName);
                return;
            }
            if (own.members.size() >= Payloads.MAX_MEMBERS) {
                event(server, from.getUUID(), CallEvent.FULL, targetName);
                return;
            }
            Member m = new Member(target, false, from.getUUID());
            own.members.put(m.id, m);
            CALLS.put(m.id, own);
            broadcast(server, own);
            eventToJoined(server, own, CallEvent.INVITED, m.name, null);
            return;
        }

        if (!reachable) {
            sendSimple(from, CallState.UNAVAILABLE, req.target(), targetName);
            return;
        }
        if (CALLS.containsKey(target.getUUID())) {
            sendSimple(from, CallState.BUSY, target.getUUID(), targetName);
            return;
        }
        Call c = new Call(nextId++);
        Member caller = new Member(from, true, null);
        Member callee = new Member(target, false, from.getUUID());
        c.members.put(caller.id, caller);
        c.members.put(callee.id, callee);
        CALLS.put(caller.id, c);
        CALLS.put(callee.id, c);
        broadcast(server, c);
    }

    public static void onAnswer(ServerPlayer from, CallAnswer answer) {
        if (!hasPhone(from)) return;
        Call c = CALLS.get(from.getUUID());
        if (c == null || c.id != answer.callId()) return;
        Member m = c.members.get(from.getUUID());
        if (m == null || m.joined) return;
        MinecraftServer server = from.server;
        if (answer.accept()) {
            m.joined = true;
            if (!c.active && c.joinedCount() >= 2) {
                c.active = true;
                c.startMs = System.currentTimeMillis();
            }
            updatePeers(c);
            broadcast(server, c);
            eventToJoined(server, c, CallEvent.JOINED, m.name, m.id);
            awardJoined(server, c);
        } else {
            decline(server, c, m);
        }
    }

    /** Fortschritte fuer alle im Gespraech: erster Videoanruf, Gruppenanruf mit 6 Leuten. */
    private static void awardJoined(MinecraftServer server, Call c) {
        List<Member> joined = c.joined();
        if (joined.size() < 2) return;
        for (Member m : joined) {
            ServerPlayer p = server.getPlayerList().getPlayer(m.id);
            if (p == null) continue;
            PhoneAdvancements.award(p, PhoneAdvancements.FIRST_CALL);
            if (joined.size() >= PhoneAdvancements.GROUP_CALL_SIZE) PhoneAdvancements.award(p, PhoneAdvancements.GROUP_CALL);
        }
    }

    private static void decline(MinecraftServer server, Call c, Member m) {
        remove(server, c, m, CallState.ENDED);
        settle(server, c, CallState.DECLINED);
        eventToJoined(server, c, CallEvent.DECLINED, m.name, null);
    }

    public static void onHangUp(ServerPlayer from, HangUp hangUp) {
        Call c = CALLS.get(from.getUUID());
        if (c == null || c.id != hangUp.callId()) return;
        Member m = c.members.get(from.getUUID());
        if (m == null) return;
        MinecraftServer server = from.server;
        if (!m.joined) {
            decline(server, c, m);
            return;
        }
        remove(server, c, m, CallState.ENDED);
        settle(server, c, CallState.ENDED);
        eventToJoined(server, c, CallEvent.LEFT, m.name, null);
    }

    public static Set<UUID> speakerOwners() {
        return Set.copyOf(SPEAKERS);
    }

    public static boolean hasActiveAudio() {
        return !ACTIVE_PEERS.isEmpty();
    }

    public static boolean isSpeaker(UUID owner) { return SPEAKERS.contains(owner); }

    public static boolean anySpeaker() {
        return !SPEAKERS.isEmpty();
    }

    public static void onSpeaker(ServerPlayer from, CallSpeaker message) {
        UUID owner = from.getUUID();
        Call call = CALLS.get(owner);
        Set<UUID> peers = activePeers(owner);
        if (call == null || call.id != message.callId() || peers.isEmpty()) return;
        if (!message.enabled()) {
            SPEAKERS.remove(owner);
            return;
        }
        if (!dev.blockphone.Platform.loaded("voicechat") || !hasPhone(from) || !SPEAKERS.add(owner)) return;
        Member member = call.members.get(owner);
        long now = System.currentTimeMillis();
        if (now - member.speakerNoticeAt < 2000) return;
        member.speakerNoticeAt = now;
        var notice = net.minecraft.network.chat.Component.translatable("call.blockphone.speaker_notice", member.name);
        for (UUID peer : peers) {
            ServerPlayer listener = from.server.getPlayerList().getPlayer(peer);
            if (listener == null) continue;
            //? if >=26.4 {
            /*listener.sendOverlayMessage(notice);
            *///?} else {
            listener.displayClientMessage(notice, true);
            //?}
        }
    }

    /** Mikrofon / Kamera im Anruf an oder aus. */
    public static void onMedia(ServerPlayer from, CallMedia media) {
        if (!hasPhone(from)) return;
        Call c = CALLS.get(from.getUUID());
        Member m = c == null ? null : c.members.get(from.getUUID());
        if (m == null) return;
        boolean changed = m.muted != media.muted() || m.cameraOff != media.cameraOff();
        m.muted = media.muted();
        m.cameraOff = media.cameraOff();
        if (m.muted) MUTED.add(m.id);
        else MUTED.remove(m.id);
        if (changed) broadcast(from.server, c);
    }

    private static final Set<UUID> CAMERA = new HashSet<>();

    public static void onCamera(ServerPlayer from, CameraUse use) {
        if (!use.on()) CAMERA.remove(from.getUUID());
        else if (hasPhone(from)) CAMERA.add(from.getUUID());
    }

    public static void onNotes(ServerPlayer from, NotesSync sync) {
        if (!hasPhone(from)) return;
        NOTES.put(from.getUUID(), List.copyOf(sync.notes()));
    }

    // ------------------------------------------------------------ Kamerabilder

    private static final Map<UUID, Long> LAST_FRAME = new HashMap<>();
    private static final double VIEW_RANGE_SQ = 96 * 96;

    /** Ein Kamerabild, das gerade in Teilen ankommt. */
    private static final class FrameParts {
        final int frame;
        final byte[][] parts;
        int received;
        int bytes;

        FrameParts(int frame, int total) {
            this.frame = frame;
            this.parts = new byte[total][];
        }
    }

    private static final Map<UUID, FrameParts> FRAME_PARTS = new HashMap<>();

    /**
     * Kamerabild weiterleiten (ohne es zu entpacken): an alle anderen im Gespraech und an alle
     * Spieler in der Naehe eines Teilnehmers, damit sie es auf deren Handys sehen.
     * Hoechstens 20 Bilder pro Sekunde je Absender.
     */
    public static void onVideo(ServerPlayer from, VideoUp part) {
        if (!from.isAlive() || !hasPhone(from)) return;
        Call c = CALLS.get(from.getUUID());
        if (c == null) return;
        Member me = c.members.get(from.getUUID());
        if (me == null || !me.joined || me.cameraOff || c.joinedCount() < 2) return;
        if (part.total() < 1 || part.total() > Payloads.MAX_VIDEO_CHUNKS) return;
        if (part.index() < 0 || part.index() >= part.total() || part.data().length == 0) return;
        FrameParts fp = FRAME_PARTS.get(from.getUUID());
        if (fp == null || fp.frame != part.frame()) {
            if (part.index() != 0) return; // Anfang verpasst: auf das naechste Bild warten
            fp = new FrameParts(part.frame(), part.total());
            FRAME_PARTS.put(from.getUUID(), fp);
        }
        if (fp.parts.length != part.total() || fp.parts[part.index()] != null) return;
        fp.bytes += part.data().length;
        if (fp.bytes > Payloads.MAX_FRAME_BYTES) {
            FRAME_PARTS.remove(from.getUUID());
            return;
        }
        fp.parts[part.index()] = part.data();
        if (++fp.received < fp.parts.length) return;
        FRAME_PARTS.remove(from.getUUID());

        long now = System.currentTimeMillis();
        Long last = LAST_FRAME.get(from.getUUID());
        if (last != null && now - last < 50) return;
        LAST_FRAME.put(from.getUUID(), now);

        byte[] jpeg = new byte[fp.bytes];
        int pos = 0;
        for (byte[] p : fp.parts) {
            System.arraycopy(p, 0, jpeg, pos, p.length);
            pos += p.length;
        }
        List<ServerPlayer> others = new ArrayList<>();
        for (Member m : c.joined()) {
            if (m == me) continue;
            ServerPlayer p = from.server.getPlayerList().getPlayer(m.id);
            if (p != null) others.add(p);
        }
        VideoDown down = new VideoDown(from.getUUID(), jpeg, part.backCamera());
        for (ServerPlayer p : from.server.getPlayerList().getPlayers()) {
            if (p == from || PrivacyManager.eitherBlocked(from.getUUID(), p.getUUID())) continue;
            boolean send = others.contains(p) || near(p, from);
            for (int i = 0; !send && i < others.size(); i++) send = !PrivacyManager.eitherBlocked(p.getUUID(), others.get(i).getUUID()) && near(p, others.get(i));
            if (send) PacketDistributor.sendToPlayer(p, down);
        }
    }

    private static boolean near(ServerPlayer a, ServerPlayer b) {
        return a.level() == b.level() && a.distanceToSqr(b) < VIEW_RANGE_SQ;
    }

    // ------------------------------------------------------------ Ereignisse

    public static void onServerTick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        tick++;

        for (Call c : new HashSet<>(CALLS.values())) {
            for (Member m : List.copyOf(c.members.values())) {
                if (!c.members.containsKey(m.id)) continue;
                ServerPlayer participant = server.getPlayerList().getPlayer(m.id);
                boolean died = participant != null && !participant.isAlive();
                if (died || (tick % 10 == 0 && (participant == null || !hasPhone(participant)))) {
                    if (died) FRAME_PARTS.remove(m.id);
                    remove(server, c, m, CallState.ENDED);
                    settle(server, c, CallState.UNAVAILABLE);
                    eventToJoined(server, c, CallEvent.UNAVAILABLE, m.name, null);
                    continue;
                }
                if (m.joined || now - m.invitedMs <= RING_TIMEOUT_MS) continue;
                remove(server, c, m, CallState.MISSED);
                settle(server, c, CallState.MISSED);
                eventToJoined(server, c, CallEvent.NO_ANSWER, m.name, null);
            }
            List<Member> joined = c.joined();
            if (joined.size() < 2 || (joined.size() > 2 && tick % 2 != 0)) continue;
            for (Member a : joined) {
                ServerPlayer pa = server.getPlayerList().getPlayer(a.id);
                if (pa == null) continue;
                for (Member b : joined) {
                    if (a == b) continue;
                    ServerPlayer pb = server.getPlayerList().getPlayer(b.id);
                    if (pb != null) PacketDistributor.sendToPlayer(pa, new PartnerPose(b.id, AvatarPose.of(pb, 1f, phoneInOffhand(pb))));
                }
            }
        }

        dev.blockphone.server.call.voice.VoicePositions.capture(server);
        if (tick % 2 == 0) {
            for (ServerPlayer p : new ArrayList<>(server.getPlayerList().getPlayers())) {
                if (phoneInHand(p)) {
                    PacketDistributor.sendToPlayersTrackingEntity(p, displayOf(server, p));
                }
            }
        }
    }

    private static PhoneDisplay displayOf(MinecraftServer server, ServerPlayer p) {
        List<Note> notes = NOTES.getOrDefault(p.getUUID(), List.of());
        boolean camera = CAMERA.contains(p.getUUID());
        Call c = CALLS.get(p.getUUID());
        Member me = c == null ? null : c.members.get(p.getUUID());
        if (me == null) {
            return new PhoneDisplay(p.getUUID(), CallState.NONE, 0, List.of(), notes, camera);
        }
        CallState state = c.stateFor(me);
        long now = System.currentTimeMillis();
        long elapsed = state == CallState.ACTIVE ? now - c.startMs : now - c.createdMs;
        List<Peer> peers = new ArrayList<>();
        for (Member o : c.othersFor(me)) {
            ServerPlayer op = server.getPlayerList().getPlayer(o.id);
            AvatarPose pose = op != null ? AvatarPose.of(op, 1f, phoneInOffhand(op)) : AvatarPose.NEUTRAL;
            peers.add(new Peer(o.info(), pose));
        }
        return new PhoneDisplay(p.getUUID(), state, elapsed, peers, notes, camera);
    }

    public static void onLogout(ServerPlayer p) {
        LAST_REQUEST.remove(p.getUUID());
        NOTES.remove(p.getUUID());
        CAMERA.remove(p.getUUID());
        LAST_FRAME.remove(p.getUUID());
        FRAME_PARTS.remove(p.getUUID());
        Call c = CALLS.get(p.getUUID());
        Member m = c == null ? null : c.members.get(p.getUUID());
        if (m == null) return;
        boolean wasJoined = m.joined;
        if (!wasJoined && m.invitedBy != null) {
            // klingelte noch: als verpassten Anruf fuer das naechste Einloggen merken
            Member inviter = c.members.get(m.invitedBy);
            if (inviter != null) MissedCalls.rangWhileLeaving(p.server, m.id, inviter.id, inviter.name);
        }
        remove(p.server, c, m, CallState.ENDED);
        settle(p.server, c, wasJoined ? CallState.ENDED : CallState.UNAVAILABLE);
        eventToJoined(p.server, c, wasJoined ? CallEvent.LEFT : CallEvent.UNAVAILABLE, m.name, null);
    }

    public static void onServerStopped() {
        LAST_REQUEST.clear();
        dev.blockphone.server.call.voice.VoicePositions.clear();
        CALLS.clear();
        ACTIVE_PEERS.clear();
        MUTED.clear();
        SPEAKERS.clear();
        CAMERA.clear();
        NOTES.clear();
        LAST_FRAME.clear();
        FRAME_PARTS.clear();
    }
}
