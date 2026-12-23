package dev.blockphone.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
//? if <26.4 {
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
//?}
import dev.blockphone.Blockphone;
import dev.blockphone.net.AvatarPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
//? if <26.4 {
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
//?}
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
//? if <26.4 {
import net.minecraft.client.renderer.texture.AbstractTexture;
//?}
import net.minecraft.resources.ResourceLocation;
//? if <26.4 {
import net.minecraft.server.packs.resources.ResourceManager;
//?}
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
//? if <26.4 {
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
//?}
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
//? if <26.4 {
                    mc.getMainRenderTarget().bindWrite(true);
//?}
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
            a.target = PhoneRenderTargets.create("Blockphone avatar", TEX_W, TEX_H, true);
//? if <26.4 {
            a.target.setClearColor(0f, 0f, 0f, 1f);
//?}
            a.tex = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID,
                    "avatar/" + a.id.toString().toLowerCase(Locale.ROOT));
//? if >=26.4 {
/*            PhoneRenderTargets.register(a.tex, a.target);
*///?} else {
            mc.getTextureManager().register(a.tex, new TargetTexture(a.target));
//?}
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

//? if >=26.4 {
/*        var er = mc.getEntityRenderDispatcher().getRenderer(d).createRenderState(d, 1f);
        er.shadowPieces.clear();
        er.outlineColor = 0;
        if (er instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState ar) {
            float swing = Math.max(a.pose.mainSwing(), a.pose.offSwing());
            ar.swingAnimation = swing;
            if (swing > 0f) {
                ar.currentSwing = new net.minecraft.world.entity.LivingEntity.SwingDescription(
                        a.pose.mainSwing() >= a.pose.offSwing() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
                        net.minecraft.world.item.component.SwingAnimation.DEFAULT, 6);
            } else {
                ar.currentSwing = null;
            }
        }
        float tilt = -8f * Mth.DEG_TO_RAD;
        Quaternionf camera = new Quaternionf().rotateX(tilt);
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(new Quaternionf(camera));
        float feetY = HEAD_TOP_Y + 1.8f * SCALE;
        Vector3f trans = new Vector3f(0f, (feetY - TEX_H / 2f) / SCALE, 0f);
        PhoneRenderTargets.renderGui(mc, a.target, 1, 0xFF000000, state -> {
            GuiGraphics g = new GuiGraphics(mc, state, 0, 0);
            g.fillGradient(0, 0, TEX_W, TEX_H, 0xFF9CC3E6, 0xFF3D5A80);
            g.nextStratum();
            g.entity(er, SCALE, trans, pose, camera, 0, 0, TEX_W, TEX_H);
        });
*///?} else {
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        try {
            a.target.clear(Minecraft.ON_OSX);
            a.target.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, TEX_W, TEX_H, 0, 1000, 21000),
                    VertexSorting.ORTHOGRAPHIC_Z);
            modelView.pushMatrix();
            try {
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
            } finally {
                modelView.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        } finally {
            try {
                RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            } finally {
                mc.getMainRenderTarget().bindWrite(true);
            }
        }
//?}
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
//? if <26.4 {
        float swing = Math.max(p.mainSwing(), p.offSwing());
        d.attackAnim = swing;
        d.oAttackAnim = swing;
        d.swingingArm = p.mainSwing() >= p.offSwing() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        d.swinging = swing > 0;
//?}
        d.setShiftKeyDown(p.crouching());
        d.setPose(p.crouching() ? Pose.CROUCHING : Pose.STANDING);
        d.tickCount++;
    }

    /** Spieler-Kopie nur fuers Kamerabild: alle Skin-Ebenen sichtbar. */
    static final class AvatarPlayer extends RemotePlayer {
        //? if >=26.4 {
        /*private static int nextPreviewId = -2;
        *///?}

        AvatarPlayer(ClientLevel level, GameProfile profile) {
            super(level, profile);
            //? if >=26.4 {
            /*// Die Vorschau wird nicht zur Welt hinzugefuegt und bekommt daher eine eigene lokale ID.
            setId(nextPreviewId--);
            *///?}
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
