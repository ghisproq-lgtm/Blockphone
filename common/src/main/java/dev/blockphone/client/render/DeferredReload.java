package dev.blockphone.client.render;

/**
 * Ein "alles neu laden" der Welt, das waehrend des Handybilds ausgeloest wird (z. B. von Iris beim Anlegen der
 * Shader-Pipeline der Handy-Kamera), darf nicht im selben Bild laufen: Sodium loescht dabei Puffer, die die
 * Handy-Kamera gerade benutzt hat. Unter Vulkan stuerzt das Spiel dann ab. Deshalb merken und zu Beginn des
 * naechsten Bildes ausfuehren.
 */
public final class DeferredReload {
    private DeferredReload() {}

    private static boolean pending;

    /** Waehrend des Handybilds: true, wenn das Neuladen verschoben wurde. */
    public static boolean defer(boolean cameraPass) {
        if (!cameraPass) return false;
        pending = true;
        return true;
    }

    /** Zu Beginn eines Bildes, bevor irgendetwas gezeichnet wird. */
    public static void runPending(Runnable allChanged) {
        if (!pending) return;
        pending = false;
        allChanged.run();
    }
}
