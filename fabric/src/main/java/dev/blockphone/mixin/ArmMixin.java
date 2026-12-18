package dev.blockphone.mixin;

import dev.blockphone.client.*;
import net.minecraft.client.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.model.PlayerModel.class)
abstract class ArmMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void arm(net.minecraft.world.entity.LivingEntity player, float walk, float swing, float age, float yaw,
                     float pitch, CallbackInfo ci) {
        var model = (net.minecraft.client.model.PlayerModel<?>) (Object) this;
        ArmPoses.resetStretch(model);
        if (!ArmPoses.isFilming(player)) return;
        boolean main = player.getMainHandItem().is(dev.blockphone.Blockphone.PHONE.get());
        if (!main && !player.getOffhandItem().is(dev.blockphone.Blockphone.PHONE.get())) return;
        var arm = main ? player.getMainArm() : player.getMainArm().getOpposite();
        ArmPoses.applyFixed(model, player, arm);
        if (arm == net.minecraft.world.entity.HumanoidArm.RIGHT) model.rightSleeve.copyFrom(model.rightArm);
        else model.leftSleeve.copyFrom(model.leftArm);
    }
}
