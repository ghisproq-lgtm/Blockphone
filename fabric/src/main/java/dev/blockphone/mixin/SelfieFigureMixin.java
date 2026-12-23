//? if <26.4 {
package dev.blockphone.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.blockphone.client.SelfieCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Minecraft zeichnet den eigenen Spieler nur, wenn er selbst die Kamera ist. Die Handy-Kamera ist ein
 * eigenes Objekt, darum fehlte die Figur in Selfie und Videoanruf. NeoForge hat diese Ausnahme eingebaut,
 * ab 26.4 macht es SelfieAvatarMixin.
 */
@Mixin(LevelRenderer.class)
abstract class SelfieFigureMixin {
    // Nur den Spielervergleich nach der Ego-Pruefung anpassen, nicht die Kamera selbst.
    @ModifyExpressionValue(
            method = "renderLevel",
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getEntity()Lnet/minecraft/world/entity/Entity;", ordinal = 0),
            require = 0)
    private Entity blockphone$showOwnFigure(Entity cameraEntity) {
        var player = Minecraft.getInstance().player;
        return SelfieCamera.showOwnFigure() && player != null && !player.isSpectator()
                ? player : cameraEntity;
    }
}
//?}
