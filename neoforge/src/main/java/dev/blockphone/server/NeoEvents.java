package dev.blockphone.server;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "blockphone")
public final class NeoEvents {
    @SubscribeEvent
    public static void join(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) PhoneEvents.onLogin(p);
    }

    @SubscribeEvent
    public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) PhoneEvents.onLogout(p);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) { PhoneEvents.onServerTick(e.getServer()); }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent e) { PhoneEvents.onServerStopped(); }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void death(LivingDeathEvent e) {
        if (!e.isCanceled() && e.getEntity() instanceof ServerPlayer p && TotemManager.savePlayer(p, e.getSource()))
            e.setCanceled(true);
    }
}
