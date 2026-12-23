package dev.blockphone.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class PacketDistributor {
    public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return player.connection.hasChannel(type);
    }

    public static boolean canSendToServer(CustomPacketPayload.Type<?> type) {
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(type);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload message) {
        if (canSend(player, message.type()))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, message);
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload message) {
        if (entity.level() instanceof net.minecraft.server.level.ServerLevel level) {
            for (ServerPlayer watcher : level.getChunkSource().chunkMap.getPlayersWatching(entity))
                sendToPlayer(watcher, message);
        }
    }

    public static void sendToServer(CustomPacketPayload message) {
        if (!canSendToServer(message.type())) return;
//? if >=26.4 {
/*        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(message);
*///?} else {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(message);
//?}
    }
}
