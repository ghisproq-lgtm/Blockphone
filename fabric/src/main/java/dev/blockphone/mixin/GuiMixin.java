package dev.blockphone.mixin;

import dev.blockphone.client.*;
import net.minecraft.client.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=26.4 {
/*@Mixin(net.minecraft.client.gui.Hud.class)
abstract class GuiMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void camera(net.minecraft.client.gui.GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!CameraMode.isActive()) return;
        var delta = g.deltaTracker();
        CameraMode.renderOverlay(g, delta);
        TripodClient.renderHud(g, delta);
        CallBanner.render(g, delta);
        ci.cancel();
    }
}
*///?} else {
@Mixin(net.minecraft.client.gui.Gui.class)
abstract class GuiMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void camera(net.minecraft.client.gui.GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
        if (!CameraMode.isActive()) return;
        CameraMode.renderOverlay(g, delta);
        TripodClient.renderHud(g, delta);
        CallBanner.render(g, delta);
        ci.cancel();
    }

    @Inject(method = {"renderExperienceBar", "renderJumpMeter"}, at = @At("HEAD"), cancellable = true)
    private void locator(CallbackInfo ci) {
        if (dev.blockphone.client.radar.LocatorBar.visible()) ci.cancel();
    }
}
//?}
