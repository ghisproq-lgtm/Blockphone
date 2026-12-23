package dev.blockphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
//? if <26.4 {
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
//?}
import com.mojang.logging.LogUtils;
import com.mojang.blaze3d.platform.InputConstants;
import dev.blockphone.Blockphone;
import dev.blockphone.BlockphoneConfig;
import dev.blockphone.net.Payloads;
import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
//? if <26.4 {
import net.minecraft.client.renderer.texture.AbstractTexture;
//?}
import net.minecraft.resources.ResourceLocation;
//? if <26.4 {
import net.minecraft.server.packs.resources.ResourceManager;
//?}
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import dev.blockphone.net.PacketDistributor;
//? if <26.4 {
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
//?}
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
    private static final ResourceLocation SMALL_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "selfie");
    private static final ResourceLocation MAIN_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "selfie_main");
    private static final int GL_NEAREST = 9728;
    private static final int GL_LINEAR = 9729;

    private static TextureTarget small;
    /** Ab 26.4: eigenes Bild, in das die Handy-Kamera die Welt zeichnet (doppelte Aufloesung, danach verkleinert). */
    private static TextureTarget viewTarget;
    private static RenderTarget passTarget;

    /** Waehrend die Handy-Kamera in ihr eigenes Bild zeichnet: dieses Bild, sonst null. */
    public static RenderTarget passTarget() {
        return rendering ? passTarget : null;
    }
    private static boolean mainRegistered;
    private static Marker marker;
    private static Level markerLevel;
    private static long lastCapture;
    private static long lastRendered;
    private static long lastFarFrame;
    /** Wann zuletzt ein Bildschirm das eigene Kamerabild zeigen wollte. */
    private static long lastAsked;
    /** true nach einer Pause der Kamera: das alte Bild nicht mehr zeigen, bis ein neues da ist. */
    private static boolean stale;
    private static boolean rendering;
    private static boolean backCamera;
    private static float yawOffset, pitchOffset;
    private static final SelfieArmAim ARM_AIM = new SelfieArmAim();

    static void resetAngle() {
        yawOffset = pitchOffset = 0;
        resetArmAim();
    }

    static void resetArmAim() {
        ARM_AIM.reset();
    }

    private static boolean handheldFront(LocalPlayer player) {
        return !backCamera && !TripodClient.hasPlacedPhone()
                && (player.getMainHandItem().is(Blockphone.PHONE.get()) || PhoneView.phoneInOffhand(player));
    }

    /** Nur den eigenen Handy-Arm im Frontbild der Foto-App oder des Anrufs schwenken. */
    static boolean isLocalHandheldFront(LivingEntity entity, HumanoidArm arm) {
        var player = Minecraft.getInstance().player;
        return entity != null && entity == player
                && (isFrontCallPass() || (CameraMode.isRendering() && !isRendering()))
                && handheldFront(player) && arm == phoneArm(player);
    }

    static float armPitchRadians() {
        return ARM_AIM.pitchRadians();
    }

    static float armYawRadians() {
        return ARM_AIM.yawRadians();
    }

    private static HumanoidArm phoneArm(LocalPlayer player) {
        return PhoneView.phoneInOffhand(player) ? player.getMainArm().getOpposite() : player.getMainArm();
    }

    private static String cachedAimKeyName;
    private static InputConstants.Key cachedAimKey;

    private static boolean isAimKeyDown(Minecraft mc) {
        if (BlockphoneClient.AIM_CAMERA.isUnbound()) return false;
        String saved = BlockphoneClient.AIM_CAMERA.saveString();
        if (!saved.equals(cachedAimKeyName)) {
            cachedAimKeyName = saved;
            cachedAimKey = InputConstants.getKey(saved);
        }
        InputConstants.Key key = cachedAimKey;
        if (key == null || key.getValue() < 0) return false;
        if (key.getType() == InputConstants.Type.MOUSE) {
            return mc.screen == null && BlockphoneClient.AIM_CAMERA.isDown();
        }
//? if >=26.4 {
        /*return InputConstants.isKeyDown(key.getValue());
        *///?} else {
        return InputConstants.isKeyDown(mc.getWindow().getWindow(), key.getValue());
//?}
    }

    public static boolean moveCamera(double dx, double dy) {
        if (dx == 0 && dy == 0) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.isWindowActive()) return false;
        if (mc.screen != null && !(mc.screen instanceof PhoneScreen)) return false;
        if (!CameraMode.isActive() && (!ClientCall.state().isLive() || ClientCall.isCameraOff())) return false;
        if (!isAimKeyDown(mc)) return false;
        applyAimMovement(mc.player, dx, dy);
        return true;
    }

    static void applyAimMovement(LocalPlayer player, double dx, double dy) {
        if (handheldFront(player)) {
            ARM_AIM.move(dx, dy);
            return;
        }
        yawOffset = Mth.wrapDegrees(yawOffset + (float) dx * 0.15f);
        pitchOffset = Mth.clamp(pitchOffset + (float) dy * 0.15f, -90f, 90f);
    }

    /** Zwischen Front- (Selfie) und Rueckkamera wechseln. */
    public static void toggle() {
        backCamera = !backCamera;
        resetAngle();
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
        return backCamera ? BlockphoneConfig.BACK_FOV.get() : BlockphoneConfig.FRONT_FOV.get();
    }

    /** Sichtfeld bei einem Zoom (0,5 = Weitwinkel, doppelt so viel im Bild), hoechstens 150 Grad. */
    public static double zoomedFov(double base, double zoom) {
        double half = Math.toRadians(base / 2);
        double f = Math.toDegrees(2 * Math.atan(Math.tan(half) / zoom));
        return Math.min(150, f);
    }

    /** Sichtfeld fuer den Kamera-Durchgang (nur dort, nicht fuer die normale Sicht). */
    public static double fov() {
        // @dev
        if (overrideFov > 0) return overrideFov;
        // @end-dev
        return wide ? zoomedFov(baseFov(), 0.5) : baseFov();
    }

    public static boolean isBackCamera() {
        return backCamera;
    }

    private static final AtomicBoolean ENCODING = new AtomicBoolean();
    private static int frameId;
    private static final ExecutorService ENCODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Blockphone video encoder");
        t.setDaemon(true);
        return t;
    });

    // Messwerte fuers Log
    private static long statPasses, statNanos, statFrames, statBytes, statSince = System.currentTimeMillis();

    /** Eigenes Kamerabild oder null, wenn gerade keins gerendert wird. */
    public static Tex texture() {
        lastAsked = System.currentTimeMillis();
        if (small == null || stale || System.currentTimeMillis() - lastRendered > 2000) return null;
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

    /** Zeigt gerade ein Bildschirm das eigene Kamerabild? Handy in der Hand oder offen zaehlt sofort, alles andere (Stativ) meldet sich ueber texture(). */
    private static boolean previewVisible(Minecraft mc, LocalPlayer player) {
        return System.currentTimeMillis() - lastAsked < 1000 || mc.screen instanceof PhoneScreen
                || player.isHolding(Blockphone.PHONE.get());
    }

    public static void onFrame(DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        // Seit 10 s kein Kamerabild (Anruf vorbei oder Kamera aus): Grafikspeicher der Shader-Pipeline der Handy-Kamera freigeben
        if (System.currentTimeMillis() - lastRendered > 10_000) dev.blockphone.client.render.IrisCameraGuard.release();
//? if >=26.4 {
/*        // Neuladen, das im letzten Handybild ausgeloest wurde, jetzt vor allem anderen nachholen
        if (mc.levelExtractor != null) dev.blockphone.client.render.DeferredReload.runPending(mc.levelExtractor::allChanged);
*///?}
//? if >=26.4 {
/*        if (!worldReady(mc) || player == null || !player.isAlive() || mc.gameRenderer.gameRenderState().windowRenderState.isMinimized) return;
*///?} else {
        if (!worldReady(mc) || player == null || !player.isAlive() || mc.noRender) return;
//?}
        // @dev
        if (outsideShots != null) {
            String name = outsideShots;
            outsideShots = null;
            takeOutside(mc, player, delta, name);
        }
        // @end-dev
        CallState state = ClientCall.state();
        // @dev
        if (!state.isLive() && !ArmPoses.debugActive()) return;
        // @end-dev
        // @release if (!state.isLive()) return;
        // Die Welt nur dann ein zweites Mal zeichnen, wenn jemand das Bild bekommt oder sieht
        boolean send = state == CallState.ACTIVE && BlockphoneConfig.SEND_VIDEO.get() && !ClientCall.isCameraOff() && ClientCall.serverHasMod();
        boolean needed = send || !ClientCall.isCameraOff() && previewVisible(mc, player);
        // @dev
        needed |= ArmPoses.debugActive();
        // @end-dev
        if (!needed) {
            stale = true;
            lastCapture = lastFarFrame = 0; // danach sofort ein neues Bild, auch das Hinweisbild
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (main.width <= 0 || main.height <= 0) return;

        long now = System.currentTimeMillis();
        int fps = BlockphoneConfig.VIDEO_FPS.get();
        if (now - lastCapture < 1000L / fps) return;
        lastCapture = now;

        long t0 = System.nanoTime();
        if (TripodClient.tooFar(mc)) {
            // Handy auf einem Stativ, das zu weit weg ist: Welt dort nicht zeichnen, Hinweisbild schicken
            if (now - lastFarFrame < 1000) return;
            lastFarFrame = now;
            copyToSmall(mc, true);
            TripodClient.drawFar(mc, small);
        } else {
//? if >=26.4 {
/*            renderOwn(mc, player, delta);
*///?} else {
            renderWorld(mc, player, delta);
            copyToSmall(mc, false);
//?}
        }
        statNanos += System.nanoTime() - t0;
        statPasses++;
        lastRendered = now;
        stale = false;

        if (send) readAndSend();
        // @dev
        if (shotAt > 0 && now >= shotAt) {
            shotAt = 0;
            takeShots(mc, player, delta);
        }
        // @end-dev
        logStats(now);
    }

    // @dev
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
        try {
            PhoneRenderTargets.read(main, full -> saveTestImage(file, full, portrait));
        } catch (RuntimeException e) {
            LOG.warn("Blockphone: could not read test image", e);
        }
    }

    private static void saveTestImage(java.io.File file, NativeImage image, boolean portrait) {
        try (NativeImage full = image) {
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
            LOG.info("Blockphone test image saved: " + file.getAbsolutePath());
        } catch (Exception e) {
            LOG.warn("Blockphone: could not save test image", e);
        }
    }

    /** Nur fuer FlickerTest: das zuletzt verkleinerte Kamerabild. */
    static void debugRead(java.util.function.Consumer<NativeImage> receiver) {
        if (small != null) PhoneRenderTargets.read(small, receiver);
    }

    /** Nach dem normalen Bild: Ich-Ansicht speichern. */
    public static void onFrameEnd() {
        if (DevHarness.AVAILABLE && Boolean.getBoolean("blockphone.test.flicker")) FlickerTest.frame(Minecraft.getInstance());
        if (!grabFirstPerson) return;
        grabFirstPerson = false;
        Minecraft mc = Minecraft.getInstance();
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "handyshot-firstperson.png", mc.getMainRenderTarget(),
                msg -> LOG.info("Blockphone test image: " + msg.getString()));
    }
    // @end-dev

    // ------------------------------------------------------------ zweiter Welt-Durchgang

    /** Position und Blickrichtung der Handy-Kamera (vorne: aufs Gesicht, hinten: wohin der Spieler schaut). */
    public record View(Vec3 cam, float yaw, float pitch) {}

    public static View view(LocalPlayer p, float pt) {
        return photoView(p, pt);
    }

    static View photoView(LocalPlayer p, float pt) {
        boolean shoulderAim = handheldFront(p);
        View base = baseView(p, pt, shoulderAim);
        return shoulderAim ? base : offsetView(base);
    }

    private static View offsetView(View base) {
        return new View(base.cam(), base.yaw() + yawOffset, Mth.clamp(base.pitch() + pitchOffset, -90f, 90f));
    }

    private static View baseView(LocalPlayer p, float pt, boolean shoulderAim) {
        View tripod = TripodClient.cameraView(backCamera); // Handy steht auf dem Stativ: von dort filmen
        if (tripod != null) return tripod;
        boolean offhand = PhoneView.phoneInOffhand(p);
        double rad = Math.toRadians(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot));
        Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Vec3 right = new Vec3(-Math.cos(rad), 0, -Math.sin(rad));
        double side = offhand ? -1 : 1;
        if (shoulderAim) {
            side = phoneArm(p) == HumanoidArm.RIGHT ? 1 : -1;
        }
        Vec3 cam = phonePosition(p, pt, forward, right, side,
                shoulderAim ? armPitchRadians() : 0f, shoulderAim ? armYawRadians() : 0f);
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

    /** Nur der echte Frontkamera-Weltdurchgang im Anruf, nie eine normale Ego-Ansicht. */
    public static boolean isFrontCallPass() {
        return selfiePass && rendering && !backCamera;
    }

    /** Das eigene Handy nicht ins Kamerabild zeichnen (es saesse direkt vor der Linse). */
    public static boolean hideOwnPhone() {
        return selfiePass || CameraMode.isRendering();
    }

    /**
     * true, wenn die eigene Figur in dieses Handy-Kamerabild gehoert: Frontkamera immer, Rueckkamera nur vom
     * Stativ aus (dort kann man davor stehen; in der Hand ist man immer hinter ihr).
     */
    public static boolean showOwnFigure() {
        return hideOwnPhone() && (!backCamera || TripodClient.hasPlacedPhone());
    }

    /** Unsichtbares Hilfs-Objekt an der Kamera-Position (die Welt wird aus seiner Sicht gezeichnet). */
    static Entity placeMarker(Minecraft mc, LocalPlayer p, Vec3 cam, float yaw, float pitch) {
        if (marker == null || markerLevel != mc.level) {
//? if >=26.4 {
/*            marker = new Marker(net.minecraft.world.entity.EntityTypes.MARKER, mc.level);
            marker.setId(-1);
*///?} else {
            marker = EntityType.MARKER.create(mc.level);
//?}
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
        if (placeMarker(mc, p, cam, yaw, pitch) == null) return;

        Entity previousCamera = mc.getCameraEntity();
        CameraType previousType = mc.options.getCameraType();
//? if <26.4 {
        mc.getMainRenderTarget().bindWrite(true);
//?}
        try {
            rendering = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(marker);
//? if <26.4 {
            mc.gameRenderer.setRenderHand(false);
//?}
            mc.gameRenderer.setRenderBlockOutline(false);
//? if >=26.4 {
/*            mc.gameRenderer.update(delta);
            mc.gameRenderer.extract(delta, true);
            mc.gameRenderer.renderLevel();
*///?} else {
            mc.gameRenderer.renderLevel(delta);
//?}
        } finally {
            rendering = false;
            ArmPoses.restoreCameraArms();
//? if <26.4 {
            mc.gameRenderer.setRenderHand(true);
//?}
            mc.gameRenderer.setRenderBlockOutline(true);
            mc.setCameraEntity(previousCamera != null ? previousCamera : p);
            mc.options.setCameraType(previousType);
        }
    }

    /**
     * Wo das Handy am Ende des ausgestreckten Arms ist: Schulter + Armrichtung
     * (gleiche Winkel wie die Armhaltung in ArmPoses) * Armlaenge mit Handy.
     */
    private static Vec3 phonePosition(LocalPlayer p, float pt, Vec3 forward, Vec3 right, double side, float pitch, float yaw) {
        double crouch = p.isCrouching() ? -0.3 : 0;
        double[] o = ArmPoses.phoneOffset(pitch, yaw * side);
        return p.getPosition(pt).add(forward.scale(o[0])).add(right.scale(o[1] * side)).add(0, o[2] + crouch, 0);
    }

//? if >=26.4 {
/*    /^* Welt direkt in ein eigenes Bild im Hochformat zeichnen und verkleinern. Das Spielbild bleibt unberuehrt. ^/
    private static void renderOwn(Minecraft mc, LocalPlayer player, DeltaTracker delta) {
        BlockphoneConfig.Quality q = videoQuality();
        int w = q.width * 2, h = q.height * 2;
        if (viewTarget == null || viewTarget.width != w || viewTarget.height != h) {
            if (viewTarget != null) viewTarget.destroyBuffers();
            viewTarget = PhoneRenderTargets.create("Blockphone camera view", w, h, true);
        }
        PhoneRenderTargets.clear(viewTarget, 0xFF000000);
        passTarget = viewTarget;
        dev.blockphone.client.render.IrisCameraGuard.begin(mc);
        try {
            renderWorld(mc, player, delta);
        } finally {
            dev.blockphone.client.render.IrisCameraGuard.end(mc);
            passTarget = null;
        }
        dev.blockphone.client.render.SodiumCameraGuard.afterPass(mc);
        copyToSmall(mc, false, viewTarget);
    }
*///?}

    // ------------------------------------------------------------ verkleinern

    private static BlockphoneConfig.Quality videoQuality() {
        BlockphoneConfig.Quality q = BlockphoneConfig.VIDEO_QUALITY.get();
        // Gruppenanruf: kleinere Bilder, damit Netz und Server nicht ueberlastet werden
        int people = ClientCall.members().size() + 1;
        if (people >= 5) q = BlockphoneConfig.Quality.LOW;
        else if (people >= 3 && q == BlockphoneConfig.Quality.HIGH) q = BlockphoneConfig.Quality.MEDIUM;
        return q;
    }

//? if <26.4 {
    /**
     * Minecraft leert den Hintergrund mit Alpha 0, und der Textur-Shader laesst solche Pixel aus: Am Horizont blieb
     * ein schwarzer Streifen. Farben bleiben, nur Alpha wird ueberall 1.
     */
    private static void opaque(RenderTarget target) {
        target.bindWrite(false);
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0f, 0f, 0f, 1f);
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.colorMask(true, true, true, true);
    }
//?}

    private static void copyToSmall(Minecraft mc, boolean hint) {
        copyToSmall(mc, hint, null);
    }

    /** source == null: Ausschnitt aus der Mitte des Spielbilds, sonst das ganze eigene Kamerabild. */
    private static void copyToSmall(Minecraft mc, boolean hint, RenderTarget source) {
        BlockphoneConfig.Quality q = videoQuality();
        int w = q.width;
        int h = q.height;
        RenderTarget main = mc.getMainRenderTarget();
//? if <26.4 {
        if (!mainRegistered) {
            mc.getTextureManager().register(MAIN_ID, new TargetTexture(main));
            mainRegistered = true;
        }
//?}
        boolean depth = false;
//? if >=26.4 {
        /*// Nur die Stativ-Hinweistafel braucht ein vollstaendiges GUI-Ziel.
        depth = hint;
        *///?}
        if (small == null || small.width != w || small.height != h
//? if >=26.4 {
                /*|| small.hasDepth() != depth
                *///?}
                ) {
            if (small != null) {
                mc.getTextureManager().release(SMALL_ID);
                small.destroyBuffers();
            }
            small = PhoneRenderTargets.create("Blockphone camera", w, h, depth);
//? if <26.4 {
            small.setClearColor(0f, 0f, 0f, 1f);
//?}
//? if >=26.4 {
/*            PhoneRenderTargets.register(SMALL_ID, small);
*///?} else {
            mc.getTextureManager().register(SMALL_ID, new TargetTexture(small));
//?}
        }

//? if >=26.4 {
/*        float mainAspect = main.width / (float) main.height;
        float aspect = w / (float) h;
        float cw = Math.min(1f, aspect / mainAspect);
        float ch = Math.min(1f, mainAspect / aspect);
        float u0 = 0.5f - cw / 2f, u1 = 0.5f + cw / 2f;
        float v0 = 0.5f + ch / 2f, v1 = 0.5f - ch / 2f;
        if (source != null) PhoneRenderTargets.blitCamera(source, small, 0f, 1f, 1f, 0f);
        else if (!hint) PhoneRenderTargets.blitCamera(main, small, u0, u1, v0, v1);
*///?} else {
        opaque(main);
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
            dev.blockphone.client.PhoneTextures.blit(g, MAIN_ID, 0, 0, w, h,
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
//?}
    }

    // ------------------------------------------------------------ senden

    /**
     * ENCODING wird genau einmal wieder frei: hier, wenn das Lesen nicht startet, sonst in encodeAndSend.
     * Ab 26.4 kommt das Bild erst ein paar Bilder spaeter; bis dahin startet kein neues.
     */
    private static void readAndSend() {
        if (!ENCODING.compareAndSet(false, true)) return; // letztes Bild noch nicht fertig: auslassen
        final boolean capturedBackCamera = backCamera;
        int w = small.width, h = small.height;
        try {
            PhoneRenderTargets.read(small, img -> encodeAndSend(img, w, h, capturedBackCamera));
        } catch (RuntimeException e) {
            ENCODING.set(false);
            LOG.warn("Blockphone: could not read camera image", e);
        }
    }

    /** Wirft keine RuntimeException: ab 26.4 laeuft das in Minecrafts Warteschlange und wuerde das Spiel beenden. */
    private static void encodeAndSend(NativeImage image, int w, int h, boolean capturedBackCamera) {
        boolean started = false;
        try (NativeImage img = image) {
            int[] rgb = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int abgr = PhoneImageTexture.pixelAbgr(img, x, y);
                    int r = abgr & 0xFF, g = (abgr >> 8) & 0xFF, b = (abgr >> 16) & 0xFF;
                    rgb[y * w + x] = (r << 16) | (g << 8) | b;
                }
            }
            startEncoder(rgb, w, h, capturedBackCamera);
            started = true; // ab jetzt gibt der Encoder-Thread frei
        } catch (RuntimeException e) {
            LOG.warn("Blockphone: could not process camera image", e);
        } finally {
            if (!started) ENCODING.set(false);
        }
    }

    private static void startEncoder(int[] rgb, int w, int h, boolean capturedBackCamera) {
        float quality = BlockphoneConfig.JPEG_QUALITY.get().floatValue();
        ENCODER.execute(() -> {
            try {
                byte[] jpeg = encode(rgb, w, h, quality);
                if (jpeg.length > Payloads.MAX_FRAME_BYTES) jpeg = encode(rgb, w, h, Math.max(0.1f, quality / 2));
                byte[] out = jpeg;
                if (out.length <= Payloads.MAX_FRAME_BYTES) {
                    Minecraft.getInstance().execute(() -> {
                        LocalPlayer player = Minecraft.getInstance().player;
                        if (player != null && player.isAlive() && ClientCall.state() == CallState.ACTIVE && !ClientCall.isCameraOff() && ClientCall.serverHasMod()) {
                            // in Teilen hochladen: ein Paket zum Server darf nur ~32 KB gross sein
                            int id = ++frameId;
                            int total = (out.length + Payloads.VIDEO_CHUNK - 1) / Payloads.VIDEO_CHUNK;
                            for (int i = 0; i < total; i++) {
                                int from = i * Payloads.VIDEO_CHUNK;
                                byte[] part = java.util.Arrays.copyOfRange(out, from, Math.min(out.length, from + Payloads.VIDEO_CHUNK));
                                PacketDistributor.sendToServer(new Payloads.VideoUp(id, i, total, capturedBackCamera, part));
                            }
                            statFrames++;
                            statBytes += out.length;
                        }
                    });
                }
            } catch (Exception e) {
                LOG.warn("Blockphone: could not encode camera image", e);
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
        LOG.info(String.format("Blockphone Kamera: %.1f Durchgaenge/s, %.2f ms je Durchgang, %.1f gesendete Bilder/s, %.1f KB je Bild",
                statPasses / secs, statPasses == 0 ? 0 : statNanos / 1e6 / statPasses,
                statFrames / secs, statFrames == 0 ? 0 : statBytes / 1024.0 / statFrames));
        statPasses = statNanos = statFrames = statBytes = 0;
        statSince = now;
    }

    public static void clear() {
        resetAngle();
        Minecraft mc = Minecraft.getInstance();
        if (small != null) {
            mc.getTextureManager().release(SMALL_ID);
            small.destroyBuffers();
            small = null;
        }
        if (viewTarget != null) {
            viewTarget.destroyBuffers();
            viewTarget = null;
        }
        dev.blockphone.client.render.IrisCameraGuard.release();
        marker = null;
        markerLevel = null;
    }

//? if <26.4 {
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
//?}
}
