//? if >=26.4 {
/*package dev.blockphone.mixin;

import dev.blockphone.client.render.SodiumCameraGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Nur mit Sodium: Kamerawerte der normalen Ansicht ueber das Bild der Handy-Kamera retten. ^/
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
abstract class SodiumWorldRendererMixin {
    @Inject(method = "setupTerrain", at = @At("HEAD"), require = 0, remap = false)
    private void blockphone$before(CallbackInfo ci) {
        SodiumCameraGuard.beforeTerrain(this);
    }

    @Inject(method = "setupTerrain", at = @At("RETURN"), require = 0, remap = false)
    private void blockphone$after(CallbackInfo ci) {
        SodiumCameraGuard.afterTerrain(this);
    }
}
*///?}
