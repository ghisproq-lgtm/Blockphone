package dev.blockphone.mixin;

import dev.blockphone.fabric.BlockphoneFabric;
import dev.blockphone.fabric.KeptPhonesHolder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "remove", at = @At("HEAD"))
    private void blockphone$leave(ServerPlayer player, CallbackInfo ci) {
        BlockphoneFabric.leaving(player);
    }

    // Beim Server-Stopp kann save vor remove kommen.
    @Inject(method = "save", at = @At("HEAD"))
    private void blockphone$beforeSave(ServerPlayer player, CallbackInfo ci) {
        if (!player.isAlive() && player.getInventory() instanceof KeptPhonesHolder holder) {
            holder.blockphone$flushKeptPhones();
        }
    }
}
