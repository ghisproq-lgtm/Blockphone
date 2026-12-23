package dev.blockphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
//? if <26.4 {
import com.mojang.blaze3d.platform.GlStateManager;
//?}
import dev.blockphone.BlockphoneConfig;
//? if <26.4 {
import net.minecraft.client.renderer.texture.AbstractTexture;
//?}
//? if <26.4 {
import net.minecraft.server.packs.resources.ResourceManager;
//?}
//? if <26.4 {
import org.lwjgl.opengl.GL11;
//?}
//? if <26.4 {
import org.lwjgl.opengl.GL30;
//?}

/**
 * Scharfer Handy-Bildschirm im Minecraft-Stil: Jeder Handy-Pixel wird immer zu genau gleich vielen
 * ganzen Bildpunkten (2, 3, 4 ...), nie zu "3,7". Dann sind alle Schrift-Pixel gleich breit und
 * nichts wird weichgezeichnet. Rundungen und Symbole bleiben kantig.
 *
 * <p>Apps rechnen weiter in Handy-Pixeln. Wer Text oder Items vergroessert/verkleinert zeichnet,
 * kann {@link #snapScale(float)} und {@link #snap(float)} benutzen, damit es auf ganzen Bildpunkten landet.
 */
public final class PhoneHd {
    private PhoneHd() {}

    /** Bildpunkte pro Handy-Pixel, waehrend das Handy im Menue gezeichnet wird (0 = gerade nicht). */
    private static int pixels;

    /** true = scharf (Einstellung sharpScreen), false = wie frueher. */
    public static boolean enabled() {
        try {
            return BlockphoneConfig.SHARP_SCREEN.get();
        } catch (RuntimeException e) { // Einstellungen noch nicht geladen
            return true;
        }
    }

    /** Schalter in der Einstellungen-App: schreibt den Wert in config/blockphone-client.toml. */
    static void setEnabled(boolean on) {
        try {
            BlockphoneConfig.SHARP_SCREEN.set(on);
            BlockphoneConfig.SHARP_SCREEN.save();
        } catch (RuntimeException e) { // Einstellungen noch nicht geladen
            com.mojang.logging.LogUtils.getLogger().warn("Scharfer Bildschirm: Einstellung nicht gespeichert", e);
        }
        if (!on) HandScreens.clear();
    }

    /** PhoneScreen: ab jetzt wird das Handy mit p ganzen Bildpunkten pro Handy-Pixel gezeichnet (0 = aus). */
    static void begin(int p) {
        pixels = p;
    }

    static void end() {
        pixels = 0;
    }

    /** Bildpunkte pro Handy-Pixel, waehrend das Handy scharf gezeichnet wird, sonst 0. */
    public static int pixels() {
        return pixels;
    }

    /** true, waehrend das Handy scharf gezeichnet wird. */
    public static boolean active() {
        return pixels > 0;
    }

    /**
     * Vergroesserung so runden, dass ein Pixel (von Schrift oder Item) eine ganze Zahl Bildpunkte breit
     * ist (mindestens 1). Ausserhalb des Handys unveraendert.
     */
    public static float snapScale(float scale) {
        if (pixels <= 0 || scale <= 0) return scale;
        return Math.max(1, Math.round(scale * pixels)) / (float) pixels;
    }

    /** Wie {@link #snapScale(float)}, aber nie groesser als vorher (damit Text sicher in seinen Platz passt). */
    public static float snapScaleDown(float scale) {
        if (pixels <= 0 || scale <= 0) return scale;
        return Math.max(1, (int) Math.floor(scale * pixels + 1e-4f)) / (float) pixels;
    }

    /** Position auf ganze Bildpunkte runden (in Handy-Pixeln). Ausserhalb des Handys unveraendert. */
    public static float snap(float v) {
        if (pixels <= 0) return v;
        return Math.round(v * pixels) / (float) pixels;
    }

    /**
     * Macht die Farbtextur eines RenderTarget unter einem Namen verfuegbar, mit harten Pixeln
     * (kein Weichzeichnen) und kleineren Stufen fuer weite Entfernung wie bei Minecraft-Bloecken.
     */
//? if >=26.4 {
/*    static final class TargetTexture implements net.minecraft.client.renderer.texture.TextureHandle {
        private final RenderTarget target;

        TargetTexture(RenderTarget target) {
            this.target = target;
        }

        @Override
        public com.mojang.renderpearl.api.textures.GpuTextureView textureView() {
            return target.getColorTextureView();
        }

        @Override
        public com.mojang.renderpearl.api.textures.GpuSampler sampler() {
            return com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
                    .getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.NEAREST);
        }
    }
*///?} else {
    static final class TargetTexture extends AbstractTexture {
        private final RenderTarget target;

        TargetTexture(RenderTarget target) {
            this.target = target;
        }

        @Override
        public int getId() {
            return target.getColorTextureId();
        }

        @Override
        public void setFilter(boolean blur, boolean mipmap) {
            GlStateManager._bindTexture(getId());
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }

        /** Nach dem Zeichnen: kleinere Stufen fuer weite Entfernung berechnen (sonst flimmert es). */
        void buildMipmaps() {
            GlStateManager._bindTexture(getId());
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            setFilter(false, true);
        }

        @Override
        public void releaseId() {}

        @Override
        public void load(ResourceManager resourceManager) {}
    }
//?}
}
