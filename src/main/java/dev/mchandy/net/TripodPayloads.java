package dev.mchandy.net;

import dev.mchandy.MCHandy;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Netzwerk-Nachrichten fuers Stativ. Eigene Datei, damit {@link Payloads} unveraendert bleibt.
 * Einsetzen, Herausnehmen und Drehen laufen ueber normale Minecraft-Klicks, darum gibt es nur
 * eine Nachricht: der Server sagt dem Besitzer, wo sein Handy steht.
 */
public final class TripodPayloads {
    private TripodPayloads() {}

    /** Wird einmal aus {@link ModNetwork} aufgerufen. */
    static void register(PayloadRegistrar r) {
        r.playToClient(Status.TYPE, Status.CODEC,
                (p, ctx) -> dev.mchandy.client.TripodClient.onStatus(p));
    }

    /** Server -> Besitzer: Handy steht (placed) auf dem Stativ in dieser Dimension an dieser Stelle. */
    public record Status(boolean placed, ResourceLocation dimension, BlockPos pos) implements CustomPacketPayload {
        public static final Type<Status> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "tripod_status"));
        public static final StreamCodec<FriendlyByteBuf, Status> CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeBoolean(s.placed);
                    buf.writeResourceLocation(s.dimension);
                    buf.writeBlockPos(s.pos);
                },
                buf -> new Status(buf.readBoolean(), buf.readResourceLocation(), buf.readBlockPos()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
