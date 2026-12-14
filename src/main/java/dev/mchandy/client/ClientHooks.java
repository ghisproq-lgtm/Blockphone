package dev.mchandy.client;

import net.minecraft.client.Minecraft;

/** Nur auf dem Client geladen. */
public final class ClientHooks {
    private ClientHooks() {}

    /** Handy oeffnen: dort weiter, wo es weggelegt wurde, sonst mit dem Sperrbildschirm. */
    public static void openPhone() {
        PhoneScreen parked = PhoneScreen.parked();
        Minecraft.getInstance().setScreen(parked != null ? parked : new PhoneScreen());
    }

    /** Zurueck aus der Kamera: das Handy ist schon entsperrt. */
    static void openUnlocked() {
        Minecraft.getInstance().setScreen(PhoneScreen.unlocked());
    }
}
