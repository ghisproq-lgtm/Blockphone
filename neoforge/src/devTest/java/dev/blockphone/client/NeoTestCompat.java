package dev.blockphone.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.GameType;

/** Hält die Spielversions-API aus den bestehenden Laufzeittests heraus. */
public final class NeoTestCompat {
    private NeoTestCompat() {}

    static void resize(Minecraft mc, int width, int height) {
//? if >=26.4 {
/*        mc.getWindow().setWindowed(width, height);
*///?} else {
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), width, height);
//?}
    }

    static void selectSlot(Inventory inventory, int slot) {
//? if >=26.4 {
/*        inventory.setSelectedSlot(slot);
*///?} else {
        inventory.selected = slot;
//?}
    }

    static void hideHud(Minecraft mc, boolean hidden) {
//? if >=26.4 {
/*        if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle();
*///?} else {
        mc.options.hideGui = hidden;
//?}
    }

    public static void openLan(IntegratedServer server, boolean commands, int port) {
        if (Boolean.getBoolean("blockphone.test.loopback")) {
            openLoopback(server, commands, port);
            return;
        }
//? if >=26.4 {
/*        server.setDefaultGameType(GameType.CREATIVE);
        server.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, commands, port);
*///?} else {
        server.publishServer(GameType.CREATIVE, commands, port);
//?}
    }


    // Nur fuer lokale Offline-Testclients: nicht im LAN ankuendigen und nicht auf allen Adressen lauschen.
    private static void openLoopback(IntegratedServer server, boolean commands, int port) {
        server.execute(() -> {
            try {
                var publishedPort = IntegratedServer.class.getDeclaredField("publishedPort");
                publishedPort.setAccessible(true);
                var localhost = java.net.InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
                server.setUsesAuthentication(false);
                server.setDefaultGameType(GameType.CREATIVE);
//? if >=26.4 {
/*                server.setGuestCommandAccess(commands);
*///?} else {
                server.getPlayerList().setAllowCommandsForAllPlayers(commands);
//?}
                server.getConnection().startTcpServerListener(localhost, port);
                publishedPort.setInt(server, port);
                for (var player : server.getPlayerList().getPlayers()) {
                    server.getCommands().sendCommands(player);
                }
                com.mojang.logging.LogUtils.getLogger().info("BLOCKPHONE_TEST_LOOPBACK listening at {}:{}", localhost.getHostAddress(), port);
            } catch (ReflectiveOperationException | java.io.IOException e) {
                throw new IllegalStateException("Blockphone-Loopback-Testserver konnte nicht starten", e);
            }
        });
    }

    public static void type(Screen screen, char c) {
//? if >=26.4 {
/*        screen.charTyped(new net.minecraft.client.input.CharacterEvent(c));
*///?} else {
        screen.charTyped(c, 0);
//?}
    }

    public static void key(Screen screen, int key) {
//? if >=26.4 {
/*        screen.keyPressed(new net.minecraft.client.input.KeyEvent(key, 0, 0, false));
*///?} else {
        screen.keyPressed(key, 0, 0);
//?}
    }

    static void click(Screen screen, double x, double y) {
//? if >=26.4 {
/*        screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
*///?} else {
        screen.mouseClicked(x, y, 0);
//?}
    }
}
