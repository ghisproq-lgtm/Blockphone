//? if >=26.4 {
/*package dev.blockphone.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.blockphone.client.SelfieCamera;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/^* Seitenverhaeltnis und Sichtfeld der Handy-Kamera nach ihrem eigenen Bild richten, nicht nach dem Fenster. ^/
@Mixin(Camera.class)
abstract class CameraSizeMixin {
    @ModifyExpressionValue(method = {"update", "createCullFrustum"},
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getWidth()I"))
    private int blockphone$width(int width) {
        var target = SelfieCamera.passTarget();
        return target != null ? target.width : width;
    }

    @ModifyExpressionValue(method = {"update", "createCullFrustum"},
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getHeight()I"))
    private int blockphone$height(int height) {
        var target = SelfieCamera.passTarget();
        return target != null ? target.height : height;
    }
}
*///?}
