//? if >=26.4 {
/*package dev.blockphone.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.client.gui.contextualbar.JumpableVehicleBar;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ExperienceBar.class, JumpableVehicleBar.class, LocatorBar.class})
abstract class ContextualBarMixin {
    @Inject(method = {"extractBackground", "extractRenderState"}, at = @At("HEAD"), cancellable = true)
    private void blockphone$hideVanillaBar(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (dev.blockphone.client.radar.LocatorBar.visible()) ci.cancel();
    }
}
*///?}
