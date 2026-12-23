package dev.blockphone.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.blockphone.Blockphone;
import dev.blockphone.tripod.TripodBlock;
import dev.blockphone.tripod.TripodBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
//? if >=26.4 {
/*import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import java.util.List;
import java.util.function.Consumer;
*///?} else {
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
//?}
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

import java.util.UUID;

/**
 * Zeichnet den drehbaren Kopf des Stativs und das Handy darauf (gleiches 3D-Modell wie in der Hand).
 * Die Beine sind ein normales Blockmodell. Gehoert das Handy einem selbst, zeigt der Bildschirm
 * dasselbe wie das Handy in der Hand (zum Beispiel den laufenden Videoanruf).
 */
//? if >=26.4 {
/*public class TripodRenderer implements BlockEntityRenderer<TripodBlockEntity, TripodRenderer.State> {
    public static final ResourceLocation HEAD_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "block/tripod_head");
    public static final ResourceLocation LEG_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "block/tripod_leg");
    public static final ResourceLocation BASE_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "block/tripod");

    public static final class State extends BlockEntityRenderState {
        float legYaw, yaw;
        int upLight;
        boolean hasPhone, hidePhone;
        ItemStack phone = ItemStack.EMPTY;
        Tex screen;
    }
*///?} else {
public class TripodRenderer implements BlockEntityRenderer<TripodBlockEntity> {
    public static final ModelResourceLocation HEAD_MODEL = ClientPlatform.standalone(
            ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "block/tripod_head"));
    /** Ein Bein, zeigt nach Sueden (+z); wird dreimal gezeichnet (0, 120, 240 Grad), damit alle gleich stehen. */
    public static final ModelResourceLocation LEG_MODEL = ClientPlatform.standalone(
            ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "block/tripod_leg"));
    /** Mittelteil (Nabe und Saeule). */
    public static final ModelResourceLocation BASE_MODEL = ClientPlatform.standalone(
            ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "block/tripod"));
//?}

    /** Das Handy ist auf dem Stativ etwas kleiner als das Modell in der Hand. */
    private static final float PHONE_SCALE = 0.8f;

    // Bildschirmflaeche im Handy-Modell (wie PhoneItemRenderer, passend zu phone_body.json)
    private static final float SX0 = 5.4f / 16f;
    private static final float SX1 = 10.6f / 16f;
    private static final float SY1 = 13.6f / 16f;
    private static final float SZ = 8.55f / 16f + 0.0004f;
    private static final float S = (SX1 - SX0) / PhoneItemRenderer.W;

    public TripodRenderer(BlockEntityRendererProvider.Context ctx) {}

//? if >=26.4 {
/*    @Override
    public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(TripodBlockEntity be, State s, float partialTick, Vec3 camPos,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(be, s, crumbling);
        Minecraft mc = Minecraft.getInstance();
        s.legYaw = be.legYaw();
        s.yaw = TripodBlock.yaw(be.getBlockState());
        s.upLight = be.getLevel() != null
                ? Math.max(s.lightCoords, LightCoordsUtil.getLightCoords(be.getLevel(), be.getBlockPos().above()))
                : s.lightCoords;
        s.hasPhone = be.hasPhone();
        s.hidePhone = false;
        s.phone = ItemStack.EMPTY;
        s.screen = null;
        if (!s.hasPhone) return;

        UUID owner = be.owner();
        boolean mine = mc.player != null && mc.player.getUUID().equals(owner);
        if (mine && SelfieCamera.hideOwnPhone()) {
            s.hidePhone = true;
            return;
        }
        s.phone = be.phone().copy();
        if (mine) {
            s.screen = HandScreens.get(owner, true);
        } else if (mc.level != null) {
            Player p = mc.level.getPlayerByUUID(owner);
            if (p != null) s.screen = HandScreens.get(owner, false);
        }
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState cam) {
        submitStand(pose, collector, s.legYaw, s.yaw, s.lightCoords, s.upLight, OverlayTexture.NO_OVERLAY);
        if (!s.hasPhone || s.hidePhone) return;

        pose.pushPose();
        pose.translate(0.5f, (float) TripodBlock.PHONE_BASE, 0.5f);
        pose.rotateDegrees(Axis.YP, -s.yaw);
        pose.scale(PHONE_SCALE, PHONE_SCALE, PHONE_SCALE);
        pose.translate(-0.5f, -2f / 16f, -0.5f);
        PhoneTint.submitBody(s.phone, ItemDisplayContext.NONE, pose, collector, s.upLight, OverlayTexture.NO_OVERLAY);

        if (s.screen != null) {
            pose.translate(SX0, SY1, SZ);
            pose.scale(S, -S, S);
            submitImage(pose, collector, s.screen);
        }
        pose.popPose();
    }

    static void submitStand(PoseStack pose, SubmitNodeCollector collector, float legYaw, float yaw,
                            int light, int upLight, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        List<BakedQuad> leg = ClientPlatform.extraModelQuads(mc, LEG_ID);
        List<BakedQuad> base = ClientPlatform.extraModelQuads(mc, BASE_ID);
        List<BakedQuad> head = ClientPlatform.extraModelQuads(mc, HEAD_ID);
        RenderType rt = !base.isEmpty() ? base.get(0).materialInfo().itemRenderType() : Sheets.cutoutBlockItemSheet();
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            turn(pose, legYaw + i * 120f);
            collector.submitCustomGeometry(pose, rt, (entry, vc) -> putQuads(entry, vc, leg, light, overlay));
            pose.popPose();
        }
        pose.pushPose();
        turn(pose, legYaw);
        collector.submitCustomGeometry(pose, rt, (entry, vc) -> putQuads(entry, vc, base, light, overlay));
        pose.popPose();
        pose.pushPose();
        turn(pose, yaw);
        collector.submitCustomGeometry(pose, rt, (entry, vc) -> putQuads(entry, vc, head, upLight, overlay));
        pose.popPose();
    }

    private static void putQuads(PoseStack.Pose entry, VertexConsumer vc, List<BakedQuad> quads, int light, int overlay) {
        QuadInstance qi = new QuadInstance();
        qi.setLightCoords(light);
        qi.setOverlayCoords(overlay);
        for (BakedQuad q : quads) vc.putBakedQuad(entry, q, qi);
    }

    private static void submitImage(PoseStack pose, SubmitNodeCollector collector, Tex tex) {
        collector.submitCustomGeometry(pose, RenderTypes.text(tex.id()), (entry, vc) -> {
            Matrix4f m = entry.pose();
            float w = PhoneItemRenderer.W, h = PhoneItemRenderer.H;
            float v0 = tex.v(0), v1 = tex.v(1);
            int full = LightCoordsUtil.FULL_BRIGHT;
            vc.addVertex(m, 0, 0, 0).setColor(0xFFFFFFFF).setUv(0, v0).setLight(full);
            vc.addVertex(m, 0, h, 0).setColor(0xFFFFFFFF).setUv(0, v1).setLight(full);
            vc.addVertex(m, w, h, 0).setColor(0xFFFFFFFF).setUv(1, v1).setLight(full);
            vc.addVertex(m, w, 0, 0).setColor(0xFFFFFFFF).setUv(1, v0).setLight(full);
        });
    }

    // Das Stativ als Gegenstand (Inventar, Hand): dieselben Teile wie der Block, ohne Handy.
    public static final class UnbakedItem implements SpecialModelRenderer.Unbaked<Void> {
        public static final MapCodec<UnbakedItem> MAP_CODEC = MapCodec.unit(new UnbakedItem());

        @Override
        public MapCodec<? extends SpecialModelRenderer.Unbaked<Void>> type() { return MAP_CODEC; }

        @Override
        public SpecialModelRenderer<Void> bake(SpecialModelRenderer.BakingContext ctx) {
            return new SpecialModelRenderer<>() {
                @Override
                public Void extractArgument(net.minecraft.world.item.ItemStack stack) { return null; }

                @Override
                public void getExtents(Consumer<Vector3fc> consumer) {}

                @Override
                public void submit(Void arg, PoseStack pose, SubmitNodeCollector collector,
                                   int light, int overlay, boolean hasFoil, int outline) {
                    submitStand(pose, collector, 0f, 0f, light, light, overlay);
                }
            };
        }
    }
*///?} else {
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
        PhoneTint.renderBody(be.phone(), pose, buffers, upLight, overlay); // in der Farbe des Handys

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
        BakedModel leg = ClientPlatform.model(LEG_MODEL);
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            turn(pose, legYaw + i * 120f);
            mc.getItemRenderer().renderModelLists(leg, none, light, overlay, pose, vc);
            pose.popPose();
        }
        pose.pushPose();
        turn(pose, legYaw);
        mc.getItemRenderer().renderModelLists(ClientPlatform.model(BASE_MODEL), none, light, overlay, pose, vc);
        pose.popPose();
        pose.pushPose();
        turn(pose, yaw);
        mc.getItemRenderer().renderModelLists(ClientPlatform.model(HEAD_MODEL), none, upLight, overlay, pose, vc);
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
//?}

    /** Um die senkrechte Mittelachse des Blocks drehen (Blickrichtung wie bei Spielern, 0 = Sueden). */
    private static void turn(PoseStack pose, float yaw) {
        pose.translate(0.5f, 0f, 0.5f);
        //? if >=26.4 {
        /*pose.rotateDegrees(Axis.YP, -yaw);
        *///?} else {
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        //?}
        pose.translate(-0.5f, 0f, -0.5f);
    }

}
