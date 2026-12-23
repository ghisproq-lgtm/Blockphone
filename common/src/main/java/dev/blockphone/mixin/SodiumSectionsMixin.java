//? if >=26.4 {
/*package dev.blockphone.mixin;

import dev.blockphone.client.render.SodiumCameraGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^*
 * Nur mit Sodium: Die Handy-Kamera bekommt ihre Chunk-Liste direkt berechnet (Sodiums eigener Weg fuer Einzelbilder)
 * und laesst die gemerkten Daten der normalen Ansicht in Ruhe.
 ^/
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
abstract class SodiumSectionsMixin {
    @Inject(method = {"prepareRenderTrees", "notifyChangedCamera", "processGFNIMovement"}, at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void blockphone$keepMainView(CallbackInfo ci) {
        if (SodiumCameraGuard.keepMainView(ci.getId())) ci.cancel();
    }

    @ModifyVariable(method = "finalizeRenderLists", at = @At("HEAD"), argsOnly = true, require = 0, remap = false)
    private boolean blockphone$direct(boolean direct) {
        return SodiumCameraGuard.direct() || direct;
    }

    @Inject(method = "finalizeRenderLists", at = @At("HEAD"), require = 0, remap = false)
    private void blockphone$before(CallbackInfo ci) {
        SodiumCameraGuard.beforeLists(this);
    }

    @Inject(method = "finalizeRenderLists", at = @At("RETURN"), require = 0, remap = false)
    private void blockphone$after(CallbackInfo ci) {
        SodiumCameraGuard.afterLists(this);
    }
}
*///?}
