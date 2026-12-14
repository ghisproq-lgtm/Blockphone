package dev.mchandy.client.maps;

import dev.mchandy.MCHandy;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Maps-App: Markierungen laden/speichern, Karten-Kacheln beim Verlassen freigeben. */
@EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
public final class MapsEvents {
    private MapsEvents() {}

    /** Schalter "Mit Xaero abgleichen" in der Einstellungen-App, nur wenn Xaero's Minimap da ist. */
    @SubscribeEvent
    public static void registerSettings(dev.mchandy.api.client.RegisterPhoneAppsEvent event) {
        if (!XaeroSync.MINIMAP) return;
        dev.mchandy.client.PhoneSettings.addToggle(XaeroSync.SETTING, 30,
                () -> net.minecraft.network.chat.Component.translatable("settings.mchandy.xaero_sync"),
                () -> net.minecraft.network.chat.Component.translatable("settings.mchandy.xaero_sync_hint"),
                XaeroSync::enabled, XaeroSync::setEnabled);
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        Waypoints.load();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        Waypoints.unload();
        MapTiles.clear();
        XaeroSync.reset();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        XaeroSync.tick(mc);
        if (MapsTest.ENABLED) MapsTest.tick(mc);
    }
}
