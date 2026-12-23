package dev.blockphone.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
//? if >=26.4 {
/*import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.PlayerModelType;
*///?} else {
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
//?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Ich-Ansicht: der eigene Arm (mit Skin) haelt das Handy. Vanilla zeichnet den Arm nur bei leerer
 * Hand, deshalb zeichne ich ihn hier im Raum des Handy-Modells (Handy: x 5..11, y 2..14, z 7.5..8.5).
 */
final class FirstPersonArm {
    private FirstPersonArm() {}

    // Griffpunkt: unten mittig, direkt hinter der Rueckseite des Handys
    private static final float GRIP_OUT = 2.5f / 16f, GRIP_Y = 6f / 16f, GRIP_Z = 6f / 16f;
    // Neigung des Arms (Hand -> Schulter zeigt nach unten, zum Spieler und nach aussen)
    private static final float TILT_IDLE = 45f, SIDE_IDLE = 40f;
    private static final float TILT_CALL = 50f, SIDE_CALL = 45f;

//? if >=26.4 {
/*    private static PlayerModel wideModel;
    private static PlayerModel slimModel;

    private static PlayerModel model(boolean slim) {
        if (slim) {
            if (slimModel == null) {
                slimModel = new PlayerModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
            }
            return slimModel;
        }
        if (wideModel == null) {
            wideModel = new PlayerModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
        }
        return wideModel;
    }

    static void submit(AbstractClientPlayer player, boolean leftHand, boolean filming,
                       PoseStack pose, SubmitNodeCollector collector, int light) {
        if (player.isInvisible()) return;
        boolean slim = player.getSkin().model() == PlayerModelType.SLIM;
        PlayerModel model = model(slim);
        ModelPart arm = leftHand ? model.leftArm : model.rightArm;
        ModelPart sleeve = leftHand ? model.leftSleeve : model.rightSleeve;
        float side = leftHand ? -1f : 1f;

        pose.pushPose();
        pose.translate(0.5f + side * GRIP_OUT, GRIP_Y, GRIP_Z);
        pose.rotate(Axis.ZP.rotationDegrees(side * (filming ? SIDE_CALL : SIDE_IDLE)));
        pose.rotate(Axis.XP.rotationDegrees(-(filming ? TILT_CALL : TILT_IDLE)));
        pose.rotate(Axis.YP.rotationDegrees(180f));
        pose.translate(side * 1f / 16f, -8.5f / 16f, 0f);

        ResourceLocation skin = player.getSkin().body().texturePath();
        zero(arm);
        zero(sleeve);
        arm.visible = true;
        sleeve.visible = player.isModelPartShown(leftHand
                ? net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE
                : net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE);
        collector.submitModelPart(arm, pose, RenderTypes.entityTranslucent(skin), light, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();
    }
*///?} else {
    static void render(AbstractClientPlayer player, boolean leftHand, boolean filming,
                       PoseStack pose, MultiBufferSource buffers, int light) {
        if (player.isInvisible()) return;
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        // Linke Hand im Bild = linker Arm des Spielers (Spiegelung macht die Anzeige selbst)
        ModelPart arm = leftHand ? model.leftArm : model.rightArm;
        ModelPart sleeve = leftHand ? model.leftSleeve : model.rightSleeve;
        float side = leftHand ? -1f : 1f;

        pose.pushPose();
        pose.translate(0.5f + side * GRIP_OUT, GRIP_Y, GRIP_Z);
        pose.mulPose(Axis.ZP.rotationDegrees(side * (filming ? SIDE_CALL : SIDE_IDLE)));
        pose.mulPose(Axis.XP.rotationDegrees(-(filming ? TILT_CALL : TILT_IDLE)));
        pose.mulPose(Axis.YP.rotationDegrees(180f));
        // Modell-Arm: Wuerfel x -3..1 (rechts) bzw. -1..3 (links), y -2..10 (Hand bei 10), z -2..2
        pose.translate(side * 1f / 16f, -8.5f / 16f, 0f);

        ResourceLocation skin = player.getSkin().texture();
        Saved a = Saved.of(arm), s = Saved.of(sleeve);
        try {
            zero(arm);
            zero(sleeve);
            arm.visible = true;
            arm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            if (player.isModelPartShown(leftHand ? net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE
                    : net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE)) {
                sleeve.visible = true;
                sleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
            }
        } finally {
            a.restore(arm);
            s.restore(sleeve);
            pose.popPose();
        }
    }
//?}

    private static void zero(ModelPart p) {
        p.x = p.y = p.z = 0f;
        p.xRot = p.yRot = p.zRot = 0f;
        p.xScale = p.yScale = p.zScale = 1f;
    }

    private record Saved(float x, float y, float z, float xr, float yr, float zr, float xs, float ys, float zs, boolean vis) {
        static Saved of(ModelPart p) {
            return new Saved(p.x, p.y, p.z, p.xRot, p.yRot, p.zRot, p.xScale, p.yScale, p.zScale, p.visible);
        }

        void restore(ModelPart p) {
            p.x = x; p.y = y; p.z = z;
            p.xRot = xr; p.yRot = yr; p.zRot = zr;
            p.xScale = xs; p.yScale = ys; p.zScale = zs;
            p.visible = vis;
        }
    }
}
