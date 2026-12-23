package dev.blockphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.File;
import java.util.function.Consumer;

/** Gemeinsamer Zugang zu GPU-Zielen und Bildauslese beider Spielversionen. */
public final class PhoneRenderTargets {
    private PhoneRenderTargets() {}

    static TextureTarget create(String label, int width, int height, boolean depth) {
        //? if >=26.4 {
        /*return new TextureTarget(label, width, height, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM,
                depth ? com.mojang.renderpearl.api.GpuFormat.D32_FLOAT : null);
        *///?} else {
        return new TextureTarget(width, height, depth, Minecraft.ON_OSX);
        //?}
    }

    static PhoneHd.TargetTexture register(ResourceLocation id, RenderTarget target) {
        var handle = new PhoneHd.TargetTexture(target);
        var textures = Minecraft.getInstance().getTextureManager();
        //? if >=26.4 {
        /*textures.registerProvider(id, new net.minecraft.client.renderer.texture.ExternalTextureProvider(handle, (key, directory) -> {}));
        *///?} else {
        textures.register(id, handle);
        //?}
        return handle;
    }

    /** Der Empfaenger besitzt das Bild und schliesst es nach Gebrauch. */
    static void read(RenderTarget target, Consumer<NativeImage> receiver) {
        //? if >=26.4 {
        /*Screenshot.takeScreenshot(target, receiver);
        *///?} else {
        receiver.accept(Screenshot.takeScreenshot(target));
        //?}
    }

    public static void save(File gameDirectory, String name, RenderTarget target, Consumer<Component> feedback) {
        //? if >=26.4 {
        /*Screenshot.grab(gameDirectory, name, target, 1, feedback);
        *///?} else {
        Screenshot.grab(gameDirectory, name, target, feedback);
        //?}
    }

    //? if >=26.4 {
    /*private static net.minecraft.client.renderer.state.gui.GuiRenderState offscreenState;
    private static net.minecraft.client.gui.render.GuiRenderer offscreenRenderer;
    private static net.minecraft.client.renderer.entity.EntityRenderDispatcher offscreenDispatcher;

    static void clear(RenderTarget target, int argb) {
        var enc = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder();
        var color = new org.joml.Vector4f(
                ((argb >> 16) & 0xFF) / 255f,
                ((argb >> 8) & 0xFF) / 255f,
                (argb & 0xFF) / 255f,
                ((argb >>> 24) & 0xFF) / 255f);
        if (target.hasDepth()) {
            enc.clearColorAndDepthTextures(target.getColorTexture(), color, target.getDepthTexture(), 0.0);
        } else {
            enc.clearColorTexture(target.getColorTexture(), color);
        }
    }

    static void copy(RenderTarget src, int sx, int sy, int dstX, int dstY, int w, int h, RenderTarget dst) {
        com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder()
                .copyTextureToTexture(src.getColorTexture(), dst.getColorTexture(), 0, dstX, dstY, sx, sy, w, h);
    }

    // Ein einzelnes Textur-Quad statt eines zweiten HUD-Durchlaufs. Das Hauptziel bleibt gebunden.
    private static net.minecraft.client.renderer.StagedVertexBuffer cameraVertices;
    private static net.minecraft.client.renderer.ProjectionMatrixBuffer cameraProjection;
    private static final net.minecraft.client.renderer.Projection cameraOrtho = new net.minecraft.client.renderer.Projection();

    static void blitCamera(RenderTarget src, RenderTarget dst, float u0, float u1, float v0, float v1) {
        if (cameraVertices == null) {
            cameraVertices = new net.minecraft.client.renderer.StagedVertexBuffer(() -> "Blockphone camera", 256);
            cameraProjection = new net.minecraft.client.renderer.ProjectionMatrixBuffer("Blockphone camera");
        }
        var view = src.getColorTextureView();
        // Die Quelle ist genau doppelt so gross: LINEAR trifft die Mitte von 2x2 Pixeln und mittelt sie. Nur fuers Kamerabild, nicht fuer die Oberflaeche.
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.LINEAR);
        var gui = net.minecraft.client.gui.GuiPipeline.TEXTURED;
        var pipeline = gui.pipeline();
        var texture = net.minecraft.client.gui.render.TextureSetup.singleTexture(view, sampler);
        var quad = new net.minecraft.client.renderer.state.gui.BlitRenderState(gui, texture, new org.joml.Matrix3x2f(),
                0, 0, dst.width, dst.height, u0, u1, v0, v1, -1, null);
        try {
            var draw = cameraVertices.appendDraw(pipeline.getVertexFormatBinding(0), pipeline.getPrimitiveTopology());
            quad.buildVertices(cameraVertices.getVertexBuilder(draw));
            cameraVertices.upload();
            RenderSystem.resizeAllAutoStorageIndexBuffers();
            var data = java.util.Objects.requireNonNull(cameraVertices.getExecuteInfo(draw));
            cameraOrtho.setupOrtho(1000f, 11000f, dst.width, dst.height, true);
            var projection = cameraProjection.getBuffer(cameraOrtho);
            var transform = RenderSystem.getDynamicUniforms().writeTransform(new org.joml.Matrix4f().setTranslation(0f, 0f, -11000f));
            clear(dst, 0xFF000000);
            try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "Blockphone camera crop", net.minecraft.client.renderer.RenderPassLayouts.COLOR_ONLY, dst.getColorTextureView())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("Projection", projection);
                pass.setUniform("DynamicTransforms", transform);
                pass.setUniform("Sampler0", view, sampler);
                pass.setVertexBuffer(0, data.vertexBuffer().slice());
                pass.setIndexBuffer(data.indexBuffer(), data.indexType());
                pass.drawIndexed(data.indexCount(), 1, data.firstIndex(), data.baseVertex(), 0);
            }
        } finally {
            cameraVertices.endFrame();
        }
    }

    static void closeCamera() {
        if (cameraVertices != null) cameraVertices.close();
        if (cameraProjection != null) cameraProjection.close();
        cameraVertices = null;
        cameraProjection = null;
    }

    static void renderGui(Minecraft mc, RenderTarget target, int guiScale, int clearArgb,
                          java.util.function.Consumer<net.minecraft.client.renderer.state.gui.GuiRenderState> draw) {
        clear(target, clearArgb);
        if (offscreenState == null || offscreenDispatcher != mc.getEntityRenderDispatcher()) {
            if (offscreenRenderer != null) offscreenRenderer.close();
            offscreenState = new net.minecraft.client.renderer.state.gui.GuiRenderState();
            offscreenDispatcher = mc.getEntityRenderDispatcher();
            offscreenRenderer = ClientPlatform.createOffscreenGui(mc, offscreenState, offscreenDispatcher);
        }
        offscreenState.reset();
        var win = mc.gameRenderer.gameRenderState().windowRenderState;
        int prevW = win.width, prevH = win.height, prevScale = win.guiScale;
        RenderTarget prevTarget = mc.gameRenderer.mainRenderTarget();
        com.mojang.blaze3d.systems.RenderSystem.backupProjectionMatrix();
        try {
            win.width = target.width;
            win.height = target.height;
            win.guiScale = guiScale;
            ClientPlatform.setMainRenderTarget(mc, target);
            draw.accept(offscreenState);
            offscreenRenderer.render();
        } finally {
            offscreenState.reset();
            ClientPlatform.setMainRenderTarget(mc, prevTarget);
            win.width = prevW;
            win.height = prevH;
            win.guiScale = prevScale;
            com.mojang.blaze3d.systems.RenderSystem.restoreProjectionMatrix();
        }
    }
    *///?}
}
