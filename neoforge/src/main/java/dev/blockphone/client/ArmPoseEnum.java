package dev.blockphone.client;

import net.minecraft.client.model.HumanoidModel;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

/** Eigener ArmPose-Wert (META-INF/enumextensions.json): feste Selfie-Haltung, folgt nicht dem Kopf. */
public final class ArmPoseEnum {
    private ArmPoseEnum() {}

    public static final EnumProxy<HumanoidModel.ArmPose> SELFIE = new EnumProxy<>(
            HumanoidModel.ArmPose.class, false,
//? if >=26.4 {
/*            false, // Einhaendige Selfie-Pose: Armhaltung der Nebenhand nicht ueberschreiben.
            (IArmPoseTransformer) (model, state, arm) -> ArmPoses.applyFixed(model, state, arm, true));
*///?} else {
            (IArmPoseTransformer) (model, entity, arm) -> ArmPoses.applyFixed(model, entity, arm));
//?}
}
