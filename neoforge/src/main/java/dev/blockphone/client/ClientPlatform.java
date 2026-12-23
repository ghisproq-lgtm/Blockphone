package dev.blockphone.client;

import dev.blockphone.api.client.RegisterPhoneAppsEvent;
import net.minecraft.client.Minecraft;
//? if >=26.4 {
/*import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
*///?} else {
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
//?}
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "blockphone", value = Dist.CLIENT)
public final class ClientPlatform {
    // @dev
    public static void resize(Minecraft mc) { if (DevHarness.AVAILABLE) AutoShot.resizeOnce(mc); }
    // @end-dev

    public static void registerApps(RegisterPhoneAppsEvent e) {
        net.neoforged.fml.ModLoader.postEventWrapContainerInModOrder(e);
    }

    @SubscribeEvent
    public static void apps(RegisterPhoneAppsEvent e) {
        SettingsApp.Register.apps(e);
        dev.blockphone.client.maps.MapsEvents.registerSettings(e);
    }

//? if >=26.4 {
/*    static void setMainRenderTarget(Minecraft mc, com.mojang.blaze3d.pipeline.RenderTarget target) {
        mc.gameRenderer.mainRenderTarget = target;
    }

    static net.minecraft.client.gui.render.GuiRenderer createOffscreenGui(
            Minecraft mc, net.minecraft.client.renderer.state.gui.GuiRenderState state,
            net.minecraft.client.renderer.entity.EntityRenderDispatcher dispatcher) {
        var renderer = new net.neoforged.neoforge.client.gui.PictureInPictureRendererRegistration<>(
                net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState.class,
                () -> new net.minecraft.client.gui.render.pip.GuiEntityRenderer(dispatcher));
        return new net.minecraft.client.gui.render.GuiRenderer(state, mc.gameRenderer.featureRenderDispatcher(),
                java.util.List.of(renderer));
    }

    private static final java.util.Map<ResourceLocation, StandaloneModelKey<QuadCollection>> EXTRA_MODELS = new java.util.HashMap<>();

    static void registerExtraModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterStandalone event, ResourceLocation... ids) {
        for (var id : ids) {
            var key = EXTRA_MODELS.computeIfAbsent(id, name -> new StandaloneModelKey<>(name::toString));
            event.register(key, SimpleUnbakedStandaloneModel.quadCollection(id));
        }
    }

    static java.util.List<BakedQuad> extraModelQuads(Minecraft mc, ResourceLocation id) {
        var key = EXTRA_MODELS.get(id);
        if (key == null) return java.util.List.of();
        var collection = mc.getModelManager().getStandaloneModel(key);
        return collection == null ? java.util.List.of() : collection.getAll();
    }
*///?} else {
    static ModelResourceLocation standalone(ResourceLocation id) {
        return ModelResourceLocation.standalone(id);
    }

    static BakedModel model(ModelResourceLocation id) {
        return Minecraft.getInstance().getModelManager().getModel(id);
    }

    static BakedQuad tint(int[] vertices, BakedQuad q, TextureAtlasSprite sprite) {
        return new BakedQuad(vertices, q.getTintIndex(), q.getDirection(), sprite, q.isShade(), q.hasAmbientOcclusion());
    }
//?}

    public static void styleField(net.minecraft.client.gui.components.EditBox box) {
//? if <26.4 {
        box.setTextShadow(false);
//?}
    }
}
