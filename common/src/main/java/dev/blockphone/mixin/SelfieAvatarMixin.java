//? if >=26.4 {
/*package dev.blockphone.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.blockphone.client.SelfieCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Marker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelExtractor.class)
abstract class SelfieAvatarMixin {
    // Nur den Spielervergleich nach der Ego-Pruefung anpassen.
    @ModifyExpressionValue(
            method = "extractVisibleEntities",
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;entity()Lnet/minecraft/world/entity/Entity;"),
            require = 0)
    private Entity blockphone$showOwnAvatar(Entity cameraEntity) {
        LocalPlayer player = blockphone$cameraPlayer(cameraEntity);
        // Nur die Vergleichsidentitaet ersetzen, nicht die Kamera selbst.
        return player != null ? player : cameraEntity;
    }

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void blockphone$hideOwnNameTag(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> result) {
        if (entity instanceof LocalPlayer && entity == blockphone$cameraPlayer(Minecraft.getInstance().getCameraEntity())) {
            EntityRenderState state = result.getReturnValue();
            state.nameTag = null;
            state.scoreText = null;
        }
    }

    @Unique
    private static LocalPlayer blockphone$cameraPlayer(Entity cameraEntity) {
        if (!SelfieCamera.showOwnFigure() || !(cameraEntity instanceof Marker)) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        return cameraEntity == mc.getCameraEntity() && player != null && !player.isSpectator()
                ? player : null;
    }
}
*///?}
