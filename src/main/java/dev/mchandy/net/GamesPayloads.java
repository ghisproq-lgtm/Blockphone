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
 * Netzwerk-Nachrichten der Spiele-App (Punktzahl melden, Bestenliste). Eigene Datei, damit
 * {@link Payloads} und {@link ModNetwork} fast unveraendert bleiben.
 *
 * <p>Spiele: 0 = Blocksturz (fallende Bloecke), 1 = Ssschlange, 2 = Baufeld (Block-Puzzle).
 */
public final class GamesPayloads {
    private GamesPayloads() {}

    /** Anzahl Spiele (gueltige Nummern 0 bis GAMES - 1). */
    public static final int GAMES = 3;
    /** So viele Plaetze zeigt die Bestenliste. */
    public static final int TOP = 10;

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, path);
    }

    /** Meldet alles an. Wird einmal aus {@link ModNetwork} aufgerufen. */
    static void register(PayloadRegistrar r) {
        r.playToServer(Submit.TYPE, Submit.CODEC,
                (p, ctx) -> dev.mchandy.server.GamesManager.onSubmit((ServerPlayer) ctx.player(), p));
        r.playToServer(Request.TYPE, Request.CODEC,
                (p, ctx) -> dev.mchandy.server.GamesManager.onRequest((ServerPlayer) ctx.player(), p));
        r.playToClient(Board.TYPE, Board.CODEC,
                (p, ctx) -> dev.mchandy.client.games.GameScores.onBoard(p));
    }

    // ------------------------------------------------------------ Client -> Server

    /**
     * Eine Runde ist vorbei. count = Reihen (Blocksturz), Aepfel (Schlange) oder gelegte Formen (Baufeld),
     * ticks = reine Spielzeit (ohne Pause), damit der Server grob pruefen kann, ob die Punkte moeglich sind.
     */
    public record Submit(byte game, int score, int count, int ticks) implements CustomPacketPayload {
        public static final Type<Submit> TYPE = new Type<>(id("games_submit"));
        public static final StreamCodec<FriendlyByteBuf, Submit> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.game);
                    buf.writeVarInt(Math.max(0, p.score));
                    buf.writeVarInt(Math.max(0, p.count));
                    buf.writeVarInt(Math.max(0, p.ticks));
                },
                buf -> new Submit(buf.readByte(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Bitte um die Bestenliste eines Spiels. */
    public record Request(byte game) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(id("games_request"));
        public static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByte(p.game),
                buf -> new Request(buf.readByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    // ------------------------------------------------------------ Server -> Client

    /** Ein Platz in der Bestenliste. */
    public record Row(UUID player, String name, int score) {}

    /**
     * Bestenliste eines Spiels: die besten {@link #TOP}, dazu der eigene Rekord (0 = noch keiner),
     * der eigene Platz (0 = keiner) und wie viele Spieler schon gespielt haben.
     */
    public record Board(byte game, List<Row> rows, int myBest, int myRank, int players) implements CustomPacketPayload {
        public static final Type<Board> TYPE = new Type<>(id("games_board"));
        public static final StreamCodec<FriendlyByteBuf, Board> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.game);
                    int n = Math.min(TOP, p.rows.size());
                    buf.writeVarInt(n);
                    for (int i = 0; i < n; i++) {
                        Row r = p.rows.get(i);
                        buf.writeUUID(r.player);
                        buf.writeUtf(Payloads.cut(r.name, 32), 32);
                        buf.writeVarInt(Math.max(0, r.score));
                    }
                    buf.writeVarInt(Math.max(0, p.myBest));
                    buf.writeVarInt(Math.max(0, p.myRank));
                    buf.writeVarInt(Math.max(0, p.players));
                },
                buf -> {
                    byte game = buf.readByte();
                    int n = buf.readVarInt();
                    if (n < 0 || n > TOP) throw new io.netty.handler.codec.DecoderException("MC-Handy: zu viele Eintraege: " + n);
                    List<Row> rows = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) rows.add(new Row(buf.readUUID(), buf.readUtf(32), buf.readVarInt()));
                    return new Board(game, rows, buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
                });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
