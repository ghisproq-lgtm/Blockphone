package dev.blockphone.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/**
 * Haltung eines Spielers fuer das Kamerabild: Kopf relativ zum Koerper,
 * Armschwung, Schleichen und in welcher Hand das Handy liegt.
 */
public record AvatarPose(float headYaw, float headPitch, float mainSwing, float offSwing,
                         boolean crouching, boolean phoneInOffhand) {

    public static final AvatarPose NEUTRAL = new AvatarPose(0, 0, 0, 0, false, false);

    public static AvatarPose of(Player p, float partialTick, boolean phoneInOffhand) {
        float yaw = Mth.wrapDegrees(Mth.lerp(partialTick, p.yHeadRotO, p.yHeadRot)
                - Mth.lerp(partialTick, p.yBodyRotO, p.yBodyRot));
        float pitch = p.getViewXRot(partialTick);
//? if >=26.4 {
/*        float swing = p.getSwingAnimation(partialTick);
        var cs = p.getCurrentSwing();
        boolean main = cs == null || cs.hand() != InteractionHand.OFF_HAND;
*///?} else {
        float swing = p.getAttackAnim(partialTick);
        boolean main = p.swingingArm != InteractionHand.OFF_HAND;
//?}
        return new AvatarPose(yaw, pitch, main ? swing : 0, main ? 0 : swing, p.isCrouching(), phoneInOffhand);
    }

    public AvatarPose lerp(AvatarPose to, float t) {
        return new AvatarPose(
                headYaw + Mth.wrapDegrees(to.headYaw - headYaw) * t,
                Mth.lerp(t, headPitch, to.headPitch),
                Mth.lerp(t, mainSwing, to.mainSwing),
                Mth.lerp(t, offSwing, to.offSwing),
                t < 0.5f ? crouching : to.crouching,
                t < 0.5f ? phoneInOffhand : to.phoneInOffhand);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeFloat(headYaw);
        buf.writeFloat(headPitch);
        buf.writeFloat(mainSwing);
        buf.writeFloat(offSwing);
        buf.writeBoolean(crouching);
        buf.writeBoolean(phoneInOffhand);
    }

    public static AvatarPose read(FriendlyByteBuf buf) {
        return new AvatarPose(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readBoolean(), buf.readBoolean());
    }
}
