package dev.blockphone.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Zeichnet Texturausschnitte in Pixelkoordinaten, auch fuer gespiegelte Kamerabilder. */
public final class PhoneTextures {
    private PhoneTextures() {}

    public static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y,
                            float u, float v, int width, int height, int textureWidth, int textureHeight) {
        blit(graphics, texture, x, y, width, height, u, v, width, height, textureWidth, textureHeight);
    }

    public static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int width, int height,
                            float u, float v, int sourceWidth, int sourceHeight, int textureWidth, int textureHeight) {
        //? if >=26.4 {
        /*graphics.blit(texture, x, y, x + width, y + height,
                u / textureWidth, (u + sourceWidth) / textureWidth,
                v / textureHeight, (v + sourceHeight) / textureHeight);
        *///?} else {
        graphics.blit(texture, x, y, width, height, u, v, sourceWidth, sourceHeight, textureWidth, textureHeight);
        //?}
    }
}
