package dev.blockphone.client;

import dev.blockphone.Blockphone;
import dev.blockphone.PhoneColor;
import dev.blockphone.api.client.PhoneApps;
import dev.blockphone.tripod.TripodBlock;
import dev.blockphone.tripod.Tripods;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.concurrent.TimeUnit;

/** Laufzeitfaelle fuer alle vier Loader-/Versionsziele. */
final class MatrixUiCases {
    private MatrixUiCases() {}

    static void run(Minecraft mc, MatrixHarness.Checks checks) {
        checks.run("ui.phone_pages", () -> {
            var originalScreen = mc.screen;
            try {
                var phone = new PhoneScreen();
                mc.setScreen(phone);
                var page = PhoneScreen.class.getDeclaredField("page");
                page.setAccessible(true);
                require(page.get(phone).toString().equals("LOCK"), "New phone screen is not locked");
                var unlock = PhoneScreen.class.getDeclaredMethod("unlock", double.class, double.class);
                unlock.setAccessible(true);
                unlock.invoke(phone, -100d, -100d);
                require(page.get(phone).toString().equals("HOME"), "Unlocked phone did not navigate home");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot inspect phone navigation", e);
            } finally {
                mc.setScreen(originalScreen);
            }
        });
        checks.run("client.chat_storage_roundtrip", () -> {
            var server = mc.getSingleplayerServer();
            if (server == null) throw new AssertionError("No isolated integrated server");
            String world = server.getWorldData().getLevelName();
            if (!world.startsWith("blockphone-matrix-")) throw new AssertionError("Not a matrix world");
            String profile = mc.getUser().getName().replaceAll("[^A-Za-z0-9._-]", "_");
            var path = mc.gameDirectory.toPath().resolve("config/blockphone/messages")
                    .resolve(profile + "_welt-" + world.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
            var contact = java.util.UUID.randomUUID();
            String fixture = """
                    {"%s":{"name":"Matrix Friend","unread":1,"last":1000,
                      "msgs":[{"mine":false,"text":"Hello from the matrix","time":1000,
                               "gameTime":6000}]}}
                    """.formatted(contact);
            try {
                java.nio.file.Files.createDirectories(path.getParent());
                java.nio.file.Files.writeString(path, fixture, java.nio.file.StandardOpenOption.CREATE_NEW);
            } catch (java.io.IOException e) {
                throw new AssertionError("Cannot write fresh chat fixture", e);
            }
            Messages.load();
            var chat = Messages.chat(contact);
            require(chat != null && chat.unread == 1 && chat.msgs.size() == 1, "Chat fixture did not load");
            Messages.markRead(contact);
            Messages.load();
            var result = Messages.chat(contact);
            require(result != null && result.unread == 0, "Read status was not persisted");
            require("Matrix Friend".equals(result.name) && result.msgs.size() == 1,
                    "Peer or message was lost after saving");
            var message = result.msgs.getFirst();
            require(!message.mine && "Hello from the matrix".equals(message.text) && message.gameTime() == 6000,
                    "Message contents changed on save/reload");
        });
        checks.run("ui.notifications", () -> {
            var app = PhoneApps.all().stream().findFirst().orElseThrow().id();
            int before = PhoneApps.unseen(app);
            PhoneApps.notify(app, "Matrix", "Notification");
            require(PhoneApps.unseen(app) == before + 1, "Notification did not increment the unread badge");
            require(java.util.stream.IntStream.range(0, 300)
                            .anyMatch(y -> LockScreen.cardAt(1, 0, 0, 120, 60, y) == 0
                                    && LockScreen.cardAt(1, 0, 0, 120, -1, y) == -1),
                    "Lock-screen notification card was not selectable within its bounds");
        });
        checks.run("item.phone_colors", () -> {
            for (DyeColor color : DyeColor.values()) {
                var phone = PhoneColor.phone(color);
                require(phone.is(Blockphone.PHONE.get()), "Color factory did not return a phone");
                require(PhoneColor.get(phone.copy()) == color, "Color was not preserved in the stack: " + color);
            }
        });
        startTripod(mc);
        checks.run("maps.session_reset", () -> {
            try {
                var type = dev.blockphone.client.maps.MapsApp.class;
                var zoom = type.getDeclaredField("zoom");
                var follow = type.getDeclaredField("follow");
                var x = type.getDeclaredField("centerX");
                var z = type.getDeclaredField("centerZ");
                for (var field : new java.lang.reflect.Field[]{zoom, follow, x, z}) field.setAccessible(true);
                zoom.setFloat(null, 3f);
                follow.setBoolean(null, false);
                x.setDouble(null, 125d);
                z.setDouble(null, -140d);
                var reset = type.getDeclaredMethod("resetSession");
                reset.setAccessible(true);
                reset.invoke(null);
                require(zoom.getFloat(null) == 1f && follow.getBoolean(null)
                                && x.getDouble(null) == 0d && z.getDouble(null) == 0d,
                        "Map session did not reset its viewport");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot inspect map session", e);
            }
        });
        checks.run("games.rules", () -> {
            try {
                var gameType = Class.forName("dev.blockphone.client.games.Game");
                var create = dev.blockphone.client.games.GameKind.class.getDeclaredMethod("create");
                var start = gameType.getDeclaredMethod("start");
                var tick = gameType.getDeclaredMethod("tick");
                var pause = gameType.getDeclaredMethod("pause");
                var resume = gameType.getDeclaredMethod("resume");
                for (var method : new java.lang.reflect.Method[]{create, start, tick, pause, resume}) method.setAccessible(true);
                var ticks = gameType.getDeclaredField("ticks");
                var state = gameType.getDeclaredField("state");
                ticks.setAccessible(true);
                state.setAccessible(true);
                for (var kind : dev.blockphone.client.games.GameKind.values()) {
                    var game = create.invoke(kind);
                    require(state.get(game).toString().equals("READY"), kind + " must begin ready");
                    start.invoke(game);
                    for (int i = 0; i < 5; i++) tick.invoke(game);
                    require(state.get(game).toString().equals("RUNNING") && ticks.getInt(game) == 5, kind + " failed to run");
                    pause.invoke(game);
                    tick.invoke(game);
                    require(state.get(game).toString().equals("PAUSED") && ticks.getInt(game) == 5, kind + " advanced while paused");
                    resume.invoke(game);
                    tick.invoke(game);
                    require(ticks.getInt(game) == 6, kind + " failed to resume");
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Could not drive minigames", e);
            }
        });
        checks.run("camera.selfie_arm_pose", () -> {
            SelfieArmAim arm = new SelfieArmAim();
            arm.move(100, -100);
            require(Math.abs(arm.yawRadians() - Math.toRadians(15)) < 1e-6
                    && Math.abs(arm.pitchRadians() - Math.toRadians(15)) < 1e-6,
                    "Diagonal motion did not move both arm axes");
            for (int sign : new int[]{1, -1}) {
                arm.move(10000 * sign, -10000 * sign);
                double angle = sign * Math.PI / 4;
                require(Math.abs(arm.yawRadians() - angle) < 1e-6
                        && Math.abs(arm.pitchRadians() - angle) < 1e-6,
                        "Arm exceeded or did not reach its 45-degree limits");
                double[] lens = SelfieArmAim.swingLens(new double[]{1, .29, 1.5}, .29, angle);
                require(Math.abs(lens[0] - Math.sqrt(.5)) < 1e-6
                        && Math.abs(lens[1] - (.29 + sign * Math.sqrt(.5))) < 1e-6
                        && lens[2] == 1.5, "Lens did not swing symmetrically around the shoulder");
            }
            arm.reset();
            require(arm.yawRadians() == 0 && arm.pitchRadians() == 0, "Arm did not reset to neutral");
        });
        checks.run("camera.lens_math", () -> {
            double base = SelfieCamera.baseFov();
            require(Math.abs(base - SelfieCamera.zoomedFov(base, 1.0)) < 0.01, "1x changed the camera FOV");
            require(SelfieCamera.zoomedFov(base, 2.0) < base, "2x did not narrow the camera FOV");
            boolean wasWide = SelfieCamera.isWide();
            double oldFov = SelfieCamera.fov();
            try {
                SelfieCamera.toggleWide();
                require(SelfieCamera.isWide() != wasWide && SelfieCamera.fov() != oldFov,
                        "Wide toggle did not switch the active lens");
            } finally {
                if (SelfieCamera.isWide() != wasWide) SelfieCamera.toggleWide();
            }
        });
    }

    private static java.util.concurrent.CompletableFuture<Void> tripod;
    private static long tripodDeadline;

    private static void startTripod(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        BlockPos near = mc.player.blockPosition().offset(3, 8, 0);
        tripodDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(40);
        tripod = server.submit(() -> {
            var level = server.overworld();
            BlockPos lower = null;
            for (int dy = 0; dy < 32; dy++) {
                BlockPos candidate = near.above(dy);
                if (level.getBlockState(candidate.below()).isAir() && level.getBlockState(candidate).isAir()
                        && level.getBlockState(candidate.above()).isAir()) {
                    lower = candidate;
                    break;
                }
            }
            require(lower != null, "No suitable air column in the disposable world");
            BlockPos upper = lower.above();
            require(level.getBlockState(lower).isAir() && level.getBlockState(upper).isAir(),
                    "Tripod test location is obstructed");
            var block = Tripods.TRIPOD.get();
            try {
                level.setBlock(lower.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
                var base = block.defaultBlockState();
                level.setBlock(lower, base, Block.UPDATE_ALL);
                block.setPlacedBy(level, lower, base, null,
                        new net.minecraft.world.item.ItemStack(Tripods.TRIPOD_ITEM.get()));
                var top = level.getBlockState(upper);
                require(top.is(block) && top.getValue(TripodBlock.HALF) == DoubleBlockHalf.UPPER,
                        "Production tripod placement did not create the upper half");
                require(level.getBlockEntity(lower) instanceof dev.blockphone.tripod.TripodBlockEntity,
                        "Production tripod placement did not create its block entity");
                require(!TripodBlock.fullShape(level, lower).isEmpty(), "Tripod outline is empty");
                level.setBlock(upper, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                require(level.getBlockState(lower).isAir(), "Lower half survived removal of the upper half");
            } finally {
                level.setBlock(lower, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(upper, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(lower.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        });
    }

    static boolean finishTripod(MatrixHarness.Checks checks) {
        if (!tripod.isDone() && System.nanoTime() < tripodDeadline) return false;
        checks.run("world.tripod_pair", () -> {
            require(tripod.isDone(), "Integrated server did not run the tripod placement task within 40s");
            try {
                tripod.join();
            } catch (java.util.concurrent.CompletionException failure) {
                throw new AssertionError("Tripod placement/removal: " + failure.getCause(), failure.getCause());
            }
        });
        return true;
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
}
