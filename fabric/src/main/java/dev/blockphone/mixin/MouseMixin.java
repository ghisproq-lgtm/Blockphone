package dev.blockphone.mixin;

import dev.blockphone.client.*;
import net.minecraft.client.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void zoom(long window, double dx, double dy, CallbackInfo ci) {
        if (!CameraMode.isActive() || Minecraft.getInstance().screen != null) return;
        CameraMode.zoomBy(dy);
        ci.cancel();
    }
}
