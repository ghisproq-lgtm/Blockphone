package dev.blockphone.mixin;

import dev.blockphone.client.SelfieCamera;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class CameraMouseMixin {
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    // Vor der Spielerdrehung abfangen, auch wenn das Handy-Menue offen ist.
    @Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
    private void blockphone$moveCamera(CallbackInfo ci) {
        if (SelfieCamera.moveCamera(accumulatedDX, accumulatedDY)) {
            accumulatedDX = 0;
            accumulatedDY = 0;
        }
    }
}
