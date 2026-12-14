package dev.mchandy.client;

import dev.mchandy.net.Payloads.CallState;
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

    /** Feste Selfie-Haltung: Arm 80 Grad aus der haengenden Lage nach vorne gehoben, 20 Grad zur Brust. */
    public static final float ARM_RAISE = (float) Math.toRadians(95);
    public static final float ARM_INWARD = (float) Math.toRadians(4);
    /** Der Handy-Arm wird beim Filmen etwas gestreckt (laenger gezeichnet). */
    public static final float ARM_STRETCH = 1.3f;
    /** Schulter bis Hand-Ende: Minecraft-Arm (12 Pixel = 0.70 Bloecke) mal Streckung. */
    public static final double ARM_REACH = 0.70 * ARM_STRETCH;

    static void applyFixed(HumanoidModel<?> model, net.minecraft.world.entity.LivingEntity entity, HumanoidArm arm) {
        boolean right = arm == HumanoidArm.RIGHT;
        ModelPart part = right ? model.rightArm : model.leftArm;
        part.xRot = -ARM_RAISE;
        part.yRot = right ? -ARM_INWARD : ARM_INWARD;
        part.zRot = 0f;
        part.yScale = ARM_STRETCH;
        if (model instanceof net.minecraft.client.model.PlayerModel<?> pm) {
            (right ? pm.rightSleeve : pm.leftSleeve).yScale = ARM_STRETCH;
        }
        // Vanilla legt danach noch Atem-Wackeln (bobModelPart) und Schleichen obendrauf:
        // hier schon abziehen, damit der Handy-Arm ganz ruhig bleibt.
        float age = entity.tickCount + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float sign = right ? 1f : -1f;
        part.zRot -= sign * (net.minecraft.util.Mth.cos(age * 0.09F) * 0.05F + 0.05F);
        part.xRot -= sign * net.minecraft.util.Mth.sin(age * 0.067F) * 0.05F;
        if (entity.isCrouching()) part.xRot -= 0.4F;
    }

    /** Hand-Ende relativ zum Koerper: {nach vorne, zur Handy-Seite, ueber den Fuessen}. */
    public static double[] handOffset() {
        double fwd = ARM_REACH * Math.sin(ARM_RAISE) * Math.cos(ARM_INWARD);
        double inward = ARM_REACH * Math.sin(ARM_RAISE) * Math.sin(ARM_INWARD);
        double up = 1.29 - ARM_REACH * Math.cos(ARM_RAISE);
        return new double[] {fwd, 0.29 - inward, up};
    }

    /** Kamera = oberes Ende des Handys, das aufrecht in der Hand steht. */
    public static double[] phoneOffset() {
        double[] h = handOffset();
        return new double[] {h[0] + 0.02, h[1], h[2] + PHONE_UP};
    }

    /** Vom Handgelenk bis zur Kamera oben am Handy. */
    public static final double PHONE_UP = 0.28;

    /** Vor jedem Spieler-Modell: Streckung zuruecksetzen (das Modell wird fuer alle Spieler geteilt). */
    public static void resetStretch(net.minecraft.client.model.PlayerModel<?> pm) {
        pm.rightArm.yScale = pm.leftArm.yScale = 1f;
        pm.rightSleeve.yScale = pm.leftSleeve.yScale = 1f;
    }

    /** Testmodus (/handyshot): eigener Spieler filmt bis zu diesem Zeitpunkt. */
    public static long debugUntil;

    public static boolean debugActive() {
        return System.currentTimeMillis() < debugUntil;
    }

    /** true, wenn der Spieler gerade filmt (Anruf aktiv, klingelt bei ihm raus oder Foto-Modus). */
    public static boolean isFilming(LivingEntity entity) {
        if (!(entity instanceof Player p)) return false;
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player && (debugActive() || CameraMode.isActive())) return true;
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
