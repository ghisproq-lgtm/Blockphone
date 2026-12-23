package dev.blockphone.client.games;

import net.minecraft.client.Minecraft;

/** Spiele-App: beim Verlassen eines Servers alles vergessen; Testlauf antreiben. */
public final class GamesEvents {
    private GamesEvents() {}

    public static void onLogout() {
        GamesApp.resetAll();
    }

    public static void onClientTick() {
        // @dev
        if (dev.blockphone.client.DevHarness.AVAILABLE && GamesTest.ENABLED) GamesTest.tick(Minecraft.getInstance());
        // @end-dev
    }
}
