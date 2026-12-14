package dev.mchandy.client;

import net.minecraft.resources.ResourceLocation;

/**
 * Ein Bild fuer den Handy-Bildschirm. flipped = true bei Render-Zielen,
 * die in OpenGL kopfueber liegen (v muss umgedreht werden).
 */
public record Tex(ResourceLocation id, boolean flipped) {
    /** v-Koordinate fuer eine Bildhoehe 0 (oben) .. 1 (unten). */
    public float v(float y) {
        return flipped ? 1f - y : y;
    }
}
