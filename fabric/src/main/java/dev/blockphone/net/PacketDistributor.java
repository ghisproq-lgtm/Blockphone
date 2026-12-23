package dev.blockphone.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.entity.Entity;

public final class PacketDistributor {
    public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return ServerPlayNetworking.canSend(player, type)
                && (ServerPlayNetworking.canSend(player, Protocol.TYPE) || Protocol.matches(ServerPlayNetworking.getSendable(player)));
    }

    public static boolean canSendToServer(CustomPacketPayload.Type<?> type) {
        return ClientPlayNetworking.canSend(type)
                && (ClientPlayNetworking.canSend(Protocol.TYPE) || Protocol.matches(ClientPlayNetworking.getSendable()));
    }

    /** Der Server hat Blockphone, aber mit einer anderen Netzwerk-Nummer. */
    public static boolean serverHasOtherVersion() {
        var call = Payloads.CallRequest.TYPE;
        return ClientPlayNetworking.canSend(call) && !canSendToServer(call);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload message) {
        if (canSend(player, message.type())) ServerPlayNetworking.send(player, message);
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload message) {
        for (ServerPlayer player : PlayerLookup.tracking(entity)) sendToPlayer(player, message);
    }

    public static void sendToServer(CustomPacketPayload message) {
        if (canSendToServer(message.type())) ClientPlayNetworking.send(message);
    }
}
