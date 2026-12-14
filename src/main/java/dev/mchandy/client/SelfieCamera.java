package dev.mchandy.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import dev.mchandy.MCHandyConfig;
import dev.mchandy.net.Payloads;
import dev.mchandy.net.Payloads.CallState;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.slf4j.Logger;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Die Selfie-Kamera des Handys: rendert die echte Welt ein zweites Mal von der Position
 * des Handys aus (vor dem Spieler, auf der Seite der Hand mit dem Handy, Blick zurueck
 * auf das Gesicht, folgt der Koerperdrehung). Das Bild wird verkleinert, als eigene
 * Vorschau angezeigt und waehrend eines Gespraechs als JPEG an den Server geschickt.
 */
public final class SelfieCamera {
    private SelfieCamera() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation SMALL_ID = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "selfie");
    private static final ResourceLocation MAIN_ID = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "selfie_main");
    private static final int GL_NEAREST = 9728;
    private static final int GL_LINEAR = 9729;

    private static TextureTarget small;
    private static boolean mainRegistered;
    private static Marker marker;
    private static Level markerLevel;
    private static long lastCapture;
    private static long lastRendered;
    private static long lastFarFrame;
    private static boolean rendering;
    private static boolean backCamera;

    /** Zwischen Front- (Selfie) und Rueckkamera wechseln. */
    public static void toggle() {
        backCamera = !backCamera;
    }

    private static boolean wide;

    /** Weitwinkel (0,5x) im Videoanruf an/aus. */
    public static void toggleWide() {
        wide = !wide;
    }

    public static boolean isWide() {
        return wide;
    }

    /** Normales Sichtfeld der gewaehlten Kamera (senkrecht, Grad). */
    public static double baseFov() {
        return backCamera ? MCHandyConfig.BACK_FOV.get() : MCHandyConfig.FRONT_FOV.get();
    }

    /** Sichtfeld bei einem Zoom (0,5 = Weitwinkel, doppelt so viel im Bild), hoechstens 150 Grad. */
    public static double zoomedFov(double base, double zoom) {
        double half = Math.toRadians(base / 2);
        double f = Math.toDegrees(2 * Math.atan(Math.tan(half) / zoom));
        return Math.min(150, f);
    }

    /** Sichtfeld fuer den Kamera-Durchgang (nur dort, nicht fuer die normale Sicht). */
    public static double fov() {
        if (overrideFov > 0) return overrideFov;
        return wide ? zoomedFov(baseFov(), 0.5) : baseFov();
    }

    public static boolean isBackCamera() {
        return backCamera;
    }

    private static final AtomicBoolean ENCODING = new AtomicBoolean();
    private static int frameId;
    private static final ExecutorService ENCODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MC-Handy video encoder");
        t.setDaemon(true);
        return t;
    });

    // Messwerte fuers Log
    private static long statPasses, statNanos, statFrames, statBytes, statSince = System.currentTimeMillis();

    /** Eigenes Kamerabild oder null, wenn gerade keins gerendert wird. */
    public static Tex texture() {
        if (small == null || System.currentTimeMillis() - lastRendered > 2000) return null;
        return new Tex(SMALL_ID, true);
    }

    /** true, waehrend die Welt fuer die Kamera gerendert wird. */
    public static boolean isRendering() {
        return rendering;
    }

    /** Am Anfang jedes Bildes (RenderFrameEvent.Pre). */
    /**
     * true, solange die Welt normal laeuft. Beim Verlassen gibt es kurz eine Welt ohne Verbindung;
     * wer dann die Welt zeichnet, loest einen Fehler in Minecraft aus.
     */
    static boolean worldReady(Minecraft mc) {
        return mc.level != null && mc.player != null && mc.getConnection() != null && mc.getConnection().getLevel() != null;
    }

    public static void onFrame(DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!worldReady(mc) || player == null || mc.noRender) return;
        if (outsideShots != null) {
            String name = outsideShots;
            outsideShots = null;
            takeOutside(mc, player, delta, name);
        }
        CallState state = ClientCall.state();
        if (!state.isLive() && !ArmPoses.debugActive()) return;
        RenderTarget main = mc.getMainRenderTarget();
        if (main.width <= 0 || main.height <= 0) return;

        long now = System.currentTimeMillis();
        int fps = MCHandyConfig.VIDEO_FPS.get();
        if (now - lastCapture < 1000L / fps) return;
        lastCapture = now;

        long t0 = System.nanoTime();
        if (TripodClient.tooFar(mc)) {
            // Handy auf einem Stativ, das zu weit weg ist: Welt dort nicht zeichnen, Hinweisbild schicken
            if (now - lastFarFrame < 1000) return;
            lastFarFrame = now;
            copyToSmall(mc);
            TripodClient.drawFar(mc, small);
        } else {
            renderWorld(mc, player, delta);
            copyToSmall(mc);
        }
        statNanos += System.nanoTime() - t0;
        statPasses++;
        lastRendered = now;

        if (state == CallState.ACTIVE && MCHandyConfig.SEND_VIDEO.get() && !ClientCall.isCameraOff() && ClientCall.serverHasMod()) {
            readAndSend();
        }
        if (shotAt > 0 && now >= shotAt) {
            shotAt = 0;
            takeShots(mc, player, delta);
        }
        logStats(now);
    }

    // ------------------------------------------------------------ Testbilder (/handyshot)

    private static long shotAt;
    static boolean grabFirstPerson;

    /** Startet den Testmodus und speichert gleich danach Testbilder in run/screenshots. */
    public static void requestShots() {
        ArmPoses.debugUntil = System.currentTimeMillis() + 5000;
        shotAt = System.currentTimeMillis() + 1200;
    }

    /** Nur fuer HandTest: beim naechsten Bild den Spieler von vorne, der Seite, hinten und nah speichern. */
    static String outsideShots;

    private static void takeOutside(Minecraft mc, LocalPlayer p, DeltaTracker delta, String name) {
        float pt = delta.getGameTimeDeltaPartialTick(true);
        Vec3 feet = p.getPosition(pt);
        double rad = Math.toRadians(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot));
        Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Vec3 side = new Vec3(-Math.cos(rad), 0, -Math.sin(rad)).scale(PhoneView.phoneInOffhand(p) ? -1 : 1);
        Vec3 body = feet.add(0, 1.0, 0), hand = feet.add(side.scale(0.35)).add(forward.scale(0.25)).add(0, 0.95, 0);
        renderFrom(mc, p, delta, body.add(forward.scale(2.6)).add(side.scale(0.8)).add(0, 0.4, 0), body, 55);
        saveMain(mc, "hand_" + name + "_vorne", false);
        renderFrom(mc, p, delta, body.add(side.scale(2.6)).add(0, 0.3, 0), body, 55);
        saveMain(mc, "hand_" + name + "_seite", false);
        renderFrom(mc, p, delta, body.add(forward.scale(-2.2)).add(side.scale(0.9)).add(0, 1.0, 0), body, 55);
        saveMain(mc, "hand_" + name + "_hinten", false);
        renderFrom(mc, p, delta, hand.add(side.scale(0.9)).add(forward.scale(0.7)).add(0, 0.5, 0), hand, 50);
        saveMain(mc, "hand_" + name + "_nah", false);
    }

    private static void takeShots(Minecraft mc, LocalPlayer p, DeltaTracker delta) {
        float pt = delta.getGameTimeDeltaPartialTick(true);
        Vec3 eye = p.getEyePosition(pt);
        double rad = Math.toRadians(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot));
        Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Vec3 right = new Vec3(-Math.cos(rad), 0, -Math.sin(rad));
        // 1) Selfie in hoher Aufloesung (Hochkant-Ausschnitt wie im Video), Front- und Rueckkamera
        boolean wasBack = backCamera;
        backCamera = false;
        renderWorld(mc, p, delta);
        saveMain(mc, "selfie", true);
        backCamera = true;
        renderWorld(mc, p, delta);
        saveMain(mc, "selfie_back", true);
        backCamera = wasBack;
        // nah von vorne auf das Handy
        Vec3 close = eye.add(forward.scale(1.3)).add(right.scale(-0.3)).add(0, -0.1, 0);
        renderFrom(mc, p, delta, close, eye.add(forward.scale(0.5)).add(right.scale(0.1)).add(0, -0.1, 0), 50);
        saveMain(mc, "outside_close", false);
        // 2) von aussen: vor dem Spieler, Blick zurueck
        Vec3 front = eye.add(forward.scale(2.2)).add(0, -0.2, 0);
        renderFrom(mc, p, delta, front, eye.add(0, -0.4, 0), 70);
        saveMain(mc, "outside_front", false);
        // 3) von aussen: schraeg von der Handy-Seite
        double side = PhoneView.phoneInOffhand(p) ? -1 : 1;
        Vec3 diag = eye.add(right.scale(1.8 * side)).add(forward.scale(1.2)).add(0, 0.1, 0);
        renderFrom(mc, p, delta, diag, eye.add(forward.scale(0.4)).add(0, -0.4, 0), 70);
        saveMain(mc, "outside_side", false);
        // 4) hinter dem Spieler (sieht man den Bildschirm von hinten?)
        Vec3 back = eye.add(forward.scale(-1.6)).add(right.scale(0.5 * side)).add(0, 0.3, 0);
        renderFrom(mc, p, delta, back, eye.add(forward.scale(0.5)).add(0, -0.4, 0), 70);
        saveMain(mc, "outside_back", false);
        // 5) Ich-Ansicht: nach dem normalen Bild (RenderFrameEvent.Post)
        grabFirstPerson = true;
    }

    private static void renderFrom(Minecraft mc, LocalPlayer p, DeltaTracker delta, Vec3 cam, Vec3 target, double fov) {
        Vec3 dir = target.subtract(cam).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float pitch = (float) Math.toDegrees(-Math.asin(dir.y));
        overrideFov = fov;
        try {
            renderAt(mc, p, delta, cam, yaw, pitch);
        } finally {
            overrideFov = -1;
        }
    }

    private static double overrideFov = -1;

    private static void saveMain(Minecraft mc, String name, boolean portrait) {
        RenderTarget main = mc.getMainRenderTarget();
        java.io.File dir = new java.io.File(mc.gameDirectory, "screenshots");
        dir.mkdirs();
        java.io.File file = new java.io.File(dir, "handyshot-" + name + ".png");
        try (NativeImage full = net.minecraft.client.Screenshot.takeScreenshot(main)) {
            if (portrait) {
                int h = full.getHeight();
                int w = Math.min(full.getWidth(), h / 2);
                try (NativeImage crop = new NativeImage(w, h, false)) {
                    full.copyRect(crop, (full.getWidth() - w) / 2, 0, 0, 0, w, h, false, false);
                    crop.writeToFile(file);
                }
            } else {
                full.writeToFile(file);
            }
            LOG.info("MC-Handy Testbild gespeichert: " + file.getAbsolutePath());
        } catch (Exception e) {
            LOG.warn("MC-Handy: Testbild konnte nicht gespeichert werden", e);
        }
    }

    /** Nach dem normalen Bild: Ich-Ansicht speichern. */
    public static void onFrameEnd() {
        if (!grabFirstPerson) return;
        grabFirstPerson = false;
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "handyshot-firstperson.png", mc.getMainRenderTarget(),
                msg -> LOG.info("MC-Handy Testbild: " + msg.getString()));
    }

    // ------------------------------------------------------------ zweiter Welt-Durchgang

    /** Position und Blickrichtung der Handy-Kamera (vorne: aufs Gesicht, hinten: wohin der Spieler schaut). */
    public record View(Vec3 cam, float yaw, float pitch) {}

    public static View view(LocalPlayer p, float pt) {
        View tripod = TripodClient.cameraView(backCamera); // Handy steht auf dem Stativ: von dort filmen
        if (tripod != null) return tripod;
        boolean offhand = PhoneView.phoneInOffhand(p);
        double rad = Math.toRadians(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot));
        Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Vec3 right = new Vec3(-Math.cos(rad), 0, -Math.sin(rad));
        double side = offhand ? -1 : 1;
        // Feste Haltung: Handy-Position und Blickwinkel haengen nur von der Koerperdrehung ab
        Vec3 cam = phonePosition(p, pt, forward, right, side);
        if (backCamera) {
            return new View(cam, p.getViewYRot(pt), p.getViewXRot(pt)); // filmt, wohin der Spieler schaut
        }
        Vec3 face = p.getPosition(pt).add(0, p.getEyeHeight() - 0.22, 0); // etwas unter das Gesicht zielen: Kopf sitzt im oberen Bilddrittel
        Vec3 dir = face.subtract(cam).normalize();
        return new View(cam, (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), (float) Math.toDegrees(-Math.asin(dir.y)));
    }

    private static void renderWorld(Minecraft mc, LocalPlayer p, DeltaTracker delta) {
        View v = view(p, delta.getGameTimeDeltaPartialTick(true));
        selfiePass = true;
        try {
            renderAt(mc, p, delta, v.cam(), v.yaw(), v.pitch());
        } finally {
            selfiePass = false;
        }
    }

    /** true nur waehrend die Handy-Kamera filmt (nicht bei den Testbildern von aussen). */
    private static boolean selfiePass;

    /** Das eigene Handy nicht ins Kamerabild zeichnen (es saesse direkt vor der Linse). */
    public static boolean hideOwnPhone() {
        return selfiePass || CameraMode.isRendering();
    }

    /** Unsichtbares Hilfs-Objekt an der Kamera-Position (die Welt wird aus seiner Sicht gezeichnet). */
    static Entity placeMarker(Minecraft mc, LocalPlayer p, Vec3 cam, float yaw, float pitch) {
        if (marker == null || markerLevel != mc.level) {
            marker = EntityType.MARKER.create(mc.level);
            markerLevel = mc.level;
        }
        if (marker == null) return null;
        double eyeHeight = p.getEyeHeight();
        marker.setPos(cam.x, cam.y - eyeHeight, cam.z);
        marker.xo = marker.xOld = cam.x;
        marker.yo = marker.yOld = cam.y - eyeHeight;
        marker.zo = marker.zOld = cam.z;
        marker.setYRot(yaw);
        marker.yRotO = yaw;
        marker.setXRot(pitch);
        marker.xRotO = pitch;
        return marker;
    }

    private static void renderAt(Minecraft mc, LocalPlayer p, DeltaTracker delta, Vec3 cam, float yaw, float pitch) {
        if (marker == null || markerLevel != mc.level) {
            marker = EntityType.MARKER.create(mc.level);
            markerLevel = mc.level;
        }
        if (marker == null) return;
        // Die Kamera setzt die Augenhoehe des Spielers obendrauf
        double eyeHeight = p.getEyeHeight();
        marker.setPos(cam.x, cam.y - eyeHeight, cam.z);
        marker.xo = marker.xOld = cam.x;
        marker.yo = marker.yOld = cam.y - eyeHeight;
        marker.zo = marker.zOld = cam.z;
        marker.setYRot(yaw);
        marker.yRotO = yaw;
        marker.setXRot(pitch);
        marker.xRotO = pitch;

        Entity previousCamera = mc.getCameraEntity();
        CameraType previousType = mc.options.getCameraType();
        mc.getMainRenderTarget().bindWrite(true);
        try {
            rendering = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(marker);
            mc.gameRenderer.setRenderHand(false);
            mc.gameRenderer.setRenderBlockOutline(false);
            mc.gameRenderer.renderLevel(delta);
        } finally {
            rendering = false;
            mc.gameRenderer.setRenderHand(true);
            mc.gameRenderer.setRenderBlockOutline(true);
            mc.setCameraEntity(previousCamera != null ? previousCamera : p);
            mc.options.setCameraType(previousType);
        }
    }

    /**
     * Wo das Handy am Ende des ausgestreckten Arms ist: Schulter + Armrichtung
     * (gleiche Winkel wie die Armhaltung in ArmPoses) * Armlaenge mit Handy.
     */
    private static Vec3 phonePosition(LocalPlayer p, float pt, Vec3 forward, Vec3 right, double side) {
        double crouch = p.isCrouching() ? -0.3 : 0;
        double[] o = ArmPoses.phoneOffset();
        return p.getPosition(pt).add(forward.scale(o[0])).add(right.scale(o[1] * side)).add(0, o[2] + crouch, 0);
    }

    // ------------------------------------------------------------ verkleinern

    private static void copyToSmall(Minecraft mc) {
        MCHandyConfig.Quality q = MCHandyConfig.VIDEO_QUALITY.get();
        // Gruppenanruf: kleinere Bilder, damit Netz und Server nicht ueberlastet werden
        int people = ClientCall.members().size() + 1;
        if (people >= 5) q = MCHandyConfig.Quality.LOW;
        else if (people >= 3 && q == MCHandyConfig.Quality.HIGH) q = MCHandyConfig.Quality.MEDIUM;
        int w = q.width;
        int h = q.height;
        RenderTarget main = mc.getMainRenderTarget();
        if (!mainRegistered) {
            mc.getTextureManager().register(MAIN_ID, new TargetTexture(main));
            mainRegistered = true;
        }
        if (small == null || small.width != w || small.height != h) {
            if (small != null) {
                mc.getTextureManager().release(SMALL_ID);
                small.destroyBuffers();
            }
            small = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            small.setClearColor(0f, 0f, 0f, 1f);
            mc.getTextureManager().register(SMALL_ID, new TargetTexture(small));
        }

        small.clear(Minecraft.ON_OSX);
        small.bindWrite(true);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.translation(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        main.setFilterMode(GL_LINEAR);
        try {
            // Hochkant-Ausschnitt aus der Mitte des Bildes
            float mainAspect = main.width / (float) main.height;
            float aspect = w / (float) h;
            float cw = Math.min(1f, aspect / mainAspect);
            float ch = Math.min(1f, mainAspect / aspect);
            int scale = 10000;
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            g.blit(MAIN_ID, 0, 0, w, h,
                    (0.5f - cw / 2) * scale, (0.5f + ch / 2) * scale,
                    Math.round(cw * scale), -Math.round(ch * scale), scale, scale);
        } finally {
            main.setFilterMode(GL_NEAREST);
            RenderSystem.enableDepthTest();
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    // ------------------------------------------------------------ senden

    private static void readAndSend() {
        if (!ENCODING.compareAndSet(false, true)) return; // letztes Bild noch nicht fertig: auslassen
        int w = small.width, h = small.height;
        int[] rgb = new int[w * h];
        try (NativeImage img = new NativeImage(w, h, false)) {
            RenderSystem.bindTexture(small.getColorTextureId());
            img.downloadTexture(0, true);
            img.flipY();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int abgr = img.getPixelRGBA(x, y);
                    int r = abgr & 0xFF, g = (abgr >> 8) & 0xFF, b = (abgr >> 16) & 0xFF;
                    rgb[y * w + x] = (r << 16) | (g << 8) | b;
                }
            }
        }
        float quality = MCHandyConfig.JPEG_QUALITY.get().floatValue();
        ENCODER.execute(() -> {
            try {
                byte[] jpeg = encode(rgb, w, h, quality);
                if (jpeg.length > Payloads.MAX_FRAME_BYTES) jpeg = encode(rgb, w, h, Math.max(0.1f, quality / 2));
                byte[] out = jpeg;
                if (out.length <= Payloads.MAX_FRAME_BYTES) {
                    Minecraft.getInstance().execute(() -> {
                        if (ClientCall.state() == CallState.ACTIVE && !ClientCall.isCameraOff() && ClientCall.serverHasMod()) {
                            // in Teilen hochladen: ein Paket zum Server darf nur ~32 KB gross sein
                            int id = ++frameId;
                            int total = (out.length + Payloads.VIDEO_CHUNK - 1) / Payloads.VIDEO_CHUNK;
                            for (int i = 0; i < total; i++) {
                                int from = i * Payloads.VIDEO_CHUNK;
                                byte[] part = java.util.Arrays.copyOfRange(out, from, Math.min(out.length, from + Payloads.VIDEO_CHUNK));
                                PacketDistributor.sendToServer(new Payloads.VideoUp(id, i, total, backCamera, part));
                            }
                            statFrames++;
                            statBytes += out.length;
                        }
                    });
                }
            } catch (Exception e) {
                LOG.warn("MC-Handy: Kamerabild konnte nicht kodiert werden", e);
            } finally {
                ENCODING.set(false);
            }
        });
    }

    private static byte[] encode(int[] rgb, int w, int h, float quality) throws Exception {
        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        bi.setRGB(0, 0, w, h, rgb, 0, w);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        ByteArrayOutputStream bos = new ByteArrayOutputStream(16 * 1024);
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(bos)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(bi, null, null), param);
        } finally {
            writer.dispose();
        }
        return bos.toByteArray();
    }

    private static void logStats(long now) {
        if (now - statSince < 10_000) return;
        double secs = (now - statSince) / 1000.0;
        LOG.info(String.format("MC-Handy Kamera: %.1f Durchgaenge/s, %.2f ms je Durchgang, %.1f gesendete Bilder/s, %.1f KB je Bild",
                statPasses / secs, statPasses == 0 ? 0 : statNanos / 1e6 / statPasses,
                statFrames / secs, statFrames == 0 ? 0 : statBytes / 1024.0 / statFrames));
        statPasses = statNanos = statFrames = statBytes = 0;
        statSince = now;
    }

    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        if (small != null) {
            mc.getTextureManager().release(SMALL_ID);
            small.destroyBuffers();
            small = null;
        }
        marker = null;
        markerLevel = null;
    }

    /** Macht die Farbtextur eines RenderTarget unter einem Namen verfuegbar. */
    private static final class TargetTexture extends AbstractTexture {
        private final RenderTarget target;

        TargetTexture(RenderTarget target) { this.target = target; }

        @Override
        public int getId() { return target.getColorTextureId(); }

        @Override
        public void releaseId() {}

        @Override
        public void load(ResourceManager resourceManager) {}
    }
}
