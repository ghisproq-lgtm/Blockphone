package dev.blockphone.mixin;

import dev.blockphone.client.AvatarCache;
import dev.blockphone.client.CameraMode;
import dev.blockphone.client.HandScreens;
import dev.blockphone.client.SelfieCamera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class NeoCameraFrameMixin {
    // NeoForge RenderFrameEvent.Pre kommt erst nach Kamera-Update und Extraktion.
    @Inject(method = "update", at = @At("HEAD"))
    private void blockphone$beforeCameraUpdate(DeltaTracker delta, CallbackInfo ci) {
        if (SelfieCamera.isRendering()) return;
        SelfieCamera.onFrame(delta);
        AvatarCache.renderAll();
        HandScreens.update(Minecraft.getInstance());
        CameraMode.beginFrame(delta);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void blockphone$afterWorldRender(CallbackInfo ci) {
        CameraMode.afterWorldRender();
    }

    @Inject(method = "shouldRenderBlockOutline", at = @At("RETURN"), cancellable = true)
    private void blockphone$hideCaptureOutline(CallbackInfoReturnable<Boolean> result) {
        if (SelfieCamera.isRendering()) result.setReturnValue(false);
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void blockphone$hideHandInPhotoMode(CallbackInfo ci) {
        if (CameraMode.isRendering()) ci.cancel();
    }
}
