package dev.blockphone.client;

import dev.blockphone.Blockphone;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashSet;
import java.util.Set;

/** Nutzt den regulaeren Foto-Modus samt Render-Durchgang und GPU-Readback. */
final class MatrixUiLiveCases {
    private static final long LIMIT_NS = java.util.concurrent.TimeUnit.SECONDS.toNanos(45);
    private static boolean inventoryRequested;
    private static boolean tripodDone;
    private static long frameStart;
    private static long earliestShutter;
    private static boolean shutterSent;
    private static String captureReadError = "none";
    private static long deadline;
    /** So lange muss die Szene am Stueck bereit sein: Chunk-Einblendung (0,75 s), Neubau nach dem Platzieren, Augenhoehe. */
    private static final long SETTLE_NS = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(1500);
    private static long readySince;
    private static net.minecraft.core.BlockPos standing;
    private static ItemStack previousHand;
    private static Set<File> known = new HashSet<>();
    private static boolean previousBack;
    private static int stage;
    private static BufferedImage front;
    /** Dieselbe Aufnahme mit unsichtbarer Figur, zum Vergleich. */
    private static boolean figureHidden;
    private static File fixture;
    private static long fixtureDeadline;
    private static boolean fixtureDone;
    private static File captured;

    private MatrixUiLiveCases() {}

    static boolean tick(Minecraft mc, MatrixHarness.Checks checks) {
        if (!tripodDone) tripodDone = MatrixUiCases.finishTripod(checks);
        if (stage == 0) {
            if (!inventoryRequested) {
                inventoryRequested = true;
                mc.options.pauseOnLostFocus = false;
                previousHand = mc.player.getMainHandItem().copy();
                previousBack = SelfieCamera.isBackCamera();
                var uuid = mc.player.getUUID();
                var server = mc.getSingleplayerServer();
                deadline = System.nanoTime() + LIMIT_NS;
                server.execute(() -> {
                    var player = server.getPlayerList().getPlayer(uuid);
                    if (player == null) return;
                    prepareStage(player.blockPosition(), server.overworld());
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blockphone.PHONE.get()));
                });
                return false;
            }
            if (!mc.player.getMainHandItem().is(Blockphone.PHONE.get())) {
                if (System.nanoTime() < deadline) return false;
                fail(checks, "live.external_addons", "Timed out waiting for server-issued test phone");
                fail(checks, "live.camera_front", "Timed out waiting for server-issued test phone");
                fail(checks, "live.camera_back", "No test phone available");
                fail(checks, "live.gallery_capture", "No camera capture available");
                stage = 4;
                return tickGalleryFixture(checks) && tripodDone;
            }
            // CameraMode.enter schliesst den Ladebildschirm; vorher fehlt die Figur, weil ihr Chunk noch nicht gezeichnet wird.
            if (!sceneReady(mc)) {
                if (System.nanoTime() < deadline) return false;
                String detail = "Scene not ready: screen=" + mc.screen + ", section drawable=" + sectionDrawable(mc);
                fail(checks, "live.external_addons", detail);
                fail(checks, "live.camera_front", detail);
                fail(checks, "live.camera_back", detail);
                fail(checks, "live.gallery_capture", detail);
                stage = 4;
                return tickGalleryFixture(checks) && tripodDone;
            }
            checks.run("live.external_addons", () -> {
                var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("blockphone_matrix_addon", "fixture");
                var app = dev.blockphone.api.client.PhoneApps.get(id).orElseThrow(
                        () -> new AssertionError("Separate fixture add-on did not register through its loader"));
                var action = app.action();
                verifyExternalFixture(mc, action);
                int before = app.badge();
                require(dev.blockphone.api.client.PhoneApps.open(id), "External fixture could not open through PhoneApps");
                require(app.badge() == before + 1, "External add-on callback did not run");
            });
            known.addAll(Photos.list());
            if (previousBack) SelfieCamera.toggle();
            CameraMode.enter();
            frameStart = CameraMode.completedFrames();
            stage = 1;
            deadline = System.nanoTime() + LIMIT_NS;
        }
        boolean fixtureComplete = tickGalleryFixture(checks);
        if (stage == 4) return fixtureComplete && tripodDone;
        if (stage == 3) {
            var entry = Photos.full(captured);
            if (entry == null && System.nanoTime() < deadline) return false;
            checks.run("live.gallery_capture", () -> {
                require(Photos.list().contains(captured), "Real capture was not listed in Photos");
                require(entry != null && entry.width() > 0 && entry.height() > 0,
                        "Timed out waiting for the gallery to decode and upload the real camera capture");
            });
            Photos.releaseFull();
            stage = 4;
            return fixtureComplete && tripodDone;
        }
        if (!shutterSent && CameraMode.isActive() && CameraMode.completedFrames() >= frameStart + 3
                && System.nanoTime() >= earliestShutter) {
            CameraMode.shutter();
            shutterSent = true;
        }
        Photos.changed();
        for (File file : Photos.list()) {
            if (known.contains(file)) continue;
            BufferedImage image;
            try {
                image = ImageIO.read(file);
            } catch (java.io.IOException incomplete) {
                captureReadError = incomplete.toString();
                continue; // Schreiben auf dem IO-Thread kann noch laufen.
            }
            if (image == null) continue;
            known.add(file);
            if (stage == 1) {
                if (!figureHidden) {
                    front = image;
                    hideFigure(mc, true);
                } else {
                    checks.run("live.camera_front", () -> {
                        validFrame(front);
                        validFrame(image);
                        requireFigure(front, image);
                    });
                    hideFigure(mc, false);
                    SelfieCamera.toggle();
                    stage = 2;
                }
                frameStart = CameraMode.completedFrames();
                shutterSent = false;
                earliestShutter = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(650);
                captureReadError = "none";
                deadline = System.nanoTime() + LIMIT_NS;
                return false;
            }
            checks.run("live.camera_back", () -> {
                validFrame(image);
                require(SelfieCamera.isBackCamera(), "Back lens was not selected");
                require(different(front, image), "Front and back render returned identical pixels");
            });
            captured = file;
            cleanup(mc);
            stage = 3;
            deadline = System.nanoTime() + LIMIT_NS;
            return false;
        }
        if (System.nanoTime() < deadline) return false;
        String diagnostic = "completed camera frames=" + (CameraMode.completedFrames() - frameStart)
                + ", camera active=" + CameraMode.isActive() + ", shutter sent=" + shutterSent
                + ", comparison without figure=" + figureHidden + ", latest PNG error=" + captureReadError;
        if (stage == 1) fail(checks, "live.camera_front", "No readable front photo: " + diagnostic);
        fail(checks, "live.camera_back", stage == 2 ? "No readable back photo: " + diagnostic : "No front frame to compare");
        fail(checks, "live.gallery_capture", "No real back-camera capture to open");
        cleanup(mc);
        stage = 4;
        return fixtureComplete && tripodDone;
    }

    private static boolean tickGalleryFixture(MatrixHarness.Checks checks) {
        if (fixtureDone) return true;
        if (fixture == null) {
            try {
                java.nio.file.Files.createDirectories(Photos.dir().toPath());
                fixture = java.nio.file.Files.createTempFile(Photos.dir().toPath(), "matrix-gallery-", ".png").toFile();
                var image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
                if (!ImageIO.write(image, "png", fixture)) throw new java.io.IOException("PNG writer unavailable");
                Photos.changed();
                known.add(fixture);
                fixtureDeadline = System.nanoTime() + LIMIT_NS;
            } catch (java.io.IOException failure) {
                fail(checks, "photos.gallery_fixture", failure.toString());
                return fixtureDone = true;
            }
        }
        // Photos.full startet das Lesen im Hintergrund; die Textur entsteht spaeter auf dem Client-Thread.
        var image = Photos.full(fixture);
        if (image == null && System.nanoTime() < fixtureDeadline) return false;
        checks.run("photos.gallery_fixture", () -> {
            require(Photos.list().contains(fixture), "Gallery did not list the generated PNG");
            require(image != null && image.width() > 0 && image.height() > 0,
                    "Timed out waiting for the gallery to decode and upload the generated PNG");
            Photos.releaseFull();
            require(Photos.delete(fixture), "Gallery could not delete its own fixture");
            require(!Photos.list().contains(fixture), "Deleted fixture still appears in the gallery");
        });
        return fixtureDone = true;
    }

    private static void verifyExternalFixture(Minecraft mc, Runnable action) {
        final String modId = "blockphone_matrix_addon";
        final String className = "dev.blockphone.matrixaddon.Fixture";
        final String entry = "dev/blockphone/matrixaddon/Fixture.class";
        final String marker = "blockphone-matrix-fixture.marker";
        final String nonce = "blockphone-independent-runtime-addon-v1";
        require(action != null, "External fixture did not supply an action");
        try {
            var jar = mc.gameDirectory.toPath().resolve("mods").resolve("blockphone-matrix-addon.jar");
            require(java.nio.file.Files.isRegularFile(jar), "Separately staged fixture JAR missing");
            try (var zip = new java.util.jar.JarFile(jar.toFile())) {
                require(zip.getJarEntry(entry) != null, "Staged JAR does not contain the fixture class");
                var resource = zip.getJarEntry(marker);
                require(resource != null, "Staged JAR has no fixture provenance marker");
                try (var stream = zip.getInputStream(resource)) {
                    require(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).strip().equals(nonce),
                            "Staged fixture JAR marker is incorrect");
                }
            }
            String loadedMarker;
            try {
                var loaderType = Class.forName("net.fabricmc.loader.api.FabricLoader");
                Object loader = loaderType.getMethod("getInstance").invoke(null);
                var container = ((java.util.Optional<?>) loaderType.getMethod("getModContainer", String.class)
                        .invoke(loader, modId)).orElseThrow();
                var type = Class.forName("net.fabricmc.loader.api.ModContainer");
                var declaredMarker = (java.nio.file.Path) ((java.util.Optional<?>) type.getMethod("findPath", String.class)
                        .invoke(container, marker)).orElseThrow();
                loadedMarker = java.nio.file.Files.readString(declaredMarker);
            } catch (ClassNotFoundException notFabric) {
                var loaderType = Class.forName("net.neoforged.fml.ModList");
                Object loader = loaderType.getMethod("get").invoke(null);
                Object info = loaderType.getMethod("getModFileById", String.class).invoke(loader, modId);
                require(info != null, "NeoForge did not load the fixture mod ID");
                var infoType = Class.forName("net.neoforged.neoforgespi.language.IModFileInfo");
                Object modFile = infoType.getMethod("getFile").invoke(info);
                var fileType = Class.forName("net.neoforged.neoforgespi.locating.IModFile");
                try {
                    var declaredMarker = (java.nio.file.Path) fileType.getMethod("findResource", String[].class)
                            .invoke(modFile, (Object) new String[]{marker});
                    loadedMarker = java.nio.file.Files.readString(declaredMarker);
                } catch (NoSuchMethodException modernNeoForge) {
                    var contents = fileType.getMethod("getContents").invoke(modFile);
                    var contentsType = Class.forName("net.neoforged.fml.jarcontents.JarContents");
                    byte[] markerBytes = (byte[]) contentsType.getMethod("readFile", String.class)
                            .invoke(contents, marker);
                    require(markerBytes != null, "NeoForge mod contents lack the fixture marker");
                    loadedMarker = new String(markerBytes, java.nio.charset.StandardCharsets.UTF_8);
                }
            }
            require(loadedMarker.strip().equals(nonce),
                    "Loaded mod container does not own the fixture marker");
            Class<?> host = action.getClass().getNestHost();
            require(host.getName().equals(className), "App callback is not defined by the external fixture class");
            try (var classBytes = host.getResourceAsStream("/" + entry)) {
                require(classBytes != null && new String(classBytes.readAllBytes(),
                        java.nio.charset.StandardCharsets.ISO_8859_1).contains(nonce),
                        "Executing callback class does not carry the independent fixture marker");
            }
        } catch (ReflectiveOperationException | java.io.IOException | java.util.NoSuchElementException failure) {
            throw new AssertionError("Could not verify the staged add-on and loaded mod container: " + failure, failure);
        }
    }

    private static void validFrame(BufferedImage image) {
        int width = image.getWidth(), height = image.getHeight();
        require(width > 24 && height > width, "Camera photo is not a usable portrait render");
        require(Math.abs(width - Math.round(height * 9f / 16f)) < 3, "Unexpected camera frame aspect ratio");
        Set<Integer> colors = new HashSet<>();
        for (int y = 0; y < height; y += Math.max(1, height / 40)) {
            for (int x = 0; x < width; x += Math.max(1, width / 30)) colors.add(image.getRGB(x, y) & 0xffffff);
        }
        require(colors.size() > 8, "Captured frame is blank or nearly uniform");
    }

    /** Freie Flaeche um den Spieler, damit kein Blatt und keine Wand die Figur verdeckt. */
    private static void prepareStage(net.minecraft.core.BlockPos feet, net.minecraft.server.level.ServerLevel level) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int y = -1; y <= 3; y++) {
                    var block = y < 0 ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR;
                    level.setBlock(feet.offset(x, y, z), block.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** Ladebildschirm von selbst zu, Buehne angekommen, Chunk-Abschnitt der Figur gezeichnet, und das eine Weile am Stueck. */
    private static boolean sceneReady(Minecraft mc) {
        var feet = mc.player.blockPosition();
        boolean ready = mc.screen == null && mc.player.tickCount >= 20 && feet.equals(standing)
                && mc.level.getBlockState(feet.below()).is(net.minecraft.world.level.block.Blocks.STONE)
                && sectionDrawable(mc);
        standing = feet;
        if (!ready) {
            readySince = 0;
            return false;
        }
        if (readySince == 0) readySince = System.nanoTime();
        return System.nanoTime() - readySince >= SETTLE_NS;
    }

    /** Dieselbe Pruefung, mit der Minecraft Figuren in noch nicht gezeichneten Abschnitten auslaesst. */
    private static boolean sectionDrawable(Minecraft mc) {
//? if >=26.4 {
        /*long fade = (long) (mc.options.chunkSectionFadeInTime().get() * 1000);
        return mc.levelRenderer.isSectionCompiledAndVisible(mc.player.blockPosition(), fade);
        *///?} else {
        return mc.levelRenderer.isSectionCompiled(mc.player.blockPosition());
//?}
    }

    private static void hideFigure(Minecraft mc, boolean hidden) {
        figureHidden = hidden;
        if (mc.player != null) mc.player.setInvisible(hidden); // nur auf dem Client
    }

    /** Vor dem Koerper muss sich das Bild aendern, sobald die Figur unsichtbar ist. Sonst war sie nie im Foto. */
    private static void requireFigure(BufferedImage with, BufferedImage without) {
        int width = with.getWidth(), height = with.getHeight();
        require(width == without.getWidth() && height == without.getHeight(), "Window size changed between the front photos");
        int total = 0, changed = 0;
        for (int y = height * 40 / 100; y < height * 85 / 100; y += 2) {
            for (int x = width * 42 / 100; x < width * 60 / 100; x += 2) {
                int a = with.getRGB(x, y), b = without.getRGB(x, y);
                int delta = Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255))
                        + Math.abs((a & 255) - (b & 255));
                total++;
                if (delta > 30) changed++;
            }
        }
        require(changed * 2 >= total, "Own figure is missing in the front photo: only " + changed + " of " + total
                + " body pixels differ from the same photo without the figure");
    }

    private static boolean different(BufferedImage a, BufferedImage b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return true;
        for (int y = 0; y < a.getHeight(); y += 7) {
            for (int x = 0; x < a.getWidth(); x += 7) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) return true;
            }
        }
        return false;
    }

    private static void fail(MatrixHarness.Checks checks, String id, String detail) {
        checks.run(id, () -> { throw new AssertionError(detail); });
    }

    private static void cleanup(Minecraft mc) {
        CameraMode.exit();
        hideFigure(mc, false);
        if (SelfieCamera.isBackCamera() != previousBack) SelfieCamera.toggle();
        if (mc.player != null) mc.player.setItemInHand(InteractionHand.MAIN_HAND, previousHand);
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
}
