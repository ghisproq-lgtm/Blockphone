package dev.blockphone.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import java.util.function.BiConsumer;

public record PayloadRegistrar(net.neoforged.neoforge.network.registration.PayloadRegistrar registrar) {
    public <T extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> handler) {
        registrar.playToServer(type, codec, (msg, ctx) -> handler.accept(msg, (ServerPlayer) ctx.player()));
    }

    public <T extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> handler) {
        registrar.playToClient(type, codec, (msg, ctx) -> handler.accept(msg, null));
    }

}
