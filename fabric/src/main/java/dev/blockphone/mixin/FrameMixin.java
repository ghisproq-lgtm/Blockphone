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
        SelfieCamera.onFrameEnd();
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void cameraFov(CallbackInfoReturnable<Double> result) {
        if (SelfieCamera.isRendering()) result.setReturnValue(SelfieCamera.fov());
        else if (CameraMode.isRendering()) result.setReturnValue(CameraMode.fov());
    }
}
