package dev.blockphone;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.damagesource.DamageSource;
import java.nio.file.Path;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class Platform {
    public static Path configDir() { return FMLPaths.CONFIGDIR.get(); }
    public static boolean loaded(String id) { return ModList.get().isLoaded(id); }
    public static boolean fake(ServerPlayer player) { return player instanceof FakePlayer; }
    public static boolean allowTotem(ServerPlayer player, DamageSource source, ItemStack stack, InteractionHand hand) {
        return CommonHooks.onLivingUseTotem(player, source, stack, hand);
    }
    public static void clearEffects(ServerPlayer player) {
//? if >=26.4 {
/*        player.removeAllEffects(); // Wie der Totem-Verbrauch in Minecraft 26.4.1.
*///?} else {
        player.removeEffectsCuredBy(EffectCures.PROTECTED_BY_TOTEM);
//?}
    }
}
