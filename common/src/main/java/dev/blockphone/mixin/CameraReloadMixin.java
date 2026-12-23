//? if >=26.4 {
/*package dev.blockphone.mixin;

import dev.blockphone.client.SelfieCamera;
import dev.blockphone.client.render.DeferredReload;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Neuladen der Welt aus dem Handybild heraus auf das naechste Bild verschieben (siehe DeferredReload). ^/
@Mixin(LevelExtractor.class)
abstract class CameraReloadMixin {
    @Inject(method = "allChanged", at = @At("HEAD"), cancellable = true)
    private void blockphone$deferDuringCamera(CallbackInfo ci) {
        if (DeferredReload.defer(SelfieCamera.isRendering())) ci.cancel();
    }
}
*///?}
