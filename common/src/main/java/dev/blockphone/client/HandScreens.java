package dev.blockphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
//? if <26.4 {
import com.mojang.blaze3d.platform.GlStateManager;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
//? if <26.4 {
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
//?}
import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
//? if <26.4 {
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
//?}
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
//? if <26.4 {
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
//?}
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Bildschirme der 3D-Handys in der Hand als fertige Bilder mit vielen Pixeln. Sie werden nur
 * ab und zu neu gezeichnet (im Anruf 20 mal pro Sekunde, sonst 4 mal) und dann wie ein Foto
 * auf das Handy gelegt. Kleinere Stufen (Mipmaps) sorgen dafuer, dass Schrift auch von weitem
 * ruhig aussieht. Alles liegt auf ganzen Bildpunkten, nichts wird weichgezeichnet (Minecraft-Stil).
 */
public final class HandScreens {
    private HandScreens() {}

    private static final Logger LOG = LogUtils.getLogger();
    /** Hoechstens so viele Handys bekommen ein eigenes Bild, die anderen werden direkt gezeichnet. */
    private static final int MAX = 8;
    private static final long FORGET_MS = 3000;

    private static final class Screen {
        final UUID holder;
        final boolean self;
        final ResourceLocation id;
        TextureTarget target;
        PhoneHd.TargetTexture texture;
        long lastDraw, lastUse;
        boolean drawn;

        Screen(UUID holder, boolean self) {
            this.holder = holder;
            this.self = self;
            this.id = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID,
                    "screen/hand_" + (self ? "self" : holder.toString().toLowerCase(Locale.ROOT)));
        }
    }

    private static final Map<UUID, Screen> SCREENS = new HashMap<>();
    private static boolean failed;

    /**
     * Bildpunkte pro Schrift-Pixel des 3D-Bildschirms (80 breit, also 320 x 689 Bildpunkte),
     * 0 = direkt zeichnen wie frueher. Alles im Bild liegt auf diesem Raster (siehe Canvas.grid).
     */
    static final int K = 4;

    /** Bildpunkte pro Handy-Pixel, wenn mit denselben Teilen wie im Menue gezeichnet wird (138 x 297 Handy-Pixel). */
    private static final int MENU_K = 3;
    /** Anrufansicht wie im Menue, fuer das eigene Handy, solange das Menue zu ist. */
    private static final CallView CALL = new CallView();

    /** Das eigene Handy bekommt immer ein fertiges Bild, sonst saehe es anders aus als das Menue. */
    private static int factor(boolean self) {
        return failed || !self && !PhoneHd.enabled() ? 0 : K;
    }

    /**
     * Fertiges Bild fuer den Bildschirm dieses Handys oder null (dann direkt zeichnen).
     * Merkt sich, dass es gebraucht wird; gezeichnet wird es vor dem naechsten Bild.
     */
    static Tex get(UUID holder, boolean self) {
        if (holder == null || factor(self) == 0) return null;
        Screen s = SCREENS.get(holder);
        if (s == null) {
            if (SCREENS.size() >= MAX) return null;
            s = new Screen(holder, self);
            SCREENS.put(holder, s);
        }
        s.lastUse = System.currentTimeMillis();
        return s.drawn ? new Tex(s.id, true) : null;
    }

    /** Vor jedem Bild (RenderFrameEvent.Pre): faellige Bildschirme neu zeichnen, ungenutzte wegwerfen. */
    public static void update(Minecraft mc) {
        if (SCREENS.isEmpty()) return;
        long now = System.currentTimeMillis();
        Iterator<Screen> it = SCREENS.values().iterator();
        try {
            while (it.hasNext()) {
                Screen s = it.next();
                int k = factor(s.self);
                if (k == 0 || now - s.lastUse > FORGET_MS || mc.level == null) {
                    release(mc, s);
                    it.remove();
                    continue;
                }
                PhoneView view = view(mc, s);
                if (view == null) continue;
                if (s.self && s.drawn && mc.screen instanceof PhoneScreen) continue; // zeigt das Menue, siehe mirror
                long interval = view.state() == CallState.NONE && !(s.self && PhoneScreen.parked() != null) ? 250 : 50;
                if (s.drawn && now - s.lastDraw < interval) continue;
                s.lastDraw = now;
                try {
                    draw(mc, s, view, k);
                } catch (RuntimeException e) {
                    LOG.error("Blockphone: could not draw the phone screen as an image, using the old way", e);
                    failed = true;
//? if <26.4 {
                    mc.getMainRenderTarget().bindWrite(true);
//?}
                }
            }
        } finally {
            if (failed) clear();
        }
    }

    private static PhoneView view(Minecraft mc, Screen s) {
        if (s.self) return PhoneView.forSelf();
        Player p = mc.level.getPlayerByUUID(s.holder);
        return p == null ? null : PhoneView.of(p);
    }

    private static void draw(Minecraft mc, Screen s, PhoneView view, int k) {
        // Eigenes Handy und jeder Sperrbildschirm: dieselben Teile wie im Menue. Anrufe auf fremden Handys: Canvas
        boolean menu = s.self || view.state() == CallState.NONE;
        float w = menu ? PhoneScreen.SCREEN_W : PhoneItemRenderer.W, h = menu ? PhoneScreen.SCREEN_H : PhoneItemRenderer.H;
        if (menu) k = MENU_K;
        prepare(mc, s, Math.round(w * k), Math.round(h * k));
//? if >=26.4 {
/*        int fk = k;
        PhoneRenderTargets.renderGui(mc, s.target, fk, 0xFF000000, state -> {
            if (menu) {
                drawMenu(new HandGraphics(mc, state), view);
            } else {
                PhoneItemRenderer.Canvas c = new PhoneItemRenderer.Canvas(mc.font);
                c.grid = fk;
                PhoneItemRenderer.drawScreen(c, view);
                c.drawGui(new GuiGraphics(mc, state, 0, 0));
            }
        });
        s.drawn = true;
*///?} else {
        s.target.clear(Minecraft.ON_OSX);
        s.target.bindWrite(true);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        // Wie auf dem Handy: x nach rechts, y nach unten, Einheit = Schrift-Pixel; z zeigt zum Betrachter
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, menu ? -1000 : -100, menu ? 1000 : 100),
                VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        FogRenderer.setupNoFog();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        try {
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            if (menu) {
                drawMenu(new HandGraphics(mc, buffers), view);
            } else {
                PhoneItemRenderer.Canvas c = new PhoneItemRenderer.Canvas(mc.font);
                c.grid = k; // Schrift, Flaechen und Kreise auf ganze Bildpunkte
                PhoneItemRenderer.drawScreen(c, view);
                c.flush(new PoseStack(), buffers);
            }
            buffers.endBatch();
            opaque();
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            mc.getMainRenderTarget().bindWrite(true);
        }
        s.texture.buildMipmaps();
        s.drawn = true;
//?}
    }

    /** Weggelegte Seite, Sperrbildschirm oder eigener Anruf, gezeichnet wie im Menue (ohne Maus). */
    private static void drawMenu(HandGraphics g, PhoneView view) {
        int w = PhoneScreen.SCREEN_W, h = PhoneScreen.SCREEN_H;
        PhoneHd.begin(MENU_K);
        try {
            PhoneScreen parked = view.own() ? PhoneScreen.parked() : null;
            if (parked != null) {
                parked.renderParked(g, 1f);
                g.flush();
                return;
            }
            if (view.state() == CallState.NONE) LockScreen.draw(g, view.notes(), 0, 0, w, h, -1, -1);
            else CALL.render(g, 0, 0, w, h, -1, -1);
            LockScreen.frame(g, 0, 0, w, h, 0xFFFFFFFF, view.own()); // ohne runde Ecken: das 3D-Modell ist eckig
            g.flush();
        } finally {
            PhoneHd.end();
//? if <26.4 {
            RenderSystem.disableScissor();
//?}
        }
    }

    /** Zeichnet in das Handy-Bild. Die Schere von Minecraft rechnet mit dem Fenster, hier zaehlt das Bild. */
//? if >=26.4 {
/*    static final class HandGraphics extends GuiGraphics {
        private int ox, oy;

        HandGraphics(Minecraft mc, net.minecraft.client.renderer.state.gui.GuiRenderState state) {
            super(mc, state, 0, 0);
        }

        void offset(int x, int y) {
            ox = x;
            oy = y;
        }

        @Override
        public void enableScissor(int x0, int y0, int x1, int y1) {
            super.enableScissor(x0 - ox, y0 - oy, x1 - ox, y1 - oy);
        }
    }

    private static boolean pendingMirror;
    private static double mirrorX, mirrorY, mirrorW, mirrorH;

    static void mirror(double x, double y, double w, double h) {
        pendingMirror = true;
        mirrorX = x;
        mirrorY = y;
        mirrorW = w;
        mirrorH = h;
    }

    public static void flushMirror() {
        if (!pendingMirror) return;
        pendingMirror = false;
        Minecraft mc = Minecraft.getInstance();
        Screen s = mc.player == null ? null : SCREENS.get(mc.player.getUUID());
        if (s == null || !s.self || failed) return;
        RenderTarget main = mc.getMainRenderTarget();
        int x0 = (int) Math.round(mirrorX), x1 = (int) Math.round(mirrorX + mirrorW);
        int y0 = main.height - (int) Math.round(mirrorY + mirrorH), y1 = main.height - (int) Math.round(mirrorY);
        if (x0 < 0 || y0 < 0 || x1 > main.width || y1 > main.height || x1 <= x0 || y1 <= y0) return;
        prepare(mc, s, x1 - x0, y1 - y0);
        PhoneRenderTargets.copy(main, x0, y0, 0, 0, x1 - x0, y1 - y0, s.target);
        s.drawn = true;
        s.lastDraw = 0;
    }
*///?} else {
    static final class HandGraphics extends GuiGraphics {
        private final Deque<ScreenRectangle> scissors = new ArrayDeque<>();
        private int ox, oy;

        HandGraphics(Minecraft mc, MultiBufferSource.BufferSource buffers) {
            super(mc, buffers);
        }

        /** Linke obere Ecke des Bildschirms in den Koordinaten des Zeichnenden. */
        void offset(int x, int y) {
            ox = x;
            oy = y;
        }

        @Override
        public void enableScissor(int x0, int y0, int x1, int y1) {
            ScreenRectangle r = new ScreenRectangle(x0 - ox, y0 - oy, Math.max(0, x1 - x0), Math.max(0, y1 - y0));
            ScreenRectangle outer = scissors.peek();
            if (outer != null) {
                ScreenRectangle both = r.intersection(outer);
                r = both != null ? both : ScreenRectangle.empty();
            }
            scissors.push(r);
            apply();
        }

        @Override
        public void disableScissor() {
            if (!scissors.isEmpty()) scissors.pop();
            apply();
        }

        private void apply() {
            flush();
            ScreenRectangle r = scissors.peek();
            if (r == null) RenderSystem.disableScissor();
            else RenderSystem.enableScissor(r.left() * MENU_K, (PhoneScreen.SCREEN_H - r.bottom()) * MENU_K,
                    r.width() * MENU_K, r.height() * MENU_K);
        }
    }

    /**
     * Menue ist offen: seinen Bildschirm (Bereich in Bildpunkten, y von oben) auf das eigene Handy
     * kopieren. So zeigt das Handy in der Hand immer genau dasselbe Bild.
     */
    static void mirror(double x, double y, double w, double h) {
        Minecraft mc = Minecraft.getInstance();
        Screen s = mc.player == null ? null : SCREENS.get(mc.player.getUUID());
        if (s == null || !s.self || failed) return;
        RenderTarget main = mc.getMainRenderTarget();
        int x0 = (int) Math.round(x), x1 = (int) Math.round(x + w);
        int y0 = main.height - (int) Math.round(y + h), y1 = main.height - (int) Math.round(y); // OpenGL zaehlt von unten
        if (x0 < 0 || y0 < 0 || x1 > main.width || y1 > main.height || x1 <= x0 || y1 <= y0) return;
        prepare(mc, s, x1 - x0, y1 - y0);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, s.target.frameBufferId);
        GlStateManager._glBlitFrameBuffer(x0, y0, x1, y1, 0, 0, x1 - x0, y1 - y0, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        s.target.bindWrite(true);
        opaque();
        main.bindWrite(true);
        s.texture.buildMipmaps();
        s.drawn = true;
        s.lastDraw = 0; // nach dem Schliessen sofort neu zeichnen
    }

    /** Deckkraft ueberall auf voll (halb durchsichtige Flaechen hinterlassen sonst Loecher im Bild). */
    private static void opaque() {
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0f, 0f, 0f, 1f);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.colorMask(true, true, true, true);
    }
//?}

    private static void prepare(Minecraft mc, Screen s, int pw, int ph) {
        if (s.target == null || s.target.width != pw || s.target.height != ph) {
            release(mc, s);
            s.target = PhoneRenderTargets.create("Blockphone display", pw, ph, true);
//? if <26.4 {
            s.target.setClearColor(0f, 0f, 0f, 1f);
//?}
            s.texture = PhoneRenderTargets.register(s.id, s.target);
        }
    }

    private static void release(Minecraft mc, Screen s) {
        if (s.target == null) return;
        mc.getTextureManager().release(s.id);
        s.target.destroyBuffers();
        s.target = null;
        s.texture = null;
        s.drawn = false;
    }

    /** Alles freigeben (beim Verlassen der Welt). */
    static void clear() {
        Minecraft mc = Minecraft.getInstance();
        for (Screen s : SCREENS.values()) release(mc, s);
        SCREENS.clear();
    }
}
