package dev.blockphone.mixin;

import dev.blockphone.client.*;
import net.minecraft.client.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class InputMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void shutter(CallbackInfoReturnable<Boolean> result) {
        if (!CameraMode.isActive()) return;
        CameraMode.shutter();
        result.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void preventBreaking(CallbackInfo ci) {
        if (CameraMode.isActive()) ci.cancel();
    }

    @org.spongepowered.asm.mixin.Unique private boolean timerHeld;

    @Inject(method = "tick", at = @At("HEAD"))
    private void releaseTimer(CallbackInfo ci) {
        if (!Minecraft.getInstance().options.keyUse.isDown()) timerHeld = false;
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void timer(CallbackInfo ci) {
        if (!CameraMode.isActive()) return;
        if (!timerHeld) CameraMode.cycleTimer();
        timerHeld = true;

        ci.cancel();
    }

    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void exitCamera(CallbackInfo ci) {
        if (!CameraMode.isActive()) return;
        CameraMode.exit();
        ci.cancel();
    }
}
