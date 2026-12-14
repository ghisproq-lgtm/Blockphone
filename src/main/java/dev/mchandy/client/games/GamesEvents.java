package dev.mchandy.client.games;

import dev.mchandy.MCHandy;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Spiele-App: beim Verlassen eines Servers alles vergessen; Testlauf antreiben. */
@EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
public final class GamesEvents {
    private GamesEvents() {}

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        GamesApp.resetAll();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (GamesTest.ENABLED) GamesTest.tick(Minecraft.getInstance());
    }
}
