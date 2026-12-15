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
    /** Ein Bein, zeigt nach Sueden (+z); wird dreimal gezeichnet (0, 120, 240 Grad), damit alle gleich stehen. */
    public static final ModelResourceLocation LEG_MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "block/tripod_leg"));
    /** Mittelteil (Nabe und Saeule). */
    public static final ModelResourceLocation BASE_MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "block/tripod"));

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

        renderStand(pose, buffers, be.legYaw(), yaw, light, upLight, overlay);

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

    /** Beine, Mittelteil und Kopf (ohne Handy), gedreht in Blickrichtung. Auch fuer das Item. */
    static void renderStand(PoseStack pose, MultiBufferSource buffers, float legYaw, float yaw,
                            int light, int upLight, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        VertexConsumer vc = buffers.getBuffer(Sheets.cutoutBlockSheet());
        net.minecraft.world.item.ItemStack none = net.minecraft.world.item.ItemStack.EMPTY;
        BakedModel leg = mc.getModelManager().getModel(LEG_MODEL);
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            turn(pose, legYaw + i * 120f);
            mc.getItemRenderer().renderModelLists(leg, none, light, overlay, pose, vc);
            pose.popPose();
        }
        pose.pushPose();
        turn(pose, legYaw);
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(BASE_MODEL), none, light, overlay, pose, vc);
        pose.popPose();
        pose.pushPose();
        turn(pose, yaw);
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(HEAD_MODEL), none, upLight, overlay, pose, vc);
        pose.popPose();
    }

    /** Um die senkrechte Mittelachse des Blocks drehen (Blickrichtung wie bei Spielern, 0 = Sueden). */
    private static void turn(PoseStack pose, float yaw) {
        pose.translate(0.5f, 0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.translate(-0.5f, 0f, -0.5f);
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

    /** Das Stativ als Gegenstand (Inventar, Hand): dieselben Teile wie der Block, ohne Handy. */
    public static final class ItemRenderer extends net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer {
        public ItemRenderer() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemDisplayContext ctx,
                                 PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            // im Inventar leicht schraeg, damit man alle drei Beine sieht
            renderStand(pose, buffers, 0f, 0f, light, light, overlay);
        }
    }

    @EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
    public static final class Models {
        @SubscribeEvent
        public static void registerItem(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
            event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                private ItemRenderer renderer;

                @Override
                public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) renderer = new ItemRenderer();
                    return renderer;
                }
            }, dev.mchandy.tripod.Tripods.TRIPOD_ITEM.get());
        }

        @SubscribeEvent
        public static void registerModels(ModelEvent.RegisterAdditional event) {
            event.register(HEAD_MODEL);
            event.register(LEG_MODEL);
            event.register(BASE_MODEL);
        }
    }
}
