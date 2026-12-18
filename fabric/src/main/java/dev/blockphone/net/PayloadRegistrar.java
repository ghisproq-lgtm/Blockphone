package dev.blockphone.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import java.util.function.BiConsumer;

public final class PayloadRegistrar {
    public <T extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> handler) {
        PayloadTypeRegistry.playC2S().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (msg, ctx) -> handler.accept(msg, ctx.player()));
    }

    public <T extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> handler) {
        PayloadTypeRegistry.playS2C().register(type, codec);
        if (net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT)
            ClientReceivers.register(type, handler);
    }

    private static final class ClientReceivers {
        static <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, BiConsumer<T, ServerPlayer> handler) {
            ClientPlayNetworking.registerGlobalReceiver(type, (msg, ctx) -> handler.accept(msg, null));
        }
    }
}
