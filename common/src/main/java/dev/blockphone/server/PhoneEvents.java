package dev.blockphone.server;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class PhoneEvents {
    public static void onLogin(ServerPlayer p) {
        dev.blockphone.net.PacketDistributor.sendToPlayer(p, new dev.blockphone.net.ServerFeatureFlags(
                dev.blockphone.PhoneTotem.enabled(), dev.blockphone.BlockphoneConfig.BLOCKFEED.get()));
        PrivacyManager.enterWorld(p.server);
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
        // @dev
        String matrixRole = System.getProperty("blockphone.matrix.role");
        if ("server".equals(matrixRole)
                || ("group_host".equals(matrixRole) && Boolean.getBoolean("blockphone.matrix.groupLan"))) MatrixHook.tick(server);
        // @end-dev
        PrivacyManager.onServerTick();
        dev.blockphone.server.call.CallManager.onServerTick(server);
        dev.blockphone.server.radar.LocatorBarManager.onServerTick(server);
        dev.blockphone.server.radar.RadarManager.onServerTick(server);
    }

    // @dev
    private static final class MatrixHook {
        private static final java.lang.reflect.Method TICK = load();

        private static java.lang.reflect.Method load() {
            try {
                return Class.forName("dev.blockphone.server.MatrixDedicatedServer")
                        .getMethod("tick", MinecraftServer.class);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Development matrix hook unavailable", e);
            }
        }

        private static void tick(MinecraftServer server) {
            try {
                TICK.invoke(null, server);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Development matrix hook failed", e);
            }
        }
    }
    // @end-dev

    public static void onServerStopped() {
        dev.blockphone.server.call.CallManager.onServerStopped();
        dev.blockphone.server.call.MissedCalls.onServerStopped();
        FeedManager.onServerStopped();
        GamesManager.onServerStopped();
        MessageManager.onServerStopped();
        PrivacyManager.onServerStopped();
        dev.blockphone.server.radar.RadarManager.onServerStopped();
        TotemManager.onServerStopped();
        WorldUpgrade.reset();
    }

}
