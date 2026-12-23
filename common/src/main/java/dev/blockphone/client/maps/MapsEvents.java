package dev.blockphone.client.maps;

import net.minecraft.client.Minecraft;

/** Maps-App: Markierungen laden/speichern, Karten-Kacheln beim Verlassen freigeben. */
public final class MapsEvents {
    private MapsEvents() {}

    /** Schalter "Mit Xaero abgleichen" in der Einstellungen-App, nur wenn Xaero's Minimap da ist. */
    public static void registerSettings(dev.blockphone.api.client.RegisterPhoneAppsEvent event) {
        if (!XaeroSync.MINIMAP) return;
        dev.blockphone.client.PhoneSettings.addToggle(XaeroSync.SETTING, 30,
                () -> net.minecraft.network.chat.Component.translatable("settings.blockphone.xaero_sync"),
                () -> net.minecraft.network.chat.Component.translatable("settings.blockphone.xaero_sync_hint"),
                XaeroSync::enabled, XaeroSync::setEnabled);
    }

    public static void onLogin() {
        Waypoints.load();
    }

    public static void onLogout() {
        MapsApp.resetSession();
        Waypoints.unload();
        MapTiles.clear();
        XaeroSync.reset();
    }

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        XaeroSync.tick(mc);
        // @dev
        if (dev.blockphone.client.DevHarness.AVAILABLE && MapsTest.ENABLED) MapsTest.tick(mc);
        // @end-dev
    }
}
