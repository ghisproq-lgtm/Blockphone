//? if >=26.4 {
/*package dev.blockphone.mixin;

import dev.blockphone.client.CameraMode;
import dev.blockphone.client.SelfieCamera;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class CameraFovMixin {
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void blockphone$cameraFov(CallbackInfoReturnable<Float> result) {
        if (SelfieCamera.isRendering()) result.setReturnValue((float) SelfieCamera.fov());
        else if (CameraMode.isRendering()) result.setReturnValue((float) CameraMode.fov());
    }
}
*///?}
