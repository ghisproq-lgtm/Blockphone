package dev.blockphone.net;

import dev.blockphone.Blockphone;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Netzwerk der Totem-App: Totem einsetzen oder herausnehmen. Eine Antwort gibt es nicht,
 * das geaenderte Handy kommt mit dem normalen Inventar zurueck.
 */
public final class TotemPayloads {
    private TotemPayloads() {}

    /** Meldet alles an. Wird einmal aus {@link ModNetwork} aufgerufen. */
    static void register(PayloadRegistrar r) {
        r.playToServer(Use.TYPE, Use.CODEC,
                (p, ctx) -> dev.blockphone.server.TotemManager.onUse(ctx, p));
    }

    /** insert = true: Totem aus dem Inventar ins Handy; false: Totem aus dem Handy zurueck ins Inventar. */
    public record Use(boolean insert) implements CustomPacketPayload {
        public static final Type<Use> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "totem_use"));
        public static final StreamCodec<FriendlyByteBuf, Use> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeBoolean(p.insert),
                buf -> new Use(buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
