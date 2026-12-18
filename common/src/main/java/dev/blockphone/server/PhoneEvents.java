package dev.blockphone.server;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class PhoneEvents {
    public static void onLogin(ServerPlayer p) {
        dev.blockphone.server.call.MissedCalls.onLogin(p);
        GamesManager.onLogin(p);
        MessageManager.onLogin(p);
        PrivacyManager.onLogin(p);
        dev.blockphone.server.radar.RadarManager.onLogin(p);
    }

    public static void onLogout(ServerPlayer p) {
        dev.blockphone.server.call.CallManager.onLogout(p);
        FeedManager.onLogout(p);
        GamesManager.onLogout(p);
        MessageManager.onLogout(p);
        PrivacyManager.onLogout(p);
        dev.blockphone.server.radar.RadarManager.onLogout(p);
        TotemManager.onLogout(p);
    }

    public static void onServerTick(MinecraftServer server) {
        dev.blockphone.server.call.CallManager.onServerTick(server);
        dev.blockphone.server.radar.LocatorBarManager.onServerTick(server);
        dev.blockphone.server.radar.RadarManager.onServerTick(server);
    }

    public static void onServerStopped() {
        dev.blockphone.server.call.CallManager.onServerStopped();
        dev.blockphone.server.call.MissedCalls.onServerStopped();
        FeedManager.onServerStopped();
        GamesManager.onServerStopped();
        MessageManager.onServerStopped();
        PrivacyManager.onServerStopped();
        dev.blockphone.server.radar.RadarManager.onServerStopped();
        TotemManager.onServerStopped();
    }

}
