package dev.blockphone.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

//? if >=26.4 {
/*import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import java.util.HashMap;
import java.util.Map;
*///?} else {
import net.minecraft.client.renderer.texture.DynamicTexture;
//?}

/** Besitzt dynamisch geladene Bilder und ihre Texturen auf dem Renderthread. */
public final class PhoneImageTexture {
    //? if >=26.4 {
    /*private static final Map<ResourceLocation, PhoneImageTexture> LIVE = new HashMap<>();
    private final TextureResources texture;
    private NativeImage pixels;
    *///?} else {
    private final DynamicTexture texture;
    //?}

    private PhoneImageTexture(ResourceLocation id, NativeImage image) {
        var manager = Minecraft.getInstance().getTextureManager();
        //? if >=26.4 {
        /*texture = TextureResources.from2dImage(id::toString, image);
        manager.registerProvider(id, new ExternalTextureProvider(texture));
        pixels = image;
        LIVE.put(id, this);
        *///?} else {
        texture = new DynamicTexture(image);
        manager.register(id, texture);
        //?}
    }

    public static PhoneImageTexture register(ResourceLocation id, NativeImage image) {
        release(id);
        try {
            return new PhoneImageTexture(id, image);
        } catch (RuntimeException failure) {
            image.close();
            throw failure;
        }
    }

    public void upload() {
        //? if >=26.4 {
        /*pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
        *///?} else {
        texture.upload();
        //?}
    }

    public void replacePixels(NativeImage image) {
        //? if >=26.4 {
        /*pixels.close();
        pixels = image;
        *///?} else {
        texture.setPixels(image);
        //?}
        upload();
    }

    public static void release(ResourceLocation id) {
        //? if >=26.4 {
        /*PhoneImageTexture previous = LIVE.remove(id);
        if (previous == null) return;
        Minecraft.getInstance().getTextureManager().release(id);
        previous.texture.close();
        previous.pixels.close();
        *///?} else {
        Minecraft.getInstance().getTextureManager().release(id);
        //?}
    }

    public static int pixelAbgr(NativeImage image, int x, int y) {
        //? if >=26.4 {
        /*int argb = image.getPixel(x, y);
        return (argb & 0xFF00FF00) | ((argb & 0x00FF0000) >>> 16) | ((argb & 0x000000FF) << 16);
        *///?} else {
        return image.getPixelRGBA(x, y);
        //?}
    }

    public static void putAbgr(NativeImage image, int x, int y, int abgr) {
        //? if >=26.4 {
        /*image.setPixelABGR(x, y, abgr);
        *///?} else {
        image.setPixelRGBA(x, y, abgr);
        //?}
    }
}
