package dev.blockphone;

import net.minecraft.world.entity.player.Player;

/** Gemeinsame Regel fuer geteilte Orte, nahe Spieler auf der Karte und die Locator Bar. */
public final class LocationVisibility {
    private LocationVisibility() {}

    public static boolean sneaking(Player player) {
        return player.isShiftKeyDown() || player.isCrouching();
    }
}
