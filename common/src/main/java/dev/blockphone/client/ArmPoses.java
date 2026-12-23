package dev.blockphone.client;

import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Armhaltung beim Videoanruf: der Arm mit dem Handy wird nach vorne ausgestreckt.
 * Dafuer nutzen wir die Vanilla-Haltung TOOT_HORN (Arm waagerecht nach vorne, 30 Grad
 * zur Mitte, folgt dem Kopf) - so braucht es keine Enum-Erweiterung oder Mixins.
 */
public final class ArmPoses {
    private ArmPoses() {}

    // Die Renderer teilen ihre Modelle. setupAnim ueberschreibt die Arme, bevor applyFixed an der Reihe ist.
    // Deshalb wird im Kamerabild schon VOR dem ersten setupAnim gemerkt und nach dem Bild genau so zurueckgelegt.
    // So bleibt, was Minecraft oder andere Mods (z. B. Punchy) gesetzt haben, unangetastet.
    private static final java.util.Map<ModelPart, PartState> CAMERA_SAVED = new java.util.IdentityHashMap<>();

    // Im normalen Bild gestellte Selfie-Arme (Schluessel: Arm), mit der Haltung ohne Filmen.
    private static final java.util.Map<ModelPart, FilmedArm> FILMED = new java.util.IdentityHashMap<>();

    /** sleeve nur auf 1.21.1 noetig: dort ist der Aermel kein Kind des Arms. */
    private record FilmedArm(ModelPart sleeve, PartState before) {}

    private record PartState(float x, float y, float z, float xRot, float yRot, float zRot,
                             float xScale, float yScale, float zScale, boolean visible) {
        static PartState of(ModelPart p) {
            return new PartState(p.x, p.y, p.z, p.xRot, p.yRot, p.zRot, p.xScale, p.yScale, p.zScale, p.visible);
        }

        void apply(ModelPart p) {
            p.x = x; p.y = y; p.z = z;
            p.xRot = xRot; p.yRot = yRot; p.zRot = zRot;
            p.xScale = xScale; p.yScale = yScale; p.zScale = zScale;
            p.visible = visible;
        }
    }

    private static boolean inCameraPass() {
        return SelfieCamera.isRendering() || CameraMode.isRendering();
    }

    /** Vor jedem setupAnim eines Spieler-Modells: im Kamerabild beide Arme samt Aermeln einmal merken. */
//? if >=26.4 {
/*    public static void rememberForCamera(net.minecraft.client.model.player.PlayerModel model) {
*///?} else {
    public static void rememberForCamera(net.minecraft.client.model.PlayerModel<?> model) {
//?}
        if (!inCameraPass()) return;
        clearFilmingPose(); // sonst wuerde ein noch gestellter Arm als Ausgangslage gemerkt
        CAMERA_SAVED.computeIfAbsent(model.rightArm, PartState::of);
        CAMERA_SAVED.computeIfAbsent(model.leftArm, PartState::of);
        CAMERA_SAVED.computeIfAbsent(model.rightSleeve, PartState::of);
        CAMERA_SAVED.computeIfAbsent(model.leftSleeve, PartState::of);
    }

    /** Nach dem Kamerabild: gemerkte Haltungen genau so zurueckstellen. */
    static void restoreCameraArms() {
        if (CAMERA_SAVED.isEmpty()) return;
        CAMERA_SAVED.forEach((part, state) -> state.apply(part));
        CAMERA_SAVED.clear();
    }

    /** Direkt bevor applyFixed den Arm umstellt. */
    private static void beforePose(HumanoidModel<?> model, boolean right) {
        ModelPart arm = right ? model.rightArm : model.leftArm;
        if (inCameraPass()) {
            // Modell ohne Haken vor setupAnim (Ruestung auf NeoForge 26.4): die Haltung davor ist schon
            // ueberschrieben, also nach dem Bild die Grundhaltung nehmen, mit der auch setupAnim beginnt.
            CAMERA_SAVED.computeIfAbsent(arm, ArmPoses::initialState);
            return;
        }
        if (arm.yScale == ARM_STRETCH) arm.yScale = 1f; // 1.21.1 setzt die Streckung nicht selbst zurueck
        ModelPart sleeve = null;
//? if <26.4 {
        if (model instanceof net.minecraft.client.model.PlayerModel<?> player) {
            sleeve = right ? player.rightSleeve : player.leftSleeve;
        }
//?}
        FILMED.put(arm, new FilmedArm(sleeve, PartState.of(arm)));
    }

    private static PartState initialState(ModelPart part) {
        PartState now = PartState.of(part);
        part.resetPose();
        PartState initial = PartState.of(part);
        now.apply(part);
        return initial;
    }

    /**
     * Nach den Spielern und vor der Hand in der Ich-Ansicht: im normalen Bild gestellte Selfie-Arme zuruecknehmen,
     * damit die Haltung eines filmenden Spielers nicht im geteilten Modell stehen bleibt.
     */
    public static void clearFilmingPose() {
        if (FILMED.isEmpty()) return;
        FILMED.forEach((arm, filmed) -> {
            if (arm.yScale != ARM_STRETCH) return; // inzwischen neu gestellt, nichts von uns uebrig
            boolean visible = arm.visible;
            filmed.before.apply(arm);
            arm.visible = visible;
//? if <26.4 {
            if (filmed.sleeve != null) filmed.sleeve.copyFrom(arm);
//?}
        });
        FILMED.clear();
    }

    /** Neutrale Selfie-Haltung: Arm nach vorne und leicht zur Brust gehoben. */
    public static final float ARM_RAISE = (float) Math.toRadians(95);
    public static final float ARM_INWARD = (float) Math.toRadians(4);
    /** Der Handy-Arm wird beim Filmen etwas gestreckt (laenger gezeichnet). */
    public static final float ARM_STRETCH = 1.3f;
    /** Schulter bis Hand-Ende: Minecraft-Arm (12 Pixel = 0.70 Bloecke) mal Streckung. */
    public static final double ARM_REACH = 0.70 * ARM_STRETCH;

//? if >=26.4 {
/*    public static void applyFixed(HumanoidModel<?> model,
                                  net.minecraft.client.renderer.entity.state.HumanoidRenderState state, HumanoidArm arm,
                                  boolean beforeVanillaTail) {
        var player = Minecraft.getInstance().player;
        boolean localAvatar = player != null && state instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState avatar
                && avatar.id == player.getId();
        boolean handheldFront = localAvatar && SelfieCamera.isLocalHandheldFront(player, arm);
        boolean right = arm == HumanoidArm.RIGHT;
        beforePose(model, right);
        ModelPart part = right ? model.rightArm : model.leftArm;
        part.xRot = -(ARM_RAISE + (handheldFront ? SelfieCamera.armPitchRadians() : 0f));
        part.yRot = (right ? -ARM_INWARD : ARM_INWARD) + (handheldFront ? SelfieCamera.armYawRadians() : 0f);
        part.zRot = 0f;
        part.yScale = ARM_STRETCH;
        if (beforeVanillaTail || !handheldFront) counterVanillaTail(part, right, state.ageInTicks, state.isCrouching);
    }
*///?} else {
    public static void applyFixed(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        boolean right = arm == HumanoidArm.RIGHT;
        beforePose(model, right);
        ModelPart part = right ? model.rightArm : model.leftArm;
        boolean handheldFront = SelfieCamera.isLocalHandheldFront(entity, arm);
        part.xRot = -(ARM_RAISE + (handheldFront ? SelfieCamera.armPitchRadians() : 0f));
        part.yRot = (right ? -ARM_INWARD : ARM_INWARD) + (handheldFront ? SelfieCamera.armYawRadians() : 0f);
        part.zRot = 0f;
        part.yScale = ARM_STRETCH;
        if (model instanceof net.minecraft.client.model.PlayerModel<?> pm) {
            (right ? pm.rightSleeve : pm.leftSleeve).yScale = ARM_STRETCH;
        }
        float age = entity.tickCount + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        counterVanillaTail(part, right, age, entity.isCrouching());
    }
//?}

    /** NeoForge applies its pose before these vanilla adjustments; Fabric overrides the finished pose. */
    private static void counterVanillaTail(ModelPart part, boolean right, float age, boolean crouching) {
        float sign = right ? 1f : -1f;
        part.zRot -= sign * (net.minecraft.util.Mth.cos(age * 0.09F) * 0.05F + 0.05F);
        part.xRot -= sign * net.minecraft.util.Mth.sin(age * 0.067F) * 0.05F;
        if (crouching) part.xRot -= 0.4F;
    }

    private static final double SHOULDER_SIDE = 0.29;
    private static final double SHOULDER_HEIGHT = 1.29;

    /** Hand-Ende relativ zum Koerper: {nach vorne, zur Handy-Seite, ueber den Fuessen}. */
    public static double[] handOffset() {
        double fwd = ARM_REACH * Math.sin(ARM_RAISE) * Math.cos(ARM_INWARD);
        double inward = ARM_REACH * Math.sin(ARM_RAISE) * Math.sin(ARM_INWARD);
        double up = SHOULDER_HEIGHT - ARM_REACH * Math.cos(ARM_RAISE);
        return new double[] {fwd, SHOULDER_SIDE - inward, up};
    }

    /** Kamera = oberes Ende des Handys, das aufrecht in der Hand steht. */
    public static double[] phoneOffset() {
        double[] h = handOffset();
        return new double[] {h[0] + 0.02, h[1], h[2] + PHONE_UP};
    }

    /** Foto-Linse um dieselbe Schulterachse drehen wie den Arm (Winkel in Radiant). */
    static double[] phoneOffset(float aim) {
        double[] neutral = phoneOffset();
        if (aim == 0f) return neutral; // bisherige Position bei neutralem Arm exakt beibehalten
        double c = Math.cos(ARM_INWARD), s = Math.sin(ARM_INWARD);
        double forward = neutral[0] * c - (neutral[1] - SHOULDER_SIDE) * s;
        double lateral = neutral[0] * s + (neutral[1] - SHOULDER_SIDE) * c;
        double up = neutral[2] - SHOULDER_HEIGHT;
        double cos = Math.cos(aim), sin = Math.sin(aim);
        double rotatedForward = forward * cos - up * sin;
        double rotatedUp = forward * sin + up * cos;
        return new double[] {rotatedForward * c + lateral * s,
                SHOULDER_SIDE - rotatedForward * s + lateral * c, SHOULDER_HEIGHT + rotatedUp};
    }

    /** Seitlich um die Schulter schwenken, nicht um die Koerpermitte. */
    static double[] phoneOffset(float pitch, double outwardYaw) {
        return SelfieArmAim.swingLens(phoneOffset(pitch), SHOULDER_SIDE, outwardYaw);
    }

    /** Vom Handgelenk bis zur Kamera oben am Handy. */
    public static final double PHONE_UP = 0.28;

    /** Vor jedem Spieler-Modell: Streckung zuruecksetzen (das Modell wird fuer alle Spieler geteilt). */
//? if >=26.4 {
/*    public static void resetStretch(net.minecraft.client.model.player.PlayerModel pm) {
        pm.rightArm.yScale = pm.leftArm.yScale = 1f;
    }
*///?} else {
    public static void resetStretch(net.minecraft.client.model.PlayerModel<?> pm) {
        pm.rightArm.yScale = pm.leftArm.yScale = 1f;
        pm.rightSleeve.yScale = pm.leftSleeve.yScale = 1f;
    }
//?}

    // @dev
    /** Testmodus (/handyshot): eigener Spieler filmt bis zu diesem Zeitpunkt. */
    public static long debugUntil;

    public static boolean debugActive() {
        return System.currentTimeMillis() < debugUntil;
    }
    // @end-dev

    /** true, wenn der Spieler gerade filmt (Anruf aktiv, klingelt bei ihm raus oder Foto-Modus). */
    public static boolean isFilming(LivingEntity entity) {
        if (!(entity instanceof Player p)) return false;
        Minecraft mc = Minecraft.getInstance();
        // @dev
        if (p == mc.player && (debugActive() || CameraMode.isActive())) return true;
        // @end-dev
        // @release if (p == mc.player && CameraMode.isActive()) return true;
        CallState s;
        if (p == mc.player) {
            s = ClientCall.state();
        } else {
            ClientCall.Display d = ClientCall.display(p.getUUID());
            if (d != null && d.msg().camera()) return true;
            s = d == null ? CallState.NONE : d.msg().state();
        }
        return s == CallState.ACTIVE || s == CallState.RINGING_OUT;
    }
}
