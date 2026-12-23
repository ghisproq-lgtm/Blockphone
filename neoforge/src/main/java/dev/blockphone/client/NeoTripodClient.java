package dev.blockphone.client;

import dev.blockphone.Blockphone;
import dev.blockphone.tripod.TripodBlock;
import dev.blockphone.tripod.Tripods;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
//? if >=26.4 {
/*import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
*///?} else {
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
//?}

import static dev.blockphone.client.TripodClient.*;

public final class NeoTripodClient {
    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class ModEvents {
//? if >=26.4 {
/*        @SubscribeEvent
        public static void registerRenderers(net.neoforged.neoforge.registries.RegisterEvent event) {
            var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "tripod");
            event.register(net.minecraft.client.core.registries.ClientRegistries.BLOCK_ENTITY_RENDERER, id,
                    () -> (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<dev.blockphone.tripod.TripodBlockEntity, TripodRenderer.State>) TripodRenderer::new);
            event.register(net.minecraft.client.core.registries.ClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, id,
                    () -> TripodRenderer.UnbakedItem.MAP_CODEC);
        }

        @SubscribeEvent
        public static void registerHud(RegisterHudLayersEvent event) {
            event.registerAboveAll(LAYER, g -> TripodClient.renderHud(g, g.deltaTracker()));
        }
*///?} else {
        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(Tripods.TRIPOD_BE.get(), TripodRenderer::new);
        }

        @SubscribeEvent
        public static void registerHud(RegisterGuiLayersEvent event) {
            event.registerAboveAll(LAYER, TripodClient::renderHud);
        }
//?}
    }

    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class GameEvents {
        /** Umrisslinie: zeigt immer das ganze Stativ (beide Teile), egal ob unten oder Kopf/Handy gezielt. */
//? if >=26.4 {
/*        @SubscribeEvent
        public static void onHighlight(net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent event) {
            BlockPos hit = event.getBlockPos();
            BlockState state = event.getBlockState();
            if (!state.is(Tripods.TRIPOD.get())) return;
            BlockPos lower = TripodBlock.lowerPos(state, hit);
            var shape = TripodBlock.fullShape(event.getLevel(), lower);
            if (shape.isEmpty()) return;
            event.addCustomRenderer((outline, collector, pose, levelState) -> {
                pose.pushPose();
                try {
                    var camera = levelState.cameraRenderState.pos;
                    pose.translate(lower.getX() - camera.x, lower.getY() - camera.y, lower.getZ() - camera.z);
                    collector.submitShapeOutline(pose, shape, net.minecraft.client.renderer.rendertype.RenderTypes.lines(), 0x66000000, 2.0f, false);
                } finally {
                    pose.popPose();
                }
                return true;
            });
        }
*///?} else {
        @SubscribeEvent
        public static void onHighlight(net.neoforged.neoforge.client.event.RenderHighlightEvent.Block event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            BlockPos hit = event.getTarget().getBlockPos();
            BlockState st = mc.level.getBlockState(hit);
            if (!st.is(Tripods.TRIPOD.get())) return;
            BlockPos lower = TripodBlock.lowerPos(st, hit);
            net.minecraft.world.phys.shapes.VoxelShape shape = TripodBlock.fullShape(mc.level, lower);
            if (shape.isEmpty()) return;
            event.setCanceled(true);
            Vec3 cam = event.getCamera().getPosition();
            double x = lower.getX() - cam.x, y = lower.getY() - cam.y, z = lower.getZ() - cam.z;
            com.mojang.blaze3d.vertex.PoseStack.Pose pose = event.getPoseStack().last();
            com.mojang.blaze3d.vertex.VertexConsumer vc = event.getMultiBufferSource()
                    .getBuffer(net.minecraft.client.renderer.RenderType.lines());
            // wie der normale Umriss von Minecraft: nur die Aussenkanten, schwarz, leicht durchsichtig
            shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
                float dx = (float) (x1 - x0), dy = (float) (y1 - y0), dz = (float) (z1 - z0);
                float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                dx /= len;
                dy /= len;
                dz /= len;
                vc.addVertex(pose, (float) (x0 + x), (float) (y0 + y), (float) (z0 + z))
                        .setColor(0f, 0f, 0f, 0.4f).setNormal(pose, dx, dy, dz);
                vc.addVertex(pose, (float) (x1 + x), (float) (y1 + y), (float) (z1 + z))
                        .setColor(0f, 0f, 0f, 0.4f).setNormal(pose, dx, dy, dz);
            });
        }
//?}
    }
}
