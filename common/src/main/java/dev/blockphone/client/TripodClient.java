package dev.blockphone.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
//? if <26.4 {
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
//?}
import dev.blockphone.Blockphone;
import dev.blockphone.net.TripodPayloads;
import dev.blockphone.tripod.TripodBlock;
import dev.blockphone.tripod.TripodBlockEntity;
import dev.blockphone.tripod.Tripods;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
//? if <26.4 {
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
//?}

/**
 * Client-Seite des Stativs: weiss, wo das eigene Handy steht (vom Server), liefert der
 * Handy-Kamera die Position auf dem Stativ und merkt, wenn das Stativ zu weit weg ist,
 * um die Welt dort zu zeichnen. Dann gibt es statt eines Bildes "Kamera zu weit weg".
 */
public final class TripodClient {
    private TripodClient() {}

    public static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "tripod");

    /** Hoehe der Kamera ueber dem Boden des Stativ-Blocks (oben am Handy). */
    static final double CAMERA_Y = TripodBlock.PHONE_BASE + 0.47;
    /** So weit vor dem Handy sitzt die Kamera (damit das Handy selbst nicht im Bild ist). */
    private static final double CAMERA_FRONT = 0.14;

    private static boolean placed;
    private static ResourceLocation dimension;
    private static BlockPos pos = BlockPos.ZERO;
    private static float lastYaw;

    // ------------------------------------------------------------ Zustand vom Server

    public static void onStatus(TripodPayloads.Status s) {
        Minecraft.getInstance().execute(() -> {
            placed = s.placed();
            dimension = s.dimension();
            pos = s.pos();
        });
    }

    /** true, wenn das eigene Handy gerade auf einem Stativ steht (es zaehlt dann weiter als "dabei"). */
    public static boolean hasPlacedPhone() {
        return placed;
    }

    /** Wo das eigene Handy steht (nur gueltig, wenn {@link #hasPlacedPhone()}). */
    public static BlockPos pos() {
        return pos;
    }

    static void reset() {
        placed = false;
        dimension = null;
        pos = BlockPos.ZERO;
    }

    // ------------------------------------------------------------ Kamera

    /**
     * Position und Blickrichtung der Kamera auf dem Stativ oder null, wenn das Handy nicht auf
     * einem Stativ steht. Vorne (Selfie-Kamera, wie der Bildschirm) schaut in die Richtung des
     * Stativs, die Rueckkamera in die andere.
     */
    public static SelfieCamera.View cameraView(boolean backCamera) {
        if (!placed) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.dimension().location().equals(dimension) && mc.level.isLoaded(pos)) {
            BlockState st = mc.level.getBlockState(pos);
            if (st.is(Tripods.TRIPOD.get())) lastYaw = TripodBlock.yaw(st);
        }
        float yaw = backCamera ? lastYaw + 180f : lastYaw;
        double rad = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Vec3 cam = Vec3.atBottomCenterOf(pos).add(0, CAMERA_Y, 0).add(forward.scale(CAMERA_FRONT));
        return new SelfieCamera.View(cam, yaw, 0f);
    }

    /**
     * true, wenn das Handy auf dem Stativ steht, die Welt dort aber nicht gezeichnet werden kann:
     * andere Dimension, Chunk nicht geladen oder weiter weg als die Sichtweite.
     */
    public static boolean tooFar(Minecraft mc) {
        if (!placed) return false;
        LocalPlayer p = mc.player;
        if (mc.level == null || p == null || !mc.level.dimension().location().equals(dimension)) return true;
        if (!mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return true;
        if (!(mc.level.getBlockEntity(pos) instanceof TripodBlockEntity be) || !be.hasPhone() || !p.getUUID().equals(be.owner())) {
            return true;
        }
        double dx = p.getX() - (pos.getX() + 0.5), dz = p.getZ() - (pos.getZ() + 0.5);
        double max = Math.max(1, mc.options.getEffectiveRenderDistance() - 1) * 16.0;
        return dx * dx + dz * dz > max * max;
    }

    /** Statt eines Kamerabildes: dunkles Bild mit "Kamera zu weit weg" (wird wie ein Videobild verschickt). */
    static void drawFar(Minecraft mc, TextureTarget small) {
        int w = small.width, h = small.height;
//? if >=26.4 {
/*        PhoneRenderTargets.renderGui(mc, small, 1, 0xFF1C1C1E, state ->
                drawFarContent(new GuiGraphics(mc, state, 0, 0), mc.font, w, h));
*///?} else {
        small.bindWrite(true);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.translation(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        try {
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            drawFarContent(g, mc.font, w, h);
            g.flush();
        } finally {
            RenderSystem.enableDepthTest();
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            mc.getMainRenderTarget().bindWrite(true);
        }
//?}
    }

    private static void drawFarContent(GuiGraphics g, Font font, int w, int h) {
        g.fill(0, 0, w, h, 0xFF1C1C1E);
        String title = I18n.get("camera.blockphone.too_far");
        String hint = I18n.get("camera.blockphone.too_far_hint");
        float scale = Math.max(1, (int) ((w * 0.85f) / Math.max(1, font.width(title))));
        drawCentered(g, font, title, w / 2f, h * 0.42f, scale, 0xFFFFFFFF);
        float hs = Math.max(1, (int) ((w * 0.85f) / Math.max(1, font.width(hint))));
        drawCentered(g, font, hint, w / 2f, h * 0.42f + 14 * scale, Math.min(hs, scale), 0xFFAEAEB2);
        // kleines Stativ-Zeichen darueber
        int cx = w / 2, top = (int) (h * 0.42f - 40 * scale);
        int u = Math.max(1, (int) scale);
        g.fill(cx - 4 * u, top, cx + 4 * u, top + 12 * u, 0xFF8E8E93);
        g.fill(cx - u / 2 - 1, top + 12 * u, cx + u / 2 + 1, top + 20 * u, 0xFF8E8E93);
        for (int i = 0; i < 8 * u; i++) {
            g.fill(cx - i - 1, top + 20 * u + i, cx - i + 1, top + 20 * u + i + 1, 0xFF8E8E93);
            g.fill(cx + i - 1, top + 20 * u + i, cx + i + 1, top + 20 * u + i + 1, 0xFF8E8E93);
        }
    }

    private static void drawCentered(GuiGraphics g, Font font, String text, float x, float y, float scale, int color) {
        g.pose().pushPose();
//? if >=26.4 {
/*        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
*///?} else {
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
//?}
        g.drawString(font, text, -font.width(text) / 2, 0, color, false);
        g.pose().popPose();
    }

    // ------------------------------------------------------------ Kamera-App (Foto-Modus)

    /** Hinweise im Foto-Modus, wenn die Kamera auf dem Stativ steht. */
    public static void renderHud(GuiGraphics g, DeltaTracker delta) {
        if (!CameraMode.isActive() || !placed) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        int fw = Math.min(w, Math.round(h * 9f / 16f));
        int x0 = (w - fw) / 2, x1 = x0 + fw;
        if (tooFar(mc)) {
            g.fill(x0, 18, x1, h - 50, 0xFF1C1C1E);
            g.drawCenteredString(font, I18n.get("camera.blockphone.too_far"), w / 2, h / 2 - 10, 0xFFFFFFFF);
            g.drawCenteredString(font, I18n.get("camera.blockphone.too_far_hint"), w / 2, h / 2 + 4, 0xFFAEAEB2);
            return;
        }
        String label = I18n.get("camera.blockphone.tripod");
        int lw = font.width(label) + 10;
        g.fill(w / 2 - lw / 2, 21, w / 2 + lw / 2, 33, 0xA0000000);
        g.drawCenteredString(font, label, w / 2, 23, 0xFFFFD60A);
    }

    // ------------------------------------------------------------ Anmelden

}
