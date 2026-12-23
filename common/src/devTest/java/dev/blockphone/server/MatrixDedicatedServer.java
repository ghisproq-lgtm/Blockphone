package dev.blockphone.server;

import dev.blockphone.Blockphone;
import dev.blockphone.server.call.CallManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/** Ausschliesslich fuer die isolierte, dedizierte Testmatrix. */
public final class MatrixDedicatedServer {
    private static final boolean GROUP_LAN = Boolean.getBoolean("blockphone.matrix.groupLan")
            && "group_host".equals(System.getProperty("blockphone.matrix.role"));
    private static final boolean GROUP = GROUP_LAN || Boolean.getBoolean("blockphone.matrix.group");
    private static final String THIRD = "BlockphoneThird";
    private static ServerPlayer killed;
    private static final Set<String> PLAYERS = GROUP ? Set.of("BlockphoneHost", "BlockphoneGuest", THIRD) : Set.of("BlockphoneHost", "BlockphoneGuest");
    private static final Set<String> provisioned = new HashSet<>();
    private static Path game;
    private static boolean stopping;

    private MatrixDedicatedServer() {}

    public static void tick(MinecraftServer server) {
        if (stopping) return;
        boolean dedicated = "server".equals(System.getProperty("blockphone.matrix.role")) && server.isDedicatedServer();
        if (!dedicated && !(GROUP_LAN && !server.isDedicatedServer())) return;
        if (game == null) game = dedicated ? verifyFixture(server) : verifyLanFixture(server);
        if (dedicated && Files.isRegularFile(game.resolve("matrix.stop"))) {
            stopping = true;
            server.halt(false);
            return;
        }
        for (var player : server.getPlayerList().getPlayers()) {
            var name = player.getGameProfile().getName();
            if (!PLAYERS.contains(name) || provisioned.contains(name) || !player.isAlive() || player == killed) continue;
            if (killed != null && THIRD.equals(name) && !CallManager.activePeers(player.getUUID()).isEmpty()) continue;
            if (player.getInventory().hasAnyMatching(stack -> stack.is(Blockphone.PHONE.get()))
                    || player.getInventory().add(new ItemStack(Blockphone.PHONE.get()))) {
                provisioned.add(name);
            }
        }
        if (GROUP && killed == null) killThirdInActiveGroup(server);
    }

    private static void killThirdInActiveGroup(MinecraftServer server) {
        Path trigger = (GROUP_LAN ? game.getParent().getParent().resolve("group_third/game") : game)
                .resolve("matrix.group-death");
        if (!Files.isRegularFile(trigger, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
        try {
            if (!Files.readString(trigger, java.nio.charset.StandardCharsets.US_ASCII).equals(THIRD + "\n"))
                throw new IllegalStateException("Invalid group death fixture marker");
            var players = server.getPlayerList().getPlayers();
            if (players.size() != 3) return;
            var byName = new java.util.HashMap<String, ServerPlayer>();
            for (var player : players) {
                if (!player.isAlive() || !PLAYERS.contains(player.getGameProfile().getName())) return;
                byName.put(player.getGameProfile().getName(), player);
            }
            if (!byName.keySet().equals(PLAYERS)) return;
            for (var player : players) {
                var expected = new java.util.HashSet<java.util.UUID>();
                for (var other : players) if (other != player) expected.add(other.getUUID());
                if (!CallManager.activePeers(player.getUUID()).equals(expected)) return;
            }
            var target = byName.get(THIRD);
            // Nur das bereits gepruefte Testprofil treffen.
            //? if >=26.4 {
            /*target.kill(target.level());
            *///?} else {
            target.kill();
            //?}
            if (target.isAlive()) throw new IllegalStateException("Matrix death did not affect the third profile");
            killed = target;
            provisioned.remove(THIRD);
        } catch (IOException e) {
            throw new IllegalStateException("Group death fixture failed", e);
        }
    }

    private static Path verifyLanFixture(MinecraftServer server) {
        try {
            Path cwd = Path.of(".").toRealPath();
            Path root = Path.of(System.getProperty("blockphone.matrix.groupDir", "")).toRealPath();
            Path third = root.resolve("group_third/game");
            Path expected = cwd.resolve("saves/blockphone-matrix-group-lan");
            if (!cwd.equals(root.resolve("group_host/game"))
                    || !third.equals(third.toRealPath())
                    || !Files.isRegularFile(third.resolve(".blockphone-matrix-run"), java.nio.file.LinkOption.NOFOLLOW_LINKS)
                    || !Files.isRegularFile(cwd.resolve(".blockphone-matrix-run"), java.nio.file.LinkOption.NOFOLLOW_LINKS)
                    || !expected.equals(server.getWorldPath(LevelResource.ROOT).toRealPath())) {
                throw new IllegalStateException("Unexpected matrix LAN fixture layout");
            }
            return cwd;
        } catch (IOException e) {
            throw new IllegalStateException("Matrix LAN fixture not available", e);
        }
    }

    private static Path verifyFixture(MinecraftServer server) {
        try {
            Path cwd = Path.of(".").toRealPath();
            Path level = server.getWorldPath(LevelResource.ROOT).toRealPath();
            if (!level.equals(cwd.resolve("blockphone-matrix-world"))) {
                throw new IllegalStateException("Unexpected matrix world path");
            }
            int port = Integer.parseInt(System.getProperty("blockphone.matrix.port", ""));
            var marker = cwd.resolve("matrix-server.fixture");
            var props = new Properties();
            try (var input = Files.newInputStream(cwd.resolve("server.properties"))) {
                props.load(input);
            }
            if (port < 1024 || port > 65535 || !Integer.toString(port).equals(Files.readString(marker).strip())
                    || !"127.0.0.1".equals(props.getProperty("server-ip"))
                    || !Integer.toString(port).equals(props.getProperty("server-port"))
                    || !(GROUP ? "3" : "2").equals(props.getProperty("max-players"))
                    || server.getPort() != port || !"false".equals(props.getProperty("enable-rcon"))) {
                throw new IllegalStateException("Unexpected matrix loopback configuration");
            }
            return cwd;
        } catch (IOException e) {
            throw new IllegalStateException("Matrix fixture not available", e);
        }
    }
}
