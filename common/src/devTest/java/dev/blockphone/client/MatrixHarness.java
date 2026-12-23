package dev.blockphone.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class MatrixHarness {
    private static final long TIMEOUT = java.util.concurrent.TimeUnit.MINUTES.toNanos(4);
    private static final long STARTED = System.nanoTime();
    private static boolean opening, done;
    private static Path results;
    private static CompletableFuture<Checks> serverRun;
    private static Checks clientChecks;
    private static boolean lanPublished;
    private static CompletableFuture<Void> loopbackReady;
    private static final String GROUP_LAN_WORLD = "blockphone-matrix-group-lan";
    private static String lastPhase;
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    private MatrixHarness() {}

    public static final class Checks {
        private final Map<String, String> lines = new LinkedHashMap<>();
        private boolean failed;

        public void run(String id, Runnable assertion) {
            try {
                if (lines.containsKey(id)) throw new IllegalArgumentException("Duplicate test: " + id);
                assertion.run();
                lines.put(id, "PASS\t");
            } catch (AssertionError | Exception | LinkageError failure) {
                failed = true;
                lines.put(id, "FAIL\t" + sanitize(failure.toString()));
            }
        }

        public void skip(String id, String detail) {
            lines.put(id, "SKIP\t" + sanitize(detail));
        }

        private static String sanitize(String detail) {
            return detail.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
        }
    }

    public static void tick(Minecraft mc) {
        if (done) return;
        try {
            if (results == null) {
                Path game = mc.gameDirectory.toPath().toRealPath();
                if (!Files.isRegularFile(game.resolve(".blockphone-matrix-run"), java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                    done = true;
                    LOG.error("Blockphone matrix disabled: missing disposable game directory marker");
                    return;
                }
                String configured = System.getProperty("blockphone.matrix.results");
                if (configured == null) throw new IllegalStateException("Missing matrix report path");
                Path report = Path.of(configured).toAbsolutePath().normalize();
                if (!report.getParent().toRealPath().equals(game) || Files.exists(report))
                    throw new IllegalStateException("Matrix needs a new report inside its disposable game directory");
                Files.createFile(report);
                results = report;
                mc.options.pauseOnLostFocus = false;
                LOG.info("Blockphone matrix first client tick (isolated fixture)");
            }
            String role = System.getProperty("blockphone.matrix.role");
            String screen = mc.screen == null ? "<in-game>" : mc.screen.getClass().getName();
            String phase = role != null ? "peer " + role : !opening ? "waiting for title"
                    : serverRun == null ? "opening new integrated world"
                    : !serverRun.isDone() ? "server cases" : "client cases";
            String currentPhase = phase + "; screen=" + screen;
            if (!currentPhase.equals(lastPhase)) {
                lastPhase = currentPhase;
                LOG.info("Blockphone matrix: {}", currentPhase);
            }
            if (System.nanoTime() - STARTED > TIMEOUT)
                throw new IllegalStateException("Matrix timed out after 4 minutes: " + currentPhase);
            if (mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen onboarding) {
                LOG.info("Blockphone matrix: completing vanilla accessibility setup in disposable game directory");
                onboarding.onClose();
                return;
            }
            if (role != null && role.startsWith("group_")) {
                if (Boolean.getBoolean("blockphone.matrix.groupLan") && role.equals("group_host")
                        && !prepareGroupLan(mc)) return;
                if (clientChecks == null) clientChecks = new Checks();
                if (MatrixGroupCases.tick(mc, role, clientChecks)) {
                    write(clientChecks);
                    finish(mc, !clientChecks.failed);
                }
                return;
            }
            if ("host".equals(role) || "guest".equals(role)) {
                if (clientChecks == null) clientChecks = new Checks();
                if (MatrixPeerCases.tick(mc, role, clientChecks)) {
                    write(clientChecks);
                    finish(mc, !clientChecks.failed);
                }
                return;
            }
            if (!opening) {
                if (!(mc.screen instanceof TitleScreen)) return;
                opening = true;
                String world = "blockphone-matrix-" + UUID.randomUUID();
                openWorld(mc, world);
                return;
            }

            var server = mc.getSingleplayerServer();
            if (server == null || mc.level == null || mc.player == null) return;
            if (serverRun == null) {
                serverRun = new CompletableFuture<>();
                server.execute(() -> {
                    Checks checks = new Checks();
                    try {
                        MatrixServerCases.run(mc, checks);
                        serverRun.complete(checks);
                    } catch (AssertionError | Exception | LinkageError failure) {
                        serverRun.completeExceptionally(failure);
                    }
                });
                return;
            }
            if (!serverRun.isDone()) return;
            Checks serverChecks = serverRun.join();
            if (clientChecks == null) {
                write(serverChecks);
                clientChecks = new Checks();
                try {
                    MatrixUiCases.run(mc, clientChecks);
                } catch (AssertionError | Exception | LinkageError failure) {
                    clientChecks.run("client_suite", () -> { throw new IllegalStateException(failure); });
                }
            }
            if (!MatrixUiLiveCases.tick(mc, clientChecks)) return;
            clientChecks.skip("live.calls", "requires the two-client stage");
            clientChecks.skip("live.group_video_calls", "requires a multi-peer call and active video fixture");
            clientChecks.skip("live.offline_delivery", "requires a real player reconnect fixture");
            clientChecks.skip("live.chat_photo", "requires a second client to verify delivery and photo rendering");
            clientChecks.skip("live.simple_voice_chat", "requires the optional voice mod and a multiplayer audio fixture");
            write(clientChecks);
            finish(mc, !(serverChecks.failed || clientChecks.failed));
        } catch (AssertionError | Exception | LinkageError failure) {
            try {
                if (results != null) append("matrix_lifecycle\tFAIL\t" + Checks.sanitize(failure.toString()) + "\n");
            } catch (IOException ignored) {
                failure.addSuppressed(ignored);
            }
            com.mojang.logging.LogUtils.getLogger().error("Blockphone test matrix failed", failure);
            finish(mc, false);
        }
    }

    private static boolean prepareGroupLan(Minecraft mc) throws IOException {
        if (lanPublished) return true;
        Path game = mc.gameDirectory.toPath().toRealPath();
        Path group = Path.of(System.getProperty("blockphone.matrix.groupDir")).toRealPath();
        if (!game.equals(group.resolve("group_host").resolve("game"))
                || !Files.isRegularFile(game.resolve(".blockphone-matrix-run"), java.nio.file.LinkOption.NOFOLLOW_LINKS))
            throw new IllegalStateException("Group LAN host is outside its disposable game directory");
        if (!opening) {
            if (!(mc.screen instanceof TitleScreen)) return false;
            Path saves = game.resolve("saves");
            if ((Files.exists(saves, java.nio.file.LinkOption.NOFOLLOW_LINKS) && !saves.toRealPath().equals(saves))
                    || Files.exists(saves.resolve(GROUP_LAN_WORLD), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                throw new IllegalStateException("Group LAN refuses a reused save or redirected save directory");
            opening = true;
            openWorld(mc, GROUP_LAN_WORLD);
            return false;
        }
        var server = mc.getSingleplayerServer();
        if (server == null || mc.level == null || mc.player == null || mc.getConnection() == null) return false;
        int port = Integer.parseInt(System.getProperty("blockphone.matrix.port"));
        if (port < 1024 || port > 65535)
            throw new IllegalStateException("Unexpected group loopback port");
        if (loopbackReady == null) {
            if (server.isPublished()) throw new IllegalStateException("Fixture already published");
            loopbackReady = new CompletableFuture<>();
            server.execute(() -> {
                try {
                    var publishedPort = net.minecraft.client.server.IntegratedServer.class.getDeclaredField("publishedPort");
                    publishedPort.setAccessible(true);
                    server.setUsesAuthentication(false);
                    var localhost = java.net.InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
                    server.getConnection().startTcpServerListener(localhost, port);
                    publishedPort.setInt(server, port);
                    LOG.info("Blockphone matrix offline fixture bound to {}:{}", localhost.getHostAddress(), port);
                    loopbackReady.complete(null);
                } catch (Exception | LinkageError failure) {
                    loopbackReady.completeExceptionally(failure);
                }
            });
            return false;
        }
        if (!loopbackReady.isDone()) return false;
        loopbackReady.join();
        Path temporary = game.resolve("matrix.group-ready.tmp");
        Files.writeString(temporary, Integer.toString(port) + "\n", java.nio.charset.StandardCharsets.US_ASCII,
                StandardOpenOption.CREATE_NEW);
        Files.move(temporary, game.resolve("matrix.group-ready"), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        lanPublished = true;
        return true;
    }

    private static void openWorld(Minecraft mc, String world) {
//? if >=26.4 {
/*                var settings = new LevelSettings(world, GameType.SURVIVAL,
                        new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false),
                        true, WorldDataConfiguration.DEFAULT);
*///?} else {
                var settings = new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true,
                        new net.minecraft.world.level.GameRules(), WorldDataConfiguration.DEFAULT);
//?}
                mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(273841L, false, false),
                        WorldPresets::createNormalWorldDimensions, mc.screen);
    }

    private static void write(Checks checks) throws IOException {
        for (var entry : checks.lines.entrySet()) append(entry.getKey() + "\t" + entry.getValue() + "\n");
    }

    private static void append(String value) throws IOException {
        Files.writeString(results, value, StandardOpenOption.APPEND);
    }

    private static void finish(Minecraft mc, boolean success) {
        try {
            if (results != null) append("DONE\t" + (success ? "PASS" : "FAIL") + "\t\n");
        } catch (IOException e) {
            com.mojang.logging.LogUtils.getLogger().error("Could not write Blockphone test matrix result", e);
        } finally {
            done = true;
            mc.stop();
        }
    }
}
