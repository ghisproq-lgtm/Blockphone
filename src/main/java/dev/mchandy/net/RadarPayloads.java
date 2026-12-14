package dev.mchandy.net;

import dev.mchandy.MCHandy;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Netzwerk-Nachrichten der Radar-App (Standort teilen). Eigene Datei, damit {@link Payloads}
 * und {@link ModNetwork} fast unveraendert bleiben.
 *
 * <p>Zeiten sind immer echte Zeit in Millisekunden nach der Uhr des Servers ({@code System.currentTimeMillis()}).
 * {@link State#now} sagt dem Client, wie spaet es auf dem Server ist, falls seine Uhr anders geht.
 */
public final class RadarPayloads {
    private RadarPayloads() {}

    /** Hoechstens so viele Eintraege pro Liste. */
    public static final int MAX_ENTRIES = 100;

    /** Dauer beim Teilen: so lange, bis man selbst stoppt. */
    public static final long LIVE = -1;
    /** Laengste erlaubte feste Dauer: 7 Tage. */
    public static final long MAX_DURATION = 7 * 24 * 3_600_000L;

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, path);
    }

    /** Meldet alles an. Wird einmal aus {@link ModNetwork} aufgerufen. */
    static void register(PayloadRegistrar r) {
        r.playToServer(Share.TYPE, Share.CODEC,
                (p, ctx) -> dev.mchandy.server.RadarManager.onShare((ServerPlayer) ctx.player(), p));
        r.playToServer(Stop.TYPE, Stop.CODEC,
                (p, ctx) -> dev.mchandy.server.RadarManager.onStop((ServerPlayer) ctx.player(), p));
        r.playToServer(Answer.TYPE, Answer.CODEC,
                (p, ctx) -> dev.mchandy.server.RadarManager.onAnswer((ServerPlayer) ctx.player(), p));
        r.playToServer(Refresh.TYPE, Refresh.CODEC,
                (p, ctx) -> dev.mchandy.server.RadarManager.onRefresh((ServerPlayer) ctx.player()));
        r.playToClient(State.TYPE, State.CODEC,
                (p, ctx) -> dev.mchandy.client.radar.SharedLocations.onState(p));
        r.playToClient(Moved.TYPE, Moved.CODEC,
                (p, ctx) -> dev.mchandy.client.radar.SharedLocations.onMoved(p));
        r.playToClient(Everyone.TYPE, Everyone.CODEC,
                (p, ctx) -> dev.mchandy.client.radar.LocatorBar.onEveryone(p));
    }

    private static int readCount(FriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new io.netty.handler.codec.DecoderException("MC-Handy: zu viele Eintraege: " + n);
        return n;
    }

    // ------------------------------------------------------------ Bausteine

    /** Wo jemand ist (oder zuletzt war). time = Zeitpunkt der Messung. */
    public record Spot(ResourceLocation dimension, double x, double y, double z, long time, boolean online) {
        void write(FriendlyByteBuf buf) {
            buf.writeResourceLocation(dimension);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeVarLong(Math.max(0, time));
            buf.writeBoolean(online);
        }

        static Spot read(FriendlyByteBuf buf) {
            return new Spot(buf.readResourceLocation(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readVarLong(), buf.readBoolean());
        }
    }

    /**
     * Jemand teilt mit mir. spot = null, wenn der Server noch keinen Ort kennt.
     * end = Zeitpunkt, zu dem das Teilen endet, oder {@link #LIVE}. hidden = von mir ausgeblendet.
     */
    public record Incoming(UUID from, String name, long start, long end, boolean hidden, Spot spot) {
        void write(FriendlyByteBuf buf) {
            buf.writeUUID(from);
            buf.writeUtf(Payloads.cut(name, 32), 32);
            buf.writeVarLong(Math.max(0, start));
            buf.writeLong(end);
            buf.writeBoolean(hidden);
            buf.writeBoolean(spot != null);
            if (spot != null) spot.write(buf);
        }

        static Incoming read(FriendlyByteBuf buf) {
            return new Incoming(buf.readUUID(), buf.readUtf(32), buf.readVarLong(), buf.readLong(), buf.readBoolean(),
                    buf.readBoolean() ? Spot.read(buf) : null);
        }
    }

    /** Ich teile mit jemandem. online = der andere ist gerade auf dem Server. */
    public record Outgoing(UUID to, String name, long start, long end, boolean online) {
        void write(FriendlyByteBuf buf) {
            buf.writeUUID(to);
            buf.writeUtf(Payloads.cut(name, 32), 32);
            buf.writeVarLong(Math.max(0, start));
            buf.writeLong(end);
            buf.writeBoolean(online);
        }

        static Outgoing read(FriendlyByteBuf buf) {
            return new Outgoing(buf.readUUID(), buf.readUtf(32), buf.readVarLong(), buf.readLong(), buf.readBoolean());
        }
    }

    // ------------------------------------------------------------ Client -> Server

    /** Meinen Standort mit target teilen (oder die Dauer aendern). duration in Millisekunden oder {@link #LIVE}. */
    public record Share(UUID target, long duration) implements CustomPacketPayload {
        public static final Type<Share> TYPE = new Type<>(id("radar_share"));
        public static final StreamCodec<FriendlyByteBuf, Share> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.target); buf.writeLong(p.duration); },
                buf -> new Share(buf.readUUID(), buf.readLong()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Teilen mit target beenden. */
    public record Stop(UUID target) implements CustomPacketPayload {
        public static final Type<Stop> TYPE = new Type<>(id("radar_stop"));
        public static final StreamCodec<FriendlyByteBuf, Stop> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeUUID(p.target),
                buf -> new Stop(buf.readUUID()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Antwort als Empfaenger auf das Teilen von sharer. */
    public record Answer(UUID sharer, byte action) implements CustomPacketPayload {
        public static final byte DECLINE = 0, HIDE = 1, SHOW = 2;
        public static final Type<Answer> TYPE = new Type<>(id("radar_answer"));
        public static final StreamCodec<FriendlyByteBuf, Answer> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.sharer); buf.writeByte(p.action); },
                buf -> new Answer(buf.readUUID(), buf.readByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Bitte um die ganze Liste (beim Oeffnen der App). */
    public record Refresh() implements CustomPacketPayload {
        public static final Type<Refresh> TYPE = new Type<>(id("radar_refresh"));
        public static final StreamCodec<FriendlyByteBuf, Refresh> CODEC = StreamCodec.unit(new Refresh());

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    // ------------------------------------------------------------ Server -> Client

    /** Die ganze Liste: wer mit mir teilt und mit wem ich teile. now = Uhr des Servers. */
    public record State(long now, List<Incoming> incoming, List<Outgoing> outgoing) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(id("radar_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeLong(p.now);
                    int n = Math.min(MAX_ENTRIES, p.incoming.size());
                    buf.writeVarInt(n);
                    for (int i = 0; i < n; i++) p.incoming.get(i).write(buf);
                    int m = Math.min(MAX_ENTRIES, p.outgoing.size());
                    buf.writeVarInt(m);
                    for (int i = 0; i < m; i++) p.outgoing.get(i).write(buf);
                },
                buf -> {
                    long now = buf.readLong();
                    int n = readCount(buf, MAX_ENTRIES);
                    List<Incoming> in = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) in.add(Incoming.read(buf));
                    int m = readCount(buf, MAX_ENTRIES);
                    List<Outgoing> out = new ArrayList<>(m);
                    for (int i = 0; i < m; i++) out.add(Outgoing.read(buf));
                    return new State(now, in, out);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Ein Spieler auf der Locator Bar (gleiche Dimension wie der Empfaenger). */
    public record Dot(UUID player, double x, double y, double z) {}

    /** Alle Spieler fuer die Locator Bar, nur wenn die Server-Einstellung locatorBar an ist. */
    public record Everyone(List<Dot> dots) implements CustomPacketPayload {
        public static final Type<Everyone> TYPE = new Type<>(id("locator_everyone"));
        public static final StreamCodec<FriendlyByteBuf, Everyone> CODEC = StreamCodec.of(
                (buf, p) -> {
                    int n = Math.min(MAX_ENTRIES, p.dots.size());
                    buf.writeVarInt(n);
                    for (int i = 0; i < n; i++) {
                        Dot d = p.dots.get(i);
                        buf.writeUUID(d.player);
                        buf.writeDouble(d.x);
                        buf.writeDouble(d.y);
                        buf.writeDouble(d.z);
                    }
                },
                buf -> {
                    int n = readCount(buf, MAX_ENTRIES);
                    List<Dot> dots = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        dots.add(new Dot(buf.readUUID(), buf.readDouble(), buf.readDouble(), buf.readDouble()));
                    }
                    return new Everyone(dots);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Neue Orte von Leuten, die mit mir teilen (nur wer sich bewegt hat oder on/offline ging). */
    public record Moved(List<UUID> who, List<Spot> spots) implements CustomPacketPayload {
        public static final Type<Moved> TYPE = new Type<>(id("radar_moved"));
        public static final StreamCodec<FriendlyByteBuf, Moved> CODEC = StreamCodec.of(
                (buf, p) -> {
                    int n = Math.min(MAX_ENTRIES, Math.min(p.who.size(), p.spots.size()));
                    buf.writeVarInt(n);
                    for (int i = 0; i < n; i++) {
                        buf.writeUUID(p.who.get(i));
                        p.spots.get(i).write(buf);
                    }
                },
                buf -> {
                    int n = readCount(buf, MAX_ENTRIES);
                    List<UUID> who = new ArrayList<>(n);
                    List<Spot> spots = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        who.add(buf.readUUID());
                        spots.add(Spot.read(buf));
                    }
                    return new Moved(who, spots);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
