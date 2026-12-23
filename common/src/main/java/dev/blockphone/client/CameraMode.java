package dev.blockphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;

import java.io.File;

/**
 * Foto-Modus der Kamera-App: das ganze Bild zeigt, was die Handy-Kamera sieht (Selfie oder
 * Rueckkamera). Linksklick macht ein Foto, Mausrad zoomt, C wechselt die Kamera, Esc oder P beendet.
 * Fotos landen als PNG in screenshots/handy (Hochkant 9:16, volle Bildschirmhoehe).
 */
public final class CameraMode {
    private CameraMode() {}

    private static final Logger LOG = LogUtils.getLogger();
    public static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "camera");

    private static final double MIN_ZOOM = 0.5, MAX_ZOOM = 5.0;
    private static final long SHOT_GAP_MS = 400;

    private static boolean active;
    private static boolean rendering;
    private static long completedFrames;

    static long completedFrames() { return completedFrames; }
    private static double zoom = 1.0;
    private static boolean shotPending;
    private static long lastShot;
    private static long timerEnd;
    private static int timerSeconds;
    private static long flashAt;
    private static Photos.Image lastThumb;
    private static long lastThumbAt;
    private static Entity prevCamera;
    private static CameraType prevType = CameraType.FIRST_PERSON;

    public static boolean isActive() {
        return active;
    }

    /** true, waehrend das Hauptbild aus Sicht der Handy-Kamera gezeichnet wird. */
    public static boolean isRendering() {
        return rendering;
    }

    public static double zoom() {
        return zoom;
    }

    public static void enter() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.setScreen(null);
        active = true;
        SelfieCamera.resetAngle();
        zoom = 1.0;
        timerEnd = 0;
        if (TripodClient.hasPlacedPhone() && timerSeconds == 0) timerSeconds = 10; // Stativ: Selbstausloeser gleich an
        ClientCall.cameraMode(true);
    }

    /** Beim Verlassen der Welt: ohne Nachricht an den Server. */
    public static void reset() {
        active = false;
        SelfieCamera.resetArmAim();
        shotPending = false;
        timerEnd = 0;
        lastThumb = null;
    }

    public static void exit() {
        if (!active) return;
        active = false;
        SelfieCamera.resetArmAim();
        shotPending = false;
        timerEnd = 0;
        ClientCall.cameraMode(false);
    }

    /** Ausloeser: sofort oder mit Selbstausloeser. */
    public static void shutter() {
        if (!active || timerEnd > 0) return;
        long now = System.currentTimeMillis();
        if (now - lastShot < SHOT_GAP_MS) return;
        if (timerSeconds > 0) {
            timerEnd = now + timerSeconds * 1000L;
            return;
        }
        lastShot = now;
        shotPending = true;
    }

    /** Selbstausloeser umschalten: aus, 3 s, 10 s. */
    public static void cycleTimer() {
        timerSeconds = timerSeconds == 0 ? 3 : timerSeconds == 3 ? 10 : 0;
    }

    public static void zoomBy(double scroll) {
        double before = zoom;
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * Math.pow(1.15, scroll)));
        if (Math.abs(zoom - 1.0) < 0.04) zoom = 1.0;
        // an 1x kurz einrasten, wie beim echten Handy
        if ((before > 1.0 && zoom < 1.0) || (before < 1.0 && zoom > 1.0)) zoom = 1.0;
    }

    /** Zwischen Weitwinkel (0,5x) und normal (1x) springen. */
    public static void toggleWide() {
        zoom = zoom < 1.0 ? 1.0 : MIN_ZOOM;
    }

    /** Sichtfeld fuer den Foto-Modus (Zoom ueber den Tangens, 0,5x = Weitwinkel). */
    public static double fov() {
        return SelfieCamera.zoomedFov(SelfieCamera.baseFov(), zoom);
    }

    // ------------------------------------------------------------ Bild

    /** RenderFrameEvent.Pre (nach dem Video-Durchgang): Kamera an die Stelle des Handys setzen. */
    public static void beginFrame(DeltaTracker delta) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || !p.isAlive()
                || !(p.getInventory().hasAnyMatching(st -> st.is(Blockphone.PHONE.get())) || TripodClient.hasPlacedPhone())) {
            exit();
            return;
        }
        if (TripodClient.tooFar(mc)) { // Stativ zu weit weg: kein Bild, kein Foto (Hinweis in TripodClient)
            shotPending = false;
            return;
        }
        if (timerEnd > 0 && System.currentTimeMillis() >= timerEnd) {
            timerEnd = 0;
            lastShot = System.currentTimeMillis();
            shotPending = true;
        }
        float pt = delta.getGameTimeDeltaPartialTick(true);
        SelfieCamera.View v = SelfieCamera.photoView(p, pt);
        Entity marker = SelfieCamera.placeMarker(mc, p, v.cam(), v.yaw(), v.pitch());
        if (marker == null) return;
        prevCamera = mc.getCameraEntity();
        prevType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(marker);
//? if <26.4 {
        mc.gameRenderer.setRenderHand(false);
//?}
        mc.gameRenderer.setRenderBlockOutline(false);
        rendering = true;
    }

    /** RenderFrameEvent.Post: alles zuruecksetzen. */
    public static void endFrame(DeltaTracker delta) {
        if (!rendering) return;
        ArmPoses.restoreCameraArms();
        completedFrames++;
        rendering = false;
        Minecraft mc = Minecraft.getInstance();
//? if <26.4 {
        mc.gameRenderer.setRenderHand(true);
//?}
        mc.gameRenderer.setRenderBlockOutline(true);
        Entity back = prevCamera != null ? prevCamera : mc.player;
        mc.setCameraEntity(back);
        mc.options.setCameraType(prevType);
        prevCamera = null;
//? if <26.4 {
        // Die Kamera rechnet ihre Augenhoehe mit dem zuletzt benutzten Objekt weiter: wieder der Spieler
        if (mc.level != null && back != null) {
            mc.gameRenderer.getMainCamera().setup(mc.level, back, !prevType.isFirstPerson(), prevType.isMirrored(),
                    delta.getGameTimeDeltaPartialTick(true));
        }
//?}
    }

    // ------------------------------------------------------------ Oberflaeche

    /** Eigene HUD-Ebene. Alle anderen HUD-Ebenen sind im Foto-Modus aus (siehe BlockphoneClient). */
    public static void renderOverlay(GuiGraphics g, DeltaTracker delta) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
//? if <26.4 {
        if (shotPending) {
            shotPending = false;
            g.flush();
            capture(mc); // vor dem Zeichnen der Knoepfe: nur die Welt kommt ins Foto
        }
//?}
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        int fw = Math.min(w, Math.round(h * 9f / 16f));
        int x0 = (w - fw) / 2, x1 = x0 + fw;
        long now = System.currentTimeMillis();

        // ausserhalb des Hochkant-Bildes abdunkeln
        g.fill(0, 0, x0, h, 0xD0000000);
        g.fill(x1, 0, w, h, 0xD0000000);
        // Drittel-Raster
        int grid = 0x30FFFFFF;
        g.fill(x0 + fw / 3, 0, x0 + fw / 3 + 1, h, grid);
        g.fill(x0 + 2 * fw / 3, 0, x0 + 2 * fw / 3 + 1, h, grid);
        g.fill(x0, h / 3, x1, h / 3 + 1, grid);
        g.fill(x0, 2 * h / 3, x1, 2 * h / 3 + 1, grid);

        // oben: Kamera, Zoom, Selbstausloeser
        g.fill(x0, 0, x1, 18, 0x80000000);
        String cam = I18n.get(SelfieCamera.isBackCamera() ? "phone.blockphone.back_camera" : "phone.blockphone.front_camera");
        g.drawString(font, cam, x0 + 6, 5, 0xFFFFFFFF, false);
        String z = zoom < 1.0 ? String.format(java.util.Locale.ROOT, "%.1fx", zoom).substring(1) : String.format(java.util.Locale.ROOT, "%.1fx", zoom);
        g.drawString(font, z, x1 - 6 - font.width(z), 5, zoom != 1.0 ? 0xFFFFD60A : 0xFFFFFFFF, false);
        if (timerSeconds > 0) {
            String t = timerSeconds + "s";
//? if >=26.4 {
/*            int mid = (x0 + x1) / 2;
            int half = (font.width(t) + 1) / 2;
            int min = x0 + 6 + font.width(cam) + 4 + half;
            int max = x1 - 6 - font.width(z) - 4 - half;
            if (min <= max) {
                g.drawCenteredString(font, t, Math.clamp(mid, min, max), 5, 0xFFFFD60A);
            } else {
                int y = TripodClient.hasPlacedPhone() ? 37 : 23;
                g.fill(mid - half - 4, y - 2, mid + half + 4, y + 10, 0xA0000000);
                g.drawCenteredString(font, t, mid, y, 0xFFFFD60A);
            }
*///?} else {
            g.drawCenteredString(font, t, (x0 + x1) / 2, 5, 0xFFFFD60A);
//?}
        }

        // unten: Ausloeser
        int cx = (x0 + x1) / 2, cy = h - 26;
        g.fill(x0, h - 50, x1, h, 0x80000000);
        circle(g, cx, cy, 15, 0xFFFFFFFF);
        circle(g, cx, cy, 13, 0xFF000000);
        circle(g, cx, cy, 11, timerEnd > 0 ? 0xFFFF3B30 : 0xFFFFFFFF);

        // Countdown
        if (timerEnd > 0) {
            int left = (int) Math.ceil((timerEnd - now) / 1000.0);
            g.pose().pushPose();
//? if >=26.4 {
/*            g.pose().translate(cx, h / 2f - 12);
*///?} else {
            g.pose().translate(cx, h / 2f - 12, 0);
//?}
//? if >=26.4 {
/*            g.pose().scale(4f, 4f);
*///?} else {
            g.pose().scale(4f, 4f, 1f);
//?}
            g.drawCenteredString(font, String.valueOf(Math.max(1, left)), 0, 0, 0xFFFFFFFF);
            g.pose().popPose();
        }

        // letztes Foto unten links
        if (lastThumb != null && now - lastThumbAt < 4000) {
            int tw = 27, th = 48, tx = x0 + 10, ty = h - 50 + 1;
            g.fill(tx - 1, ty - 1, tx + tw + 1, ty + th + 1, 0xFFFFFFFF);
            dev.blockphone.client.PhoneTextures.blit(g, lastThumb.id(), tx, ty, tw, th, 0f, 0f, lastThumb.width(), lastThumb.height(),
                    lastThumb.width(), lastThumb.height());
            if (now - lastThumbAt < 2000) {
                g.drawString(font, I18n.get("camera.blockphone.saved"), tx + tw + 6, ty + th / 2 - 4, 0xFFFFFFFF, false);
            }
        }

        // Hilfe in den dunklen Raendern (oder unten, wenn kein Platz)
        String[] help = {
                I18n.get("camera.blockphone.help_shoot"),
                I18n.get("camera.blockphone.help_switch"),
                I18n.get("camera.blockphone.help_angle"),
                I18n.get("camera.blockphone.help_zoom"),
                I18n.get("camera.blockphone.help_timer"),
                I18n.get("camera.blockphone.help_exit"),
        };
//? if >=26.4 {
/*        drawHelp(g, font, help, w, h, x0);
*///?} else {
        if (x0 > 90) {
            int hy = h / 2 - help.length * 6;
            for (String line : help) {
                g.drawString(font, line, x0 - 8 - font.width(line), hy, 0xFFBBBBBB, false);
                hy += 12;
            }
        }
//?}

        // Blitz
        long since = now - flashAt;
        if (since < 300) {
            int a = (int) (230 * (1 - since / 300f));
            g.fill(x0, 0, x1, h, (a << 24) | 0xFFFFFF);
        }
    }

//? if >=26.4 {
/*    private static void drawHelp(GuiGraphics g, Font font, String[] help, int w, int h, int x0) {
        // Punkte am linken Rand umbrechen, ohne die Uebersetzung abzuschneiden.
        boolean side = x0 - 14 >= 46;
        int right = side ? x0 - 8 : w - 8;
        int width = right - 6;
        int bottom = side ? h - 8 : h - 54;
        int available = bottom - (side ? 8 : 48);
        if (width <= 0 || available <= 0) return;

        var rows = new java.util.ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (String text : help) {
            rows.addAll(font.split(net.minecraft.network.chat.Component.literal(text), width));
        }
        int fullHeight = rows.size() * 12;
        if (fullHeight == 0) return;
        float scale = Math.min(1f, available / (float) fullHeight);
        int actualHeight = Math.round(fullHeight * scale);
        int top = side ? (h - actualHeight) / 2 : bottom - actualHeight;
        if (!side) g.fill(3, top - 2, right + 3, bottom + 2, 0xA0000000);

        g.pose().pushPose();
        try {
            g.pose().translate(right, top);
            g.pose().scale(scale, scale);
            int y = 0;
            for (var row : rows) {
                g.drawString(font, row, -font.width(row), y, 0xFFBBBBBB, false);
                y += 12;
            }
        } finally {
            g.pose().popPose();
        }
    }
*///?}

    // ------------------------------------------------------------ Foto

//? if >=26.4 {
/*    // Nach dem Weltbild und vor der GUI den aktuellen Bildinhalt lesen.
    public static void afterWorldRender() {
        if (!rendering || !shotPending || SelfieCamera.isRendering()) return;
        shotPending = false;
        capture(Minecraft.getInstance());
    }
*///?}

    private static void capture(Minecraft mc) {
        RenderTarget main = mc.getMainRenderTarget();
        var sourceLevel = mc.level;
        try {
            PhoneRenderTargets.read(main, image -> mc.execute(() -> {
                if (mc.level == sourceLevel && sourceLevel != null) {
                    storePhoto(mc, image);
                } else {
                    image.close();
                }
            }));
        } catch (RuntimeException e) {
            LOG.warn("Blockphone: could not read photo", e);
        }
    }

    private static void storePhoto(Minecraft mc, NativeImage image) {
        NativeImage photo = null;
        try (NativeImage screen = image) {
            int h = screen.getHeight();
            int w = Math.min(screen.getWidth(), Math.round(h * 9f / 16f));
            photo = new NativeImage(w, h, false);
            screen.copyRect(photo, (screen.getWidth() - w) / 2, 0, 0, 0, w, h, false, false);
        } catch (Exception e) {
            if (photo != null) photo.close();
            LOG.warn("Blockphone: could not take photo", e);
            return;
        }
        File file = Photos.newFile();
        NativeImage thumb = Photos.scaleToFit(photo, Photos.thumbW(), Photos.thumbH());
        lastThumb = Photos.putThumb(file, thumb);
        lastThumbAt = System.currentTimeMillis();
        flashAt = lastThumbAt;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.6f, 0.9f));
        NativeImage captured = photo;
        Util.ioPool().execute(() -> {
            try {
                captured.writeToFile(file);
                LOG.info("Blockphone: photo saved: {}", file.getAbsolutePath());
            } catch (Exception e) {
                LOG.warn("Blockphone: could not save photo ({})", file, e);
            } finally {
                captured.close();
                mc.execute(Photos::changed);
            }
        });
    }

    private static void circle(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            double mid = dy + 0.5;
            int half = (int) Math.round(Math.sqrt(Math.max(0, r * r - mid * mid)));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }
}
