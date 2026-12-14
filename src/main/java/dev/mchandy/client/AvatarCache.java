package dev.mchandy.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.mchandy.MCHandy;
import dev.mchandy.net.AvatarPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Das "Kamerabild": ein Spielermodell mit echtem Skin, das mit der uebertragenen
 * Haltung in eine eigene Textur gezeichnet wird (Brustbild, leicht von unten und
 * von der Seite der Hand, die das Handy haelt).
 */
public final class AvatarCache {
    private AvatarCache() {}

    public static final int TEX_W = 128;
    public static final int TEX_H = 272;

    private static final float SCALE = 140f;      // Pixel pro Block
    private static final float HEAD_TOP_Y = 46f;  // wo der Kopf oben anfaengt
    private static final long FRAME_MS = 33;      // hoechstens ~30 Bilder pro Sekunde
    private static final long ACTIVE_MS = 500;    // so lange nach der letzten Anfrage wird gezeichnet
    private static final long FORGET_MS = 10_000;
    private static final int MAX_PER_FRAME = 6;

    private static final class Avatar {
        final UUID id;
        String name = "";
        AvatarPose pose = AvatarPose.NEUTRAL;
        long lastRequest;
        long lastRender;
        boolean rendered;
        TextureTarget target;
        ResourceLocation tex;
        AvatarPlayer dummy;
        ClientLevel level;

        Avatar(UUID id) { this.id = id; }
    }

    private static final Map<UUID, Avatar> AVATARS = new HashMap<>();

    /**
     * Fordert das Kamerabild eines Spielers an. Gibt die Textur zurueck, sobald
     * sie einmal gezeichnet wurde, sonst null.
     */
    public static ResourceLocation request(UUID id, String name, AvatarPose pose) {
        if (id == null) return null;
        Avatar a = AVATARS.computeIfAbsent(id, Avatar::new);
        a.name = name == null ? "" : name;
        a.pose = pose == null ? AvatarPose.NEUTRAL : pose;
        a.lastRequest = System.currentTimeMillis();
        return a.rendered ? a.tex : null;
    }

    /** Am Anfang jedes Bildes aufrufen (RenderFrameEvent.Pre). */
    public static void renderAll() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        if (!SelfieCamera.worldReady(mc)) return;
        long now = System.currentTimeMillis();
        int done = 0;
        List<UUID> forget = new ArrayList<>();
        for (Avatar a : AVATARS.values()) {
            if (now - a.lastRequest > FORGET_MS) {
                forget.add(a.id);
                continue;
            }
            if (done < MAX_PER_FRAME && now - a.lastRequest < ACTIVE_MS && now - a.lastRender >= FRAME_MS) {
                try {
                    render(mc, a);
                } catch (RuntimeException ex) {
                    mc.getMainRenderTarget().bindWrite(true);
                    throw ex;
                }
                a.lastRender = now;
                a.rendered = true;
                done++;
            }
        }
        for (UUID id : forget) destroy(mc, AVATARS.remove(id));
    }

    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        for (Avatar a : AVATARS.values()) destroy(mc, a);
        AVATARS.clear();
    }

    private static void destroy(Minecraft mc, Avatar a) {
        if (a == null || a.target == null) return;
        mc.getTextureManager().release(a.tex);
        a.target.destroyBuffers();
        a.target = null;
    }

    private static void render(Minecraft mc, Avatar a) {
        if (a.target == null) {
            a.target = new TextureTarget(TEX_W, TEX_H, true, Minecraft.ON_OSX);
            a.target.setClearColor(0f, 0f, 0f, 1f);
            a.tex = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID,
                    "avatar/" + a.id.toString().toLowerCase(Locale.ROOT));
            mc.getTextureManager().register(a.tex, new TargetTexture(a.target));
        }
        if (a.dummy == null || a.level != mc.level) {
            a.dummy = new AvatarPlayer(mc.level, new GameProfile(a.id, a.name.isEmpty() ? "Player" : a.name));
            a.level = mc.level;
        }
        AvatarPlayer d = a.dummy;
        applyPose(d, a.pose);
        // weit weg von der Kamera, damit kein Namensschild gezeichnet wird
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        d.setPos(cam.x, cam.y + 5000, cam.z);

        a.target.clear(Minecraft.ON_OSX);
        a.target.bindWrite(true);

        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, TEX_W, TEX_H, 0, 1000, 21000),
                VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.translation(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();

        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        g.fillGradient(0, 0, TEX_W, TEX_H, 0xFF9CC3E6, 0xFF3D5A80);
        g.flush();

        float tilt = -8f * Mth.DEG_TO_RAD; // leicht von unten
        Quaternionf camera = new Quaternionf().rotateX(tilt);
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(new Quaternionf(camera));
        float feetY = HEAD_TOP_Y + 1.8f * SCALE;
        InventoryScreen.renderEntityInInventory(g, TEX_W / 2f, feetY, SCALE, new Vector3f(), pose, camera, d);

        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
        mc.getMainRenderTarget().bindWrite(true);
    }

    private static void applyPose(AvatarPlayer d, AvatarPose p) {
        float side = p.phoneInOffhand() ? -22f : 22f;
        float body = 180f + side;
        d.yBodyRot = body;
        d.yBodyRotO = body;
        d.setYRot(body);
        d.yRotO = body;
        float head = body + Mth.clamp(p.headYaw(), -75f, 75f);
        d.yHeadRot = head;
        d.yHeadRotO = head;
        d.setXRot(p.headPitch());
        d.xRotO = p.headPitch();
        float swing = Math.max(p.mainSwing(), p.offSwing());
        d.attackAnim = swing;
        d.oAttackAnim = swing;
        d.swingingArm = p.mainSwing() >= p.offSwing() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        d.swinging = swing > 0;
        d.setShiftKeyDown(p.crouching());
        d.setPose(p.crouching() ? Pose.CROUCHING : Pose.STANDING);
        d.tickCount++;
    }

    /** Spieler-Kopie nur fuers Kamerabild: alle Skin-Ebenen sichtbar. */
    static final class AvatarPlayer extends RemotePlayer {
        AvatarPlayer(ClientLevel level, GameProfile profile) {
            super(level, profile);
            getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7F);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isInvisible() {
            return false;
        }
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
