//? if >=26.4 {
/*package dev.blockphone.mixin;

import dev.blockphone.client.SelfieCamera;
import net.minecraft.client.renderer.GameRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/^* Die Handy-Kamera zeichnet in ihr eigenes Bild statt in das Spielbild. ^/
@Mixin(GameRenderer.class)
abstract class CameraTargetMixin {
    @Inject(method = "mainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void blockphone$cameraTarget(CallbackInfoReturnable<RenderTarget> cir) {
        RenderTarget target = SelfieCamera.passTarget();
        if (target != null) cir.setReturnValue(target);
    }

    // Hand und Gegenstand in der Hand gehoeren nicht ins Handybild und schreiben direkt ins Spielbild.
    @Inject(method = "render3dHud", at = @At("HEAD"), cancellable = true)
    private void blockphone$noHud(CallbackInfo ci) {
        if (SelfieCamera.passTarget() != null) ci.cancel();
    }
}
*///?}
