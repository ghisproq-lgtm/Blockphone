//? if <26.4 {
package dev.blockphone.mixin;

import dev.blockphone.client.SelfieCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Im eigenen Kamerabild kein Namensschild ueber dem Kopf (NeoForge: RenderNameTagEvent). */
@Mixin(LivingEntityRenderer.class)
abstract class SelfieNameTagMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void blockphone$hideOwnName(LivingEntity entity, CallbackInfoReturnable<Boolean> result) {
        if (SelfieCamera.hideOwnPhone() && entity == Minecraft.getInstance().player) result.setReturnValue(false);
    }
}
//?}
