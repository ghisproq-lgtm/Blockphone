package dev.blockphone.client.radar;

import net.minecraft.client.Minecraft;

/** Radar-App auf dem Client: Daten beim Wechsel des Servers leeren, Zwei-Fenster-Test. */
public final class RadarClientEvents {
    private RadarClientEvents() {}

    public static void onLogin() {
        SharedLocations.clear();
        LocatorBar.clear();
    }

    public static void onLogout() {
        SharedLocations.clear();
        LocatorBar.clear();
    }

    public static void onClientTick() {
        LocatorBar.tick(Minecraft.getInstance());
        // @dev
        if (dev.blockphone.client.DevHarness.AVAILABLE) {
            LocatorBarTest.tick(Minecraft.getInstance());
            RadarTest.tick(Minecraft.getInstance());
        }
        // @end-dev
    }
}
