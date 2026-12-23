package dev.blockphone.mixin;

import dev.blockphone.client.*;
import net.minecraft.client.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.client.renderer.GameRenderer.class)
abstract class FrameMixin {
//? if >=26.4 {
/*    @Inject(method = "update", at = @At("HEAD"))
    private void beforeCameraUpdate(DeltaTracker delta, CallbackInfo ci) {
        if (SelfieCamera.isRendering()) return;
        SelfieCamera.onFrame(delta);
        AvatarCache.renderAll();
        HandScreens.update(Minecraft.getInstance());
        CameraMode.beginFrame(delta);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void afterWorldRender(CallbackInfo ci) {
        CameraMode.afterWorldRender();
    }

    @Inject(method = "shouldRenderBlockOutline", at = @At("RETURN"), cancellable = true)
    private void blockphone$hideCaptureOutline(CallbackInfoReturnable<Boolean> result) {
        if (SelfieCamera.isRendering()) result.setReturnValue(false);
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void hideHandInPhotoMode(CallbackInfo ci) {
        if (CameraMode.isRendering()) ci.cancel();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void afterFrame(CallbackInfo ci) {
        HandScreens.flushMirror();
        Minecraft mc = Minecraft.getInstance();
        CameraMode.endFrame(mc.getDeltaTracker());
        SelfieCamera.onFrameEnd(); // @dev-line
    }
*///?}
//? if <26.4 {
    @Inject(method = "render", at = @At("HEAD"))
    private void before(DeltaTracker delta, boolean tick, CallbackInfo ci) {
        if (!tick) return;
        SelfieCamera.onFrame(delta);
        AvatarCache.renderAll();
        HandScreens.update(Minecraft.getInstance());
        CameraMode.beginFrame(delta);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void after(DeltaTracker delta, boolean tick, CallbackInfo ci) {
        if (!tick) return;
        CameraMode.endFrame(delta);
        SelfieCamera.onFrameEnd(); // @dev-line
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void cameraFov(CallbackInfoReturnable<Double> result) {
        if (SelfieCamera.isRendering()) result.setReturnValue(SelfieCamera.fov());
        else if (CameraMode.isRendering()) result.setReturnValue(CameraMode.fov());
    }
//?}
}
