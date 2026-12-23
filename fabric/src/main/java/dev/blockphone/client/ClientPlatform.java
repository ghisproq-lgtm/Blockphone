package dev.blockphone.client;

import dev.blockphone.api.client.RegisterPhoneAppsEvent;
import net.minecraft.client.Minecraft;
//? if >=26.4 {
/*import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricModelManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.SimpleUnbakedExtraModel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
*///?} else {
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
//?}
import net.minecraft.resources.ResourceLocation;

public final class ClientPlatform {
    // @dev
    public static void resize(Minecraft mc) {
        String size = System.getProperty("blockphone.autoshot.size", "");
        if (size.matches("[0-9]+x[0-9]+")) {
            String[] parts = size.split("x");
            mc.getWindow().setWindowed(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        }
    }
    // @end-dev
    public static void registerApps(RegisterPhoneAppsEvent e) {
        SettingsApp.Register.apps(e);
        dev.blockphone.client.maps.MapsEvents.registerSettings(e);
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        loader.invokeEntrypoints("blockphone:register_apps", dev.blockphone.api.client.PhoneAppEntrypoint.class,
                listener -> listener.registerApps(e));
        // Bestehende Add-ons behalten ihren urspruenglichen Consumer-Entrypoint.
        loader.invokeEntrypoints("blockphone:apps",
                java.util.function.Consumer.class, listener -> listener.accept(e));
    }

//? if >=26.4 {
/*    static void setMainRenderTarget(Minecraft mc, com.mojang.blaze3d.pipeline.RenderTarget target) {
        ((dev.blockphone.mixin.GameRendererAccessor) mc.gameRenderer).blockphone$setMainRenderTarget(target);
    }

    static net.minecraft.client.gui.render.GuiRenderer createOffscreenGui(
            Minecraft mc, net.minecraft.client.renderer.state.gui.GuiRenderState state,
            net.minecraft.client.renderer.entity.EntityRenderDispatcher dispatcher) {
        return new net.minecraft.client.gui.render.GuiRenderer(state, mc.gameRenderer.featureRenderDispatcher(),
                java.util.List.of(new net.minecraft.client.gui.render.pip.GuiEntityRenderer(dispatcher)));
    }

    private static final Map<ResourceLocation, ExtraModelKey<QuadCollection>> EXTRA_MODELS = new HashMap<>();

    static void registerExtraModels(ResourceLocation... ids) {
        for (ResourceLocation id : ids) {
            EXTRA_MODELS.computeIfAbsent(id, key -> ExtraModelKey.create(key::toString));
        }
        ModelLoadingPlugin.register(ctx -> EXTRA_MODELS.forEach((id, key) ->
                ctx.addModel(key, new SimpleUnbakedExtraModel<>(id, (resolved, baker) ->
                        resolved.bakeTopGeometry(resolved.getTopTextureSlots(), baker, BlockModelRotation.IDENTITY)))));
    }

    static List<BakedQuad> extraModelQuads(Minecraft mc, ResourceLocation id) {
        ExtraModelKey<QuadCollection> key = EXTRA_MODELS.get(id);
        if (key == null) return List.of();
        QuadCollection qc = ((FabricModelManager) mc.getModelManager()).getModel(key);
        return qc != null ? qc.getAll() : List.of();
    }
*///?} else {
    static ModelResourceLocation standalone(ResourceLocation id) {
        return new ModelResourceLocation(id, "standalone");
    }

    static BakedModel model(ModelResourceLocation id) {
        return Minecraft.getInstance().getModelManager().getModel(id.id());
    }

    static BakedQuad tint(int[] vertices, BakedQuad q, TextureAtlasSprite sprite) {
        return new BakedQuad(vertices, q.getTintIndex(), q.getDirection(), sprite, q.isShade());
    }
//?}

    public static void styleField(net.minecraft.client.gui.components.EditBox box) {
        // Vanilla hat keinen Schalter fuer den Textschatten.
    }
}
