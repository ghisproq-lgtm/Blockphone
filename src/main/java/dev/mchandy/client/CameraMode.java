package dev.mchandy.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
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
    public static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "camera");

    private static final double MIN_ZOOM = 0.5, MAX_ZOOM = 5.0;
    private static final long SHOT_GAP_MS = 400;

    private static boolean active;
    private static boolean rendering;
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
        zoom = 1.0;
        timerEnd = 0;
        if (TripodClient.hasPlacedPhone() && timerSeconds == 0) timerSeconds = 10; // Stativ: Selbstausloeser gleich an
        ClientCall.cameraMode(true);
    }

    /** Beim Verlassen der Welt: ohne Nachricht an den Server. */
    public static void reset() {
        active = false;
        shotPending = false;
        timerEnd = 0;
        lastThumb = null;
    }

    public static void exit() {
        if (!active) return;
        active = false;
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
                || !(p.getInventory().hasAnyMatching(st -> st.is(MCHandy.PHONE.get())) || TripodClient.hasPlacedPhone())) {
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
        SelfieCamera.View v = SelfieCamera.view(p, pt);
        Entity marker = SelfieCamera.placeMarker(mc, p, v.cam(), v.yaw(), v.pitch());
        if (marker == null) return;
        prevCamera = mc.getCameraEntity();
        prevType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(marker);
        mc.gameRenderer.setRenderHand(false);
        mc.gameRenderer.setRenderBlockOutline(false);
        rendering = true;
    }

    /** RenderFrameEvent.Post: alles zuruecksetzen. */
    public static void endFrame(DeltaTracker delta) {
        if (!rendering) return;
        rendering = false;
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.setRenderHand(true);
        mc.gameRenderer.setRenderBlockOutline(true);
        Entity back = prevCamera != null ? prevCamera : mc.player;
        mc.setCameraEntity(back);
        mc.options.setCameraType(prevType);
        prevCamera = null;
        // Die Kamera rechnet ihre Augenhoehe mit dem zuletzt benutzten Objekt weiter: wieder der Spieler
        if (mc.level != null && back != null) {
            mc.gameRenderer.getMainCamera().setup(mc.level, back, !prevType.isFirstPerson(), prevType.isMirrored(),
                    delta.getGameTimeDeltaPartialTick(true));
        }
    }

    // ------------------------------------------------------------ Oberflaeche

    /** Eigene HUD-Ebene. Alle anderen HUD-Ebenen sind im Foto-Modus aus (siehe MCHandyClient). */
    public static void renderOverlay(GuiGraphics g, DeltaTracker delta) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (shotPending) {
            shotPending = false;
            g.flush();
            capture(mc); // vor dem Zeichnen der Knoepfe: nur die Welt kommt ins Foto
        }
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
        String cam = I18n.get(SelfieCamera.isBackCamera() ? "phone.mchandy.back_camera" : "phone.mchandy.front_camera");
        g.drawString(font, cam, x0 + 6, 5, 0xFFFFFFFF, false);
        String z = zoom < 1.0 ? String.format(java.util.Locale.ROOT, "%.1fx", zoom).substring(1) : String.format(java.util.Locale.ROOT, "%.1fx", zoom);
        g.drawString(font, z, x1 - 6 - font.width(z), 5, zoom != 1.0 ? 0xFFFFD60A : 0xFFFFFFFF, false);
        if (timerSeconds > 0) {
            String t = timerSeconds + "s";
            g.drawCenteredString(font, t, (x0 + x1) / 2, 5, 0xFFFFD60A);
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
            g.pose().translate(cx, h / 2f - 12, 0);
            g.pose().scale(4f, 4f, 1f);
            g.drawCenteredString(font, String.valueOf(Math.max(1, left)), 0, 0, 0xFFFFFFFF);
            g.pose().popPose();
        }

        // letztes Foto unten links
        if (lastThumb != null && now - lastThumbAt < 4000) {
            int tw = 27, th = 48, tx = x0 + 10, ty = h - 50 + 1;
            g.fill(tx - 1, ty - 1, tx + tw + 1, ty + th + 1, 0xFFFFFFFF);
            g.blit(lastThumb.id(), tx, ty, tw, th, 0f, 0f, lastThumb.width(), lastThumb.height(),
                    lastThumb.width(), lastThumb.height());
            if (now - lastThumbAt < 2000) {
                g.drawString(font, I18n.get("camera.mchandy.saved"), tx + tw + 6, ty + th / 2 - 4, 0xFFFFFFFF, false);
            }
        }

        // Hilfe in den dunklen Raendern (oder unten, wenn kein Platz)
        String[] help = {
                I18n.get("camera.mchandy.help_shoot"),
                I18n.get("camera.mchandy.help_switch"),
                I18n.get("camera.mchandy.help_zoom"),
                I18n.get("camera.mchandy.help_timer"),
                I18n.get("camera.mchandy.help_exit"),
        };
        if (x0 > 90) {
            int hy = h / 2 - help.length * 6;
            for (String line : help) {
                g.drawString(font, line, x0 - 8 - font.width(line), hy, 0xFFBBBBBB, false);
                hy += 12;
            }
        }

        // Blitz
        long since = now - flashAt;
        if (since < 300) {
            int a = (int) (230 * (1 - since / 300f));
            g.fill(x0, 0, x1, h, (a << 24) | 0xFFFFFF);
        }
    }

    // ------------------------------------------------------------ Foto

    private static void capture(Minecraft mc) {
        RenderTarget main = mc.getMainRenderTarget();
        NativeImage photo;
        try (NativeImage screen = Screenshot.takeScreenshot(main)) {
            int h = screen.getHeight();
            int w = Math.min(screen.getWidth(), Math.round(h * 9f / 16f));
            photo = new NativeImage(w, h, false);
            screen.copyRect(photo, (screen.getWidth() - w) / 2, 0, 0, 0, w, h, false, false);
        } catch (Exception e) {
            LOG.warn("MC-Handy: Foto konnte nicht aufgenommen werden", e);
            return;
        }
        File file = Photos.newFile();
        NativeImage thumb = Photos.scaleToFit(photo, Photos.thumbW(), Photos.thumbH());
        lastThumb = Photos.putThumb(file, thumb);
        lastThumbAt = System.currentTimeMillis();
        flashAt = lastThumbAt;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.6f, 0.9f));
        Util.ioPool().execute(() -> {
            try {
                photo.writeToFile(file);
                LOG.info("MC-Handy: Foto gespeichert: {}", file.getAbsolutePath());
            } catch (Exception e) {
                LOG.warn("MC-Handy: Foto konnte nicht gespeichert werden ({})", file, e);
            } finally {
                photo.close();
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
