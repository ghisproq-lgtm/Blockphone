package dev.blockphone.client;

/** Die Testklassen stehen nur im Entwicklungs-Classpath zur Verfuegung. */
public final class DevHarness {
    public static final boolean AVAILABLE = available();

    private DevHarness() {}

    private static boolean available() {
        try {
            Class.forName("dev.blockphone.client.CallHudTest", false, DevHarness.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }
}
