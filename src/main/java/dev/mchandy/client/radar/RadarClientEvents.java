package dev.mchandy.client.radar;

import dev.mchandy.MCHandy;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Radar-App auf dem Client: Daten beim Wechsel des Servers leeren, Zwei-Fenster-Test. */
@EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
public final class RadarClientEvents {
    private RadarClientEvents() {}

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        SharedLocations.clear();
        LocatorBar.clear();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SharedLocations.clear();
        LocatorBar.clear();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        LocatorBar.tick(Minecraft.getInstance());
        LocatorBarTest.tick(Minecraft.getInstance());
        RadarTest.tick(Minecraft.getInstance());
    }
}
