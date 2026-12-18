package dev.blockphone.net;

import dev.blockphone.Blockphone;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Verpasste Anrufe, waehrend man offline war. Der Server schickt sie beim Einloggen. Optionaler Kanal:
 * Spieler ohne diesen Teil bekommen einfach nichts.
 */
public final class MissedCallPayloads {
    private MissedCallPayloads() {}

    /** Hoechstens so viele verschiedene Anrufer pro Spieler. */
    public static final int MAX_CALLERS = 10;
    /** Hoechste Zahl pro Anrufer. */
    public static final int MAX_COUNT = 99;

    public static void register(PayloadRegistrar r) {
        r.playToClient(MissedWhileOffline.TYPE, MissedWhileOffline.CODEC,
                (p, ctx) -> {
                    for (Caller c : p.callers()) dev.blockphone.client.PhoneNotifications.missedCalls(c.name(), c.count());
                });
    }

    /** Ein Anrufer: wer und wie oft. */
    public record Caller(UUID id, String name, int count) {}

    /** S2C: alle verpassten Anrufe seit dem letzten Mal, aeltester Anrufer zuerst. */
    public record MissedWhileOffline(List<Caller> callers) implements CustomPacketPayload {
        public static final Type<MissedWhileOffline> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "missed_while_offline"));
        public static final StreamCodec<FriendlyByteBuf, MissedWhileOffline> CODEC = StreamCodec.of(
                (buf, p) -> {
                    int n = Math.min(p.callers.size(), MAX_CALLERS);
                    buf.writeVarInt(n);
                    for (int i = 0; i < n; i++) {
                        Caller c = p.callers.get(i);
                        buf.writeUUID(c.id());
                        buf.writeUtf(Payloads.cut(c.name(), 32), 32);
                        buf.writeVarInt(Math.max(1, Math.min(c.count(), MAX_COUNT)));
                    }
                },
                buf -> {
                    int n = buf.readVarInt();
                    if (n < 0 || n > MAX_CALLERS) throw new IllegalArgumentException("too many callers: " + n);
                    List<Caller> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        list.add(new Caller(buf.readUUID(), buf.readUtf(32), Math.max(1, Math.min(buf.readVarInt(), MAX_COUNT))));
                    }
                    return new MissedWhileOffline(list);
                });

        @Override public Type<MissedWhileOffline> type() { return TYPE; }
    }
}
