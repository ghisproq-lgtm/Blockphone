package dev.blockphone;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.damagesource.DamageSource;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class Platform {
    public static Path configDir() { return FabricLoader.getInstance().getConfigDir(); }
    public static boolean loaded(String id) { return FabricLoader.getInstance().isModLoaded(id); }
    public static boolean fake(ServerPlayer player) { return player.server.getPlayerList().getPlayer(player.getUUID()) != player; }
    public static boolean allowTotem(ServerPlayer player, DamageSource source, ItemStack stack, InteractionHand hand) {
        return true;
    }
    public static void clearEffects(ServerPlayer player) {
        player.removeAllEffects();
    }
}
