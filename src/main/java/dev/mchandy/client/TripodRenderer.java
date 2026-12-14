package dev.mchandy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mchandy.MCHandy;
import dev.mchandy.tripod.TripodBlock;
import dev.mchandy.tripod.TripodBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Matrix4f;

import java.util.UUID;

/**
 * Zeichnet den drehbaren Kopf des Stativs und das Handy darauf (gleiches 3D-Modell wie in der Hand).
 * Die Beine sind ein normales Blockmodell. Gehoert das Handy einem selbst, zeigt der Bildschirm
 * dasselbe wie das Handy in der Hand (zum Beispiel den laufenden Videoanruf).
 */
public class TripodRenderer implements BlockEntityRenderer<TripodBlockEntity> {
    public static final ModelResourceLocation HEAD_MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "block/tripod_head"));

    /** Das Handy ist auf dem Stativ etwas kleiner als das Modell in der Hand. */
    private static final float PHONE_SCALE = 0.8f;

    // Bildschirmflaeche im Handy-Modell (wie PhoneItemRenderer, passend zu phone_body.json)
    private static final float SX0 = 5.4f / 16f;
    private static final float SX1 = 10.6f / 16f;
    private static final float SY1 = 13.6f / 16f;
    private static final float SZ = 8.55f / 16f + 0.0004f;
    private static final float S = (SX1 - SX0) / PhoneItemRenderer.W;

    public TripodRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(TripodBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        float yaw = TripodBlock.yaw(be.getBlockState());
        int upLight = be.getLevel() != null
                ? Math.max(light, LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above())) : light;

        // Kopf (dreht sich mit)
        pose.pushPose();
        pose.translate(0.5f, 0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.translate(-0.5f, 0f, -0.5f);
        BakedModel head = mc.getModelManager().getModel(HEAD_MODEL);
        mc.getItemRenderer().renderModelLists(head, net.minecraft.world.item.ItemStack.EMPTY, upLight, overlay, pose,
                buffers.getBuffer(Sheets.cutoutBlockSheet()));
        pose.popPose();

        if (!be.hasPhone()) return;
        UUID owner = be.owner();
        boolean mine = mc.player != null && mc.player.getUUID().equals(owner);
        // Die Kamera sitzt in diesem Handy: beim Filmen nicht vor die eigene Linse zeichnen
        if (mine && SelfieCamera.hideOwnPhone()) return;

        pose.pushPose();
        pose.translate(0.5f, (float) TripodBlock.PHONE_BASE, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.scale(PHONE_SCALE, PHONE_SCALE, PHONE_SCALE);
        pose.translate(-0.5f, -2f / 16f, -0.5f); // Unterkante des Handy-Modells (y = 2) auf den Halter
        BakedModel body = mc.getModelManager().getModel(PhoneItemRenderer.BODY_MODEL);
        mc.getItemRenderer().renderModelLists(body, be.phone(), upLight, overlay, pose,
                buffers.getBuffer(Sheets.cutoutBlockSheet()));

        // Bildschirm: das eigene Handy zeigt, was es auch in der Hand zeigen wuerde
        Tex screen = null;
        if (mine) {
            screen = HandScreens.get(owner, true);
        } else if (mc.level != null) {
            Player p = mc.level.getPlayerByUUID(owner);
            if (p != null) screen = HandScreens.get(owner, false);
        }
        if (screen != null) {
            pose.translate(SX0, SY1, SZ);
            pose.scale(S, -S, S);
            drawImage(pose, buffers, screen);
        }
        pose.popPose();
    }

    private static void drawImage(PoseStack pose, MultiBufferSource buffers, Tex tex) {
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.text(tex.id()));
        float w = PhoneItemRenderer.W, h = PhoneItemRenderer.H;
        float v0 = tex.v(0), v1 = tex.v(1);
        int full = LightTexture.FULL_BRIGHT;
        vc.addVertex(m, 0, 0, 0).setColor(0xFFFFFFFF).setUv(0, v0).setLight(full);
        vc.addVertex(m, 0, h, 0).setColor(0xFFFFFFFF).setUv(0, v1).setLight(full);
        vc.addVertex(m, w, h, 0).setColor(0xFFFFFFFF).setUv(1, v1).setLight(full);
        vc.addVertex(m, w, 0, 0).setColor(0xFFFFFFFF).setUv(1, v0).setLight(full);
    }

    /** Das Handy ragt ueber den Block hinaus: nicht zu frueh wegschneiden. */
    @Override
    public AABB getRenderBoundingBox(TripodBlockEntity be) {
        return new AABB(be.getBlockPos()).expandTowards(0, 1, 0);
    }

    @EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
    public static final class Models {
        @SubscribeEvent
        public static void registerModels(ModelEvent.RegisterAdditional event) {
            event.register(HEAD_MODEL);
        }
    }
}
