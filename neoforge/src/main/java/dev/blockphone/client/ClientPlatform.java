package dev.blockphone.client;

import dev.blockphone.api.client.RegisterPhoneAppsEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "blockphone", value = Dist.CLIENT)
public final class ClientPlatform {
    public static void resize(Minecraft mc) { AutoShot.resizeOnce(mc); }

    public static void registerApps(RegisterPhoneAppsEvent e) {
        net.neoforged.fml.ModLoader.postEventWrapContainerInModOrder(e);
    }

    @SubscribeEvent
    public static void apps(RegisterPhoneAppsEvent e) {
        SettingsApp.Register.apps(e);
        dev.blockphone.client.maps.MapsEvents.registerSettings(e);
    }

    static ModelResourceLocation standalone(ResourceLocation id) {
        return ModelResourceLocation.standalone(id);
    }

    static BakedModel model(ModelResourceLocation id) {
        return Minecraft.getInstance().getModelManager().getModel(id);
    }

    static BakedQuad tint(int[] vertices, BakedQuad q, TextureAtlasSprite sprite) {
        return new BakedQuad(vertices, q.getTintIndex(), q.getDirection(), sprite, q.isShade(), q.hasAmbientOcclusion());
    }

    public static void styleField(net.minecraft.client.gui.components.EditBox box) {
        box.setTextShadow(false);
    }
}
