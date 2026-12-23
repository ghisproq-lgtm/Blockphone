package dev.blockphone.client;

/** Ausrichtung des ausgestreckten Selfie-Arms; Winkel gelten relativ zum Spieler. */
final class SelfieArmAim {
    private static final float DEGREES_PER_DELTA = 0.15f;
    private static final float LIMIT = 45f;
    private float pitch, yaw;

    void move(double dx, double dy) {
        yaw = clamp(yaw + (float) dx * DEGREES_PER_DELTA);
        pitch = clamp(pitch - (float) dy * DEGREES_PER_DELTA);
    }

    private static float clamp(float degrees) {
        return Math.max(-LIMIT, Math.min(LIMIT, degrees));
    }

    void reset() { pitch = yaw = 0f; }
    float pitchRadians() { return (float) Math.toRadians(pitch); }
    float yawRadians() { return (float) Math.toRadians(yaw); }

    /** Position in der Ebene des Spielers: positiv seitlich zeigt zur Handy-Hand. */
    static double[] swingLens(double[] pitched, double shoulderSide, double outwardYaw) {
        if (outwardYaw == 0.0) return pitched;
        double f = pitched[0], side = pitched[1] - shoulderSide;
        double c = Math.cos(outwardYaw), s = Math.sin(outwardYaw);
        return new double[] {f * c - side * s, shoulderSide + f * s + side * c, pitched[2]};
    }
}
