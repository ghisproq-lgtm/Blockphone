package dev.blockphone.client;

import dev.blockphone.api.client.RegisterPhoneAppsEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

public final class ClientPlatform {
    public static void resize(Minecraft mc) {
        String size = System.getProperty("blockphone.autoshot.size", "");
        if (size.matches("[0-9]+x[0-9]+")) {
            String[] parts = size.split("x");
            mc.getWindow().setWindowed(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        }
    }
    public static void registerApps(RegisterPhoneAppsEvent e) {
        SettingsApp.Register.apps(e);
        dev.blockphone.client.maps.MapsEvents.registerSettings(e);
        net.fabricmc.loader.api.FabricLoader.getInstance().invokeEntrypoints("blockphone:apps",
                java.util.function.Consumer.class, listener -> listener.accept(e));
    }

    static ModelResourceLocation standalone(ResourceLocation id) {
        return new ModelResourceLocation(id, "standalone");
    }

    static BakedModel model(ModelResourceLocation id) {
        return Minecraft.getInstance().getModelManager().getModel(id.id());
    }

    static BakedQuad tint(int[] vertices, BakedQuad q, TextureAtlasSprite sprite) {
        return new BakedQuad(vertices, q.getTintIndex(), q.getDirection(), sprite, q.isShade());
    }

    public static void styleField(net.minecraft.client.gui.components.EditBox box) {
        // Vanilla hat keinen Schalter fuer den Textschatten.
    }
}
