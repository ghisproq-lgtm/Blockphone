package dev.mchandy.net;

import dev.mchandy.MCHandy;
import dev.mchandy.server.PrivacyManager;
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
 * Netzwerk fuer "Nicht stoeren" und "Spieler blockieren". Die Kanaele sind optional: alte Server
 * oder Spieler ohne diese Teile funktionieren weiter, nur ohne diese Funktionen.
 */
public final class PrivacyPayloads {
    private PrivacyPayloads() {}

    /** Hoechstzahl blockierter Spieler pro Spieler. */
    public static final int MAX_BLOCKED = 200;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, name));
    }

    public static void register(PayloadRegistrar r) {
        r.playToServer(SetDnd.TYPE, SetDnd.CODEC,
                (p, ctx) -> PrivacyManager.onDnd((ServerPlayer) ctx.player(), p));
        r.playToServer(SetBlocked.TYPE, SetBlocked.CODEC,
                (p, ctx) -> PrivacyManager.onSetBlocked((ServerPlayer) ctx.player(), p));
        r.playToClient(BlockList.TYPE, BlockList.CODEC,
                (p, ctx) -> dev.mchandy.client.PrivacyClient.onBlockList(p));
        r.playToClient(MissedCall.TYPE, MissedCall.CODEC,
                (p, ctx) -> dev.mchandy.client.PrivacyClient.onMissedCall(p));
    }

    /** C2S: "Nicht stoeren" an oder aus. */
    public record SetDnd(boolean on) implements CustomPacketPayload {
        public static final Type<SetDnd> TYPE = typeOf("set_dnd");
        public static final StreamCodec<FriendlyByteBuf, SetDnd> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeBoolean(p.on), buf -> new SetDnd(buf.readBoolean()));

        @Override public Type<SetDnd> type() { return TYPE; }
    }

    /** C2S: Spieler blockieren (blocked = true) oder freigeben. name nur fuer die Liste. */
    public record SetBlocked(UUID target, String name, boolean blocked) implements CustomPacketPayload {
        public static final Type<SetBlocked> TYPE = typeOf("set_blocked");
        public static final StreamCodec<FriendlyByteBuf, SetBlocked> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.target); buf.writeUtf(Payloads.cut(p.name, 32), 32); buf.writeBoolean(p.blocked); },
                buf -> new SetBlocked(buf.readUUID(), buf.readUtf(32), buf.readBoolean()));

        @Override public Type<SetBlocked> type() { return TYPE; }
    }

    public record Blocked(UUID id, String name) {}

    /** S2C: die ganze Liste der Spieler, die man blockiert hat (beim Einloggen und nach jeder Aenderung). */
    public record BlockList(List<Blocked> list) implements CustomPacketPayload {
        public static final Type<BlockList> TYPE = typeOf("block_list");
        public static final StreamCodec<FriendlyByteBuf, BlockList> CODEC = StreamCodec.of(
                (buf, p) -> {
                    int n = Math.min(MAX_BLOCKED, p.list.size());
                    buf.writeVarInt(n);
                    for (int i = 0; i < n; i++) {
                        buf.writeUUID(p.list.get(i).id());
                        buf.writeUtf(Payloads.cut(p.list.get(i).name(), 32), 32);
                    }
                },
                buf -> {
                    int n = buf.readVarInt();
                    if (n < 0 || n > MAX_BLOCKED) throw new io.netty.handler.codec.DecoderException("MC-Handy: zu viele Eintraege: " + n);
                    List<Blocked> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) list.add(new Blocked(buf.readUUID(), buf.readUtf(32)));
                    return new BlockList(list);
                });

        @Override public Type<BlockList> type() { return TYPE; }
    }

    /** S2C: jemand hat angerufen, waehrend "Nicht stoeren" an war (landet still in den Mitteilungen). */
    public record MissedCall(UUID from, String name) implements CustomPacketPayload {
        public static final Type<MissedCall> TYPE = typeOf("missed_call");
        public static final StreamCodec<FriendlyByteBuf, MissedCall> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUUID(p.from); buf.writeUtf(Payloads.cut(p.name, 32), 32); },
                buf -> new MissedCall(buf.readUUID(), buf.readUtf(32)));

        @Override public Type<MissedCall> type() { return TYPE; }
    }
}
