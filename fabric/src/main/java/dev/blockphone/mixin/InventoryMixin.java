package dev.blockphone.mixin;

import dev.blockphone.Blockphone;
import dev.blockphone.BlockphoneConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;

/** Erst beim echten Inventarverlust eingreifen, nach Totems und abgebrochenen Todesfaellen. */
@Mixin(Inventory.class)
abstract class InventoryMixin {
    @Unique private Map<Integer, ItemStack> blockphone$kept;

    @Inject(method = "dropAll", at = @At("HEAD"))
    private void keepPhones(CallbackInfo ci) {
        Inventory inv = (Inventory) (Object) this;
        if (!(inv.player instanceof ServerPlayer player) || player.isAlive()
                || !BlockphoneConfig.KEEP_PHONE_ON_DEATH.get()) return;
        blockphone$kept = new HashMap<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(Blockphone.PHONE.get())) blockphone$kept.put(i, inv.removeItemNoUpdate(i));
        }
    }

    @Inject(method = "dropAll", at = @At("RETURN"))
    private void restorePhones(CallbackInfo ci) {
        if (blockphone$kept == null) return;
        Inventory inv = (Inventory) (Object) this;
        blockphone$kept.forEach(inv::setItem);
        blockphone$kept = null;
    }
}
