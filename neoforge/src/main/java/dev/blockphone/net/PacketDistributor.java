package dev.blockphone.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class PacketDistributor {
    public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return player.connection.hasChannel(type);
    }

    public static boolean canSendToServer(CustomPacketPayload.Type<?> type) {
        return net.minecraft.client.Minecraft.getInstance().getConnection().hasChannel(type);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload message) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, message);
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload message) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(entity, message);
    }

    public static void sendToServer(CustomPacketPayload message) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(message);
    }
}
