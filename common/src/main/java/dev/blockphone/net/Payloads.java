package dev.blockphone.net;

import dev.blockphone.Blockphone;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Alle Netzwerk-Nachrichten des Handys. */
public final class Payloads {
    private Payloads() {}

    public static final int MAX_TEXT = 200;

    public enum CallState {
        NONE, RINGING_OUT, RINGING_IN, ACTIVE, ENDED, BUSY, DECLINED, MISSED, UNAVAILABLE;

        public boolean isFinal() {
            return this == ENDED || this == BUSY || this == DECLINED || this == MISSED || this == UNAVAILABLE;
        }

        public boolean isLive() {
            return this == RINGING_OUT || this == RINGING_IN || this == ACTIVE;
        }
    }

    /**
     * Eine Mitteilung, wie sie auf dem Bildschirm steht. type 0 = Nachricht, 1 = verpasster Anruf,
     * 2 = Mitteilung einer App (app = Name der App, color = Farbe des Symbols).
     */
    public record Note(byte type, String title, String text, String time, String app, int color) {
        public static final byte MESSAGE = 0, CALL = 1, APP = 2;

        public Note(byte type, String title, String text, String time) {
            this(type, title, text, time, "", 0);
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeByte(type);
            buf.writeUtf(cut(title), MAX_TEXT);
            buf.writeUtf(cut(text), MAX_TEXT);
            buf.writeUtf(cut(time), 16);
            buf.writeUtf(cut(app, 64), 64);
            buf.writeInt(color);
        }

        public static Note read(FriendlyByteBuf buf) {
            return new Note(buf.readByte(), buf.readUtf(MAX_TEXT), buf.readUtf(MAX_TEXT), buf.readUtf(16),
                    buf.readUtf(64), buf.readInt());
        }
    }

    static String cut(String s) {
        if (s == null) return "";
        return s.length() > MAX_TEXT / 2 ? s.substring(0, MAX_TEXT / 2) : s;
    }

    static String cut(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    static void writeNotes(FriendlyByteBuf buf, List<Note> notes) {
        int n = Math.min(3, notes.size());
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) notes.get(i).write(buf);
    }

    static List<Note> readNotes(FriendlyByteBuf buf) {
        int n = Math.min(3, buf.readVarInt());
        List<Note> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(Note.read(buf));
        return list;
    }

    /** Hoechstzahl Teilnehmer eines Anrufs (Gruppen-FaceTime), mit dem Anrufer. */
    public static final int MAX_MEMBERS = 6;

    /**
     * Ein anderer Teilnehmer eines Anrufs. ringing = eingeladen, hat noch nicht angenommen.
     * muted = hat sein Mikrofon im Anruf aus, cameraOff = schickt kein Kamerabild.
     */
    public record Member(UUID id, String name, boolean ringing, boolean muted, boolean cameraOff) {
        void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(cut(name, 32), 32);
            buf.writeBoolean(ringing);
            buf.writeBoolean(muted);
            buf.writeBoolean(cameraOff);
        }

        static Member read(FriendlyByteBuf buf) {
            return new Member(buf.readUUID(), buf.readUtf(32), buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
        }
    }

    /** Teilnehmer mit Haltung (fuer das Ersatzbild, wenn kein Kamerabild da ist). */
    public record Peer(Member member, AvatarPose pose) {}

    private static int readCount(FriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new io.netty.handler.codec.DecoderException("Blockphone: too many entries: " + n);
        return n;
    }

    static void writeMembers(FriendlyByteBuf buf, List<Member> members) {
        int n = Math.min(MAX_MEMBERS, members.size());
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) members.get(i).write(buf);
    }

    static List<Member> readMembers(FriendlyByteBuf buf) {
        int n = readCount(buf, MAX_MEMBERS);
        List<Member> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(Member.read(buf));
        return list;
    }

    static void writePeers(FriendlyByteBuf buf, List<Peer> peers) {
        int n = Math.min(MAX_MEMBERS, peers.size());
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            peers.get(i).member().write(buf);
            peers.get(i).pose().write(buf);
        }
    }

    static List<Peer> readPeers(FriendlyByteBuf buf) {
        int n = readCount(buf, MAX_MEMBERS);
        List<Peer> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(new Peer(Member.read(buf), AvatarPose.read(buf)));
        return list;
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, name));
    }

    // ------------------------------------------------------------ Client -> Server

    public record CallRequest(UUID target) implements CustomPacketPayload {
        public static final Type<CallRequest> TYPE = typeOf("call_request");
        public static final StreamCodec<FriendlyByteBuf, CallRequest> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeUUID(p.target), buf -> new CallRequest(buf.readUUID()));

        @Override public Type<CallRequest> type() { return TYPE; }
    }

    public record CallAnswer(int callId, boolean accept) implements CustomPacketPayload {
        public static final Type<CallAnswer> TYPE = typeOf("call_answer");
        public static final StreamCodec<FriendlyByteBuf, CallAnswer> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.callId); buf.writeBoolean(p.accept); },
                buf -> new CallAnswer(buf.readVarInt(), buf.readBoolean()));

        @Override public Type<CallAnswer> type() { return TYPE; }
    }

    public record HangUp(int callId) implements CustomPacketPayload {
        public static final Type<HangUp> TYPE = typeOf("hang_up");
        public static final StreamCodec<FriendlyByteBuf, HangUp> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeVarInt(p.callId), buf -> new HangUp(buf.readVarInt()));

        @Override public Type<HangUp> type() { return TYPE; }
    }

    /** Die neuesten Mitteilungen des Spielers, damit andere sie auf seinem Handy sehen. */
    public record NotesSync(List<Note> notes) implements CustomPacketPayload {
        public static final Type<NotesSync> TYPE = typeOf("notes_sync");
        public static final StreamCodec<FriendlyByteBuf, NotesSync> CODEC = StreamCodec.of(
                (buf, p) -> writeNotes(buf, p.notes), buf -> new NotesSync(readNotes(buf)));

        @Override public Type<NotesSync> type() { return TYPE; }
    }

    /** Der Spieler ist im Foto-Modus (andere sehen ihn das Handy hochhalten). */
    public record CameraUse(boolean on) implements CustomPacketPayload {
        public static final Type<CameraUse> TYPE = typeOf("camera_use");
        public static final StreamCodec<FriendlyByteBuf, CameraUse> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeBoolean(p.on), buf -> new CameraUse(buf.readBoolean()));

        @Override public Type<CameraUse> type() { return TYPE; }
    }

    /** Schaltet den lokalen Lautsprecher fuer genau diesen Anruf. */
    public record CallSpeaker(int callId, boolean enabled) implements CustomPacketPayload {
        public static final Type<CallSpeaker> TYPE = typeOf("call_speaker");
        public static final StreamCodec<FriendlyByteBuf, CallSpeaker> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.callId); buf.writeBoolean(p.enabled); },
                buf -> new CallSpeaker(buf.readVarInt(), buf.readBoolean()));

        @Override public Type<CallSpeaker> type() { return TYPE; }
    }

    /** Mikrofon im Anruf aus (muted) und Kamera aus (cameraOff), damit die anderen das sehen. */
    public record CallMedia(boolean muted, boolean cameraOff) implements CustomPacketPayload {
        public static final Type<CallMedia> TYPE = typeOf("call_media");
        public static final StreamCodec<FriendlyByteBuf, CallMedia> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeBoolean(p.muted); buf.writeBoolean(p.cameraOff); },
                buf -> new CallMedia(buf.readBoolean(), buf.readBoolean()));

        @Override public Type<CallMedia> type() { return TYPE; }
    }

    /** Hoechstgroesse eines Kamerabilds (JPEG). Groessere Bilder werden in Teilen hochgeladen. */
    public static final int MAX_FRAME_BYTES = 160_000;
    public static final int VIDEO_CHUNK = 28_000;
    public static final int MAX_VIDEO_CHUNKS = (MAX_FRAME_BYTES + VIDEO_CHUNK - 1) / VIDEO_CHUNK;

    /** Ein Teil eines Kamerabilds (JPEG) des Absenders. frame zaehlt die Bilder hoch. */
    public record VideoUp(int frame, int index, int total, boolean backCamera, byte[] data) implements CustomPacketPayload {
        public static final Type<VideoUp> TYPE = typeOf("video_up");
        public static final StreamCodec<FriendlyByteBuf, VideoUp> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.frame);
                    buf.writeVarInt(p.index);
                    buf.writeVarInt(p.total);
                    buf.writeBoolean(p.backCamera);
                    buf.writeByteArray(p.data);
                },
                buf -> new VideoUp(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
                        buf.readByteArray(VIDEO_CHUNK)));

        @Override public Type<VideoUp> type() { return TYPE; }
    }

    // ------------------------------------------------------------ Server -> Client

    /** Ein Kamerabild eines anderen Spielers, vom Server weitergeleitet. */
    public record VideoDown(UUID sender, byte[] jpeg, boolean backCamera) implements CustomPacketPayload {
        public static final Type<VideoDown> TYPE = typeOf("video_down");
        public static final StreamCodec<FriendlyByteBuf, VideoDown> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.sender); buf.writeByteArray(p.jpeg); buf.writeBoolean(p.backCamera); },
                buf -> new VideoDown(buf.readUUID(), buf.readByteArray(MAX_FRAME_BYTES), buf.readBoolean()));

        @Override public Type<VideoDown> type() { return TYPE; }
    }

    /**
     * Anrufzustand fuer einen Teilnehmer. partner = wichtigster anderer Teilnehmer (wer einlaedt,
     * sonst der erste im Gespraech), members = alle anderen Teilnehmer, partner zuerst.
     */
    public record CallStateMsg(int callId, CallState state, UUID partner, String partnerName, long elapsedMs,
                               List<Member> members) implements CustomPacketPayload {
        public static final Type<CallStateMsg> TYPE = typeOf("call_state");
        public static final StreamCodec<FriendlyByteBuf, CallStateMsg> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.callId);
                    buf.writeEnum(p.state);
                    buf.writeUUID(p.partner);
                    buf.writeUtf(cut(p.partnerName), MAX_TEXT);
                    buf.writeVarLong(p.elapsedMs);
                    writeMembers(buf, p.members);
                },
                buf -> new CallStateMsg(buf.readVarInt(), buf.readEnum(CallState.class), buf.readUUID(),
                        buf.readUtf(MAX_TEXT), buf.readVarLong(), readMembers(buf)));

        @Override public Type<CallStateMsg> type() { return TYPE; }
    }

    /** Haltung eines anderen Teilnehmers im Gespraech (fuer das Ersatzbild). */
    public record PartnerPose(UUID who, AvatarPose pose) implements CustomPacketPayload {
        public static final Type<PartnerPose> TYPE = typeOf("partner_pose");
        public static final StreamCodec<FriendlyByteBuf, PartnerPose> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.who); p.pose.write(buf); },
                buf -> new PartnerPose(buf.readUUID(), AvatarPose.read(buf)));

        @Override public Type<PartnerPose> type() { return TYPE; }
    }

    /** Was auf dem Handy eines Spielers zu sehen ist, fuer alle, die ihn sehen. */
    public record PhoneDisplay(UUID holder, CallState state, long elapsedMs, List<Peer> peers,
                               List<Note> notes, boolean camera) implements CustomPacketPayload {
        public static final Type<PhoneDisplay> TYPE = typeOf("phone_display");
        public static final StreamCodec<FriendlyByteBuf, PhoneDisplay> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.holder);
                    buf.writeEnum(p.state);
                    buf.writeVarLong(p.elapsedMs);
                    writePeers(buf, p.peers);
                    writeNotes(buf, p.notes);
                    buf.writeBoolean(p.camera);
                },
                buf -> new PhoneDisplay(buf.readUUID(), buf.readEnum(CallState.class), buf.readVarLong(),
                        readPeers(buf), readNotes(buf), buf.readBoolean()));

        @Override public Type<PhoneDisplay> type() { return TYPE; }
    }

    /** Kurzer Hinweis im laufenden Anruf, z. B. "Tester5 ist beigetreten". */
    public record CallEvent(byte kind, String name) implements CustomPacketPayload {
        public static final byte JOINED = 0, LEFT = 1, DECLINED = 2, BUSY = 3, UNAVAILABLE = 4, NO_ANSWER = 5,
                FULL = 6, INVITED = 7;
        public static final Type<CallEvent> TYPE = typeOf("call_event");
        public static final StreamCodec<FriendlyByteBuf, CallEvent> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeByte(p.kind); buf.writeUtf(cut(p.name, 32), 32); },
                buf -> new CallEvent(buf.readByte(), buf.readUtf(32)));

        @Override public Type<CallEvent> type() { return TYPE; }
    }

    // ------------------------------------------------------------ Nachrichten-App

    public static final int MAX_MESSAGE = 256;

    /** C2S: Textnachricht an einen Spieler. */
    public record SendMessage(UUID to, String text) implements CustomPacketPayload {
        public static final Type<SendMessage> TYPE = typeOf("send_message");
        public static final StreamCodec<FriendlyByteBuf, SendMessage> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.to); buf.writeUtf(p.text, MAX_MESSAGE); },
                buf -> new SendMessage(buf.readUUID(), buf.readUtf(MAX_MESSAGE)));

        @Override public Type<SendMessage> type() { return TYPE; }
    }

    /** S2C: eingegangene Textnachricht. time = Absendezeit (ms seit 1970). */
    public record IncomingMessage(UUID from, String name, String text, long time) implements CustomPacketPayload {
        public static final Type<IncomingMessage> TYPE = typeOf("incoming_message");
        public static final StreamCodec<FriendlyByteBuf, IncomingMessage> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.from); buf.writeUtf(p.name, 64); buf.writeUtf(p.text, MAX_MESSAGE); buf.writeLong(p.time); },
                buf -> new IncomingMessage(buf.readUUID(), buf.readUtf(64), buf.readUtf(MAX_MESSAGE), buf.readLong()));

        @Override public Type<IncomingMessage> type() { return TYPE; }
    }

    // ------------------------------------------------------------ Fotos in Nachrichten

    /** Groesse eines Teilstuecks (Pakete vom Spieler zum Server duerfen hoechstens ~32 KB haben). */
    public static final int PHOTO_CHUNK = 28_000;
    public static final int MAX_PHOTO_BYTES = 600_000;
    public static final int MAX_PHOTO_CHUNKS = (MAX_PHOTO_BYTES + PHOTO_CHUNK - 1) / PHOTO_CHUNK;

    /** C2S: ein Teil eines Fotos (JPEG) an einen Spieler. */
    public record PhotoChunk(UUID to, int transfer, int index, int total, byte[] data) implements CustomPacketPayload {
        public static final Type<PhotoChunk> TYPE = typeOf("photo_chunk");
        public static final StreamCodec<FriendlyByteBuf, PhotoChunk> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.to);
                    buf.writeVarInt(p.transfer);
                    buf.writeVarInt(p.index);
                    buf.writeVarInt(p.total);
                    buf.writeByteArray(p.data);
                },
                buf -> new PhotoChunk(buf.readUUID(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readByteArray(PHOTO_CHUNK)));

        @Override public Type<PhotoChunk> type() { return TYPE; }
    }

    /** S2C: eingegangenes Foto (JPEG, vom Server zusammengesetzt). */
    public record IncomingPhoto(UUID from, String name, byte[] jpeg, long time) implements CustomPacketPayload {
        public static final Type<IncomingPhoto> TYPE = typeOf("incoming_photo");
        public static final StreamCodec<FriendlyByteBuf, IncomingPhoto> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.from); buf.writeUtf(p.name, 64); buf.writeByteArray(p.jpeg); buf.writeLong(p.time); },
                buf -> new IncomingPhoto(buf.readUUID(), buf.readUtf(64), buf.readByteArray(MAX_PHOTO_BYTES), buf.readLong()));

        @Override public Type<IncomingPhoto> type() { return TYPE; }
    }

    /** Mitteilung einer App vom Server an den Spieler (siehe dev.blockphone.api.PhoneServerApi). */
    public record AppNotify(ResourceLocation app, String title, String text) implements CustomPacketPayload {
        public static final Type<AppNotify> TYPE = typeOf("app_notify");
        public static final StreamCodec<FriendlyByteBuf, AppNotify> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeResourceLocation(p.app); buf.writeUtf(cut(p.title), MAX_TEXT); buf.writeUtf(cut(p.text), MAX_TEXT); },
                buf -> new AppNotify(buf.readResourceLocation(), buf.readUtf(MAX_TEXT), buf.readUtf(MAX_TEXT)));

        @Override public Type<AppNotify> type() { return TYPE; }
    }
}
