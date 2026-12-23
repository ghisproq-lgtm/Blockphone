package dev.blockphone.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.BlockphoneConfig;
import dev.blockphone.tripod.TripodBlock;
import dev.blockphone.tripod.TripodBlockEntity;
import dev.blockphone.tripod.TripodManager;
import dev.blockphone.tripod.Tripods;
import net.minecraft.client.Minecraft;
//? if <26.4 {
import net.minecraft.client.renderer.texture.AbstractTexture;
//?}
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
//? if >=26.4 {
/*import net.minecraft.world.level.gamerules.GameRules;
*///?} else {
import net.minecraft.world.level.GameRules;
//?}
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.slf4j.Logger;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Nur fuer das Testfenster (gradlew runClientTestTripod, -Dblockphone.tripodtest=true): legt die
 * flache Welt "TripodTest" neu an, stellt ein Stativ auf, setzt das Handy ein, macht Bilder aus der
 * Stativ-Kamera (Video und Kamera-App mit Selbstausloeser), prueft "zu weit weg", Drehen, dass
 * Fremde nichts klauen koennen, Herausnehmen und Abbauen. Ergebnis in run-test-tripod/stativ-test.txt,
 * Bilder in run-test-tripod/screenshots/, dann beendet sich das Spiel.
 */
public final class TripodTest {
    private TripodTest() {}

    /** "true" = ganzer Test, "model" = nur Bilder vom Modell (TripodModelShots). */
    private static final String MODE = System.getProperty("blockphone.tripodtest", "");
    static final boolean ENABLED = MODE.equals("true") || MODE.equals("model");
    private static final Logger LOG = LogUtils.getLogger();
    private static final String WORLD = "TripodTest";
    private static final List<String> RESULTS = new ArrayList<>();

    private static int menuTicks, ticks;
    private static boolean started;
    private static volatile BlockPos start, tripod;
    private static int photosBefore;

    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            if (ENABLED) tick(Minecraft.getInstance());
        }
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (!started && ++menuTicks > 40 && mc.getOverlay() == null) {
                started = true;
                openWorld(mc);
            }
            return;
        }
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) return;
//? if >=26.4 {
/*        ticks++;
        if (ticks == 1) server.execute(() -> {
            server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
            server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        });
*///?} else {
        ticks++;
//?}
        if (MODE.equals("model")) {
            TripodModelShots.tick(mc, server, ticks);
            return;
        }
        UUID uuid = mc.player.getUUID();

        // ---- Aufbau: flache Welt, Mittag, Handy in der Hand, Stativ im Inventar
        if (ticks == 20) {
            cmd(server, "gamemode survival @a");
            cmd(server, "time set 6000");
            cmd(server, "gamerule doDaylightCycle false");
            cmd(server, "weather clear");
            onServer(server, uuid, sp -> {
//? if >=26.4 {
/*                start = sp.serverLevel().getRespawnData().pos();
*///?} else {
                start = sp.serverLevel().getSharedSpawnPos();
//?}
                start = new BlockPos(start.getX(), sp.serverLevel().getHeight(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, start.getX(), start.getZ()), start.getZ());
                tripod = start.offset(0, 0, 2);
                Inventory inv = sp.getInventory();
                inv.clearContent();
                inv.setItem(0, new ItemStack(Blockphone.PHONE.get()));
                inv.setItem(1, new ItemStack(Tripods.TRIPOD_ITEM.get(), 2));
                sp.connection.teleport(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0f, 30f);
                // etwas Kulisse hinter dem Platz, wo man spaeter steht
                BlockPos w = tripod.offset(0, 0, 9);
                cmd(server, "fill " + (w.getX() - 4) + " " + w.getY() + " " + w.getZ() + " " + (w.getX() + 4) + " "
                        + (w.getY() + 3) + " " + w.getZ() + " minecraft:bricks");
                cmd(server, "setblock " + (w.getX() - 2) + " " + w.getY() + " " + (w.getZ() - 1) + " minecraft:poppy");
                cmd(server, "setblock " + (w.getX() + 2) + " " + w.getY() + " " + (w.getZ() - 1) + " minecraft:dandelion");
            });
        }

        // ---- 1. Stativ aufstellen (echter Rechtsklick auf den Boden, Blick nach Sueden)
        if (ticks == 50) {
            NeoTestCompat.selectSlot(mc.player.getInventory(), 1);
        }
        if (ticks == 52) {
            BlockPos ground = tripod.below();
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false));
        }
        if (ticks == 62) {
            onServer(server, uuid, sp -> {
                BlockState st = sp.level().getBlockState(tripod);
                check("Stativ aufgestellt, schaut nach Sueden (Drehung " + (st.is(Tripods.TRIPOD.get()) ? st.getValue(TripodBlock.ROTATION) : -1) + ")",
                        st.is(Tripods.TRIPOD.get()) && st.getValue(TripodBlock.ROTATION) == 0);
                BlockState top = sp.level().getBlockState(tripod.above());
                check("Oberer Teil (Kopf) steht ueber dem Stativ",
                        top.is(Tripods.TRIPOD.get()) && !TripodBlock.isLower(top));
            });
        }

        // ---- 2. Handy einsetzen: echter Klick auf den Kopf (oberer Block), so wie ein Spieler zielt
        if (ticks == 63) teleport(server, uuid, Vec3.atBottomCenterOf(tripod).add(0.15, 0, 2.3), tripod, 1.45);
        if (ticks == 65) {
            NeoTestCompat.selectSlot(mc.player.getInventory(), 0);
//? if >=26.4 {
/*            mc.gui.hud.getChat().clearMessages(false); // Chat weg, damit der Hinweis im Bild lesbar ist
*///?} else {
            mc.gui.getChat().clearMessages(false); // Chat weg, damit der Hinweis im Bild lesbar ist
//?}
        }
        if (ticks == 75) {
            boolean head = mc.hitResult instanceof BlockHitResult bh && bh.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                    && bh.getBlockPos().equals(tripod.above());
            check("Fadenkreuz auf dem Kopf trifft das Stativ (Ziel " + (mc.hitResult instanceof BlockHitResult bh2 ? bh2.getBlockPos().subtract(tripod) : "nichts") + ")", head);
            grab(mc, "stativ_kopf_umriss");
        }
        if (ticks == 77 && mc.hitResult instanceof BlockHitResult bh) {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, bh);
        }
        if (ticks == 82) grab(mc, "stativ_hinweis_taste");
        if (ticks == 80) {
            onServer(server, uuid, sp -> {
                boolean inBe = sp.level().getBlockEntity(tripod) instanceof TripodBlockEntity be && be.hasPhone() && uuid.equals(be.owner());
                boolean gone = !sp.getInventory().hasAnyMatching(s -> s.is(Blockphone.PHONE.get()));
                check("Handy eingesetzt (auf dem Stativ: " + inBe + ", nicht mehr im Inventar: " + gone
                        + ", zaehlt weiter als Handy: " + dev.blockphone.api.PhoneServerApi.hasPhone(sp) + ")",
                        inBe && gone && dev.blockphone.api.PhoneServerApi.hasPhone(sp));
            });
            check("Client weiss, wo das Handy steht", TripodClient.hasPlacedPhone() && tripod.equals(TripodClient.pos()));
        }
        if (ticks == 85) teleport(server, uuid, Vec3.atBottomCenterOf(tripod).add(2.2, 0, -1.6), tripod, 1.6);
        if (ticks == 100) grab(mc, "stativ_mit_handy");

        // ---- 3. Vor die Kamera stellen, Video-Bild aus der Stativ-Kamera
        if (ticks == 105) teleport(server, uuid, Vec3.atBottomCenterOf(tripod).add(0.3, 0, 4.0), tripod, 1.6);
        if (ticks == 125) {
            SelfieCamera.View v = SelfieCamera.view(mc.player, 1f);
            double d = v.cam().distanceTo(Vec3.atBottomCenterOf(tripod));
            check(String.format("Kamera sitzt auf dem Stativ (Abstand %.2f, Blick %.0f Grad)", d, v.yaw()), d < 2.0 && Math.abs(v.yaw()) < 1);
            check("Stativ ist nah genug", !TripodClient.tooFar(mc));
            SelfieCamera.requestShots(); // handyshot-selfie.png = Video-Durchgang aus Sicht des Stativs
        }
        if (ticks == 160) saveVideoFrame(mc, "stativ_video_bild");
        if (ticks == 170) check("Videobild wird gerechnet", SelfieCamera.texture() != null);

        // ---- 4. Kamera-App: Foto vom Stativ mit Selbstausloeser (10 s ist gleich eingestellt)
        if (ticks == 200) {
            photosBefore = countPhotos(mc);
            CameraMode.enter();
        }
        if (ticks == 230) {
            grab(mc, "stativ_kamera_app");
            CameraMode.shutter();
        }
        if (ticks == 260) grab(mc, "stativ_countdown");
        if (ticks == 470) {
            int now = countPhotos(mc);
            check("Foto mit Selbstausloeser vom Stativ gespeichert (" + photosBefore + " -> " + now + ")", now == photosBefore + 1);
            copyNewestPhoto(mc, "stativ_foto");
            CameraMode.exit();
        }

        // ---- 5. Handy oeffnen (Taste P), obwohl es auf dem Stativ steht
        if (ticks == 480) net.minecraft.client.KeyMapping.click(BlockphoneClient.OPEN_PHONE.getKey());
        if (ticks == 490) {
            check("Taste P oeffnet das Handy (steht auf dem Stativ)", mc.screen instanceof PhoneScreen);
            mc.setScreen(null);
        }

        // ---- 6. Weit weg: kein Absturz, Hinweis statt Bild
        if (ticks == 500) teleport(server, uuid, Vec3.atBottomCenterOf(tripod).add(600, 0, 0), null, 0);
        if (ticks == 580) {
            check("600 Bloecke weg: Stativ gilt als zu weit weg", TripodClient.tooFar(mc));
            ArmPoses.debugUntil = System.currentTimeMillis() + 4000; // Kamera laufen lassen wie im Anruf
            CameraMode.enter();
        }
        if (ticks == 620) {
            grab(mc, "stativ_zu_weit_kamera_app");
            check("Weit weg: Videobild ist ein Hinweisbild (kein Absturz)", SelfieCamera.texture() != null);
            saveVideoFrame(mc, "stativ_zu_weit_video");
            CameraMode.exit();
        }

        // ---- 7. Zurueck, drehen mit Shift+Rechtsklick (leere Hand)
        if (ticks == 630) teleport(server, uuid, Vec3.atBottomCenterOf(tripod).add(-0.5, 0, -2.0), tripod, 1.0);
        if (ticks == 700) {
            check("Wieder nah: Kamera geht wieder", !TripodClient.tooFar(mc));
            NeoTestCompat.selectSlot(mc.player.getInventory(), 2); // leerer Platz
            mc.options.keyShift.setDown(true);
        }
        if (ticks == 705) clickTripod(mc);
        if (ticks == 708) mc.options.keyShift.setDown(false);
        if (ticks == 720) {
            BlockState st = mc.level.getBlockState(tripod);
            check("Shift+Rechtsklick dreht den Kopf (Drehung " + st.getValue(TripodBlock.ROTATION) + ")",
                    st.is(Tripods.TRIPOD.get()) && st.getValue(TripodBlock.ROTATION) == 1);
            float legs = mc.level.getBlockEntity(tripod) instanceof dev.blockphone.tripod.TripodBlockEntity tbe ? tbe.legYaw() : -1;
            check("Beine bleiben stehen (Beine " + legs + " Grad, Kopf " + TripodBlock.yaw(st) + " Grad)",
                    legs == 0f && TripodBlock.yaw(st) != 0f);
        }

        // ---- 8. Fremder Spieler: kann nicht herausnehmen und nicht abbauen
        if (ticks == 725) {
            server.execute(() -> {
                ServerLevel level = server.overworld();
                FakePlayer thief = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-0000000d1eb0"), "Dieb"));
//? if >=26.4 {
/*                thief.snapTo(tripod.getX() + 0.5, tripod.getY(), tripod.getZ() - 1.5, 0f, 0f);
*///?} else {
                thief.moveTo(tripod.getX() + 0.5, tripod.getY(), tripod.getZ() - 1.5, 0f, 0f);
//?}
                thief.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                level.getBlockState(tripod).useWithoutItem(level, thief,
                        new BlockHitResult(Vec3.atCenterOf(tripod), Direction.NORTH, tripod, false));
                boolean stillThere = level.getBlockEntity(tripod) instanceof TripodBlockEntity be && be.hasPhone();
                boolean broke = thief.gameMode.destroyBlock(tripod) | thief.gameMode.destroyBlock(tripod.above());
                boolean stillStanding = level.getBlockState(tripod).is(Tripods.TRIPOD.get())
                        && level.getBlockEntity(tripod) instanceof TripodBlockEntity be2 && be2.hasPhone();
                check("Fremder kann das Handy nicht herausnehmen und das Stativ nicht abbauen",
                        stillThere && !broke && stillStanding && !thief.getInventory().hasAnyMatching(s -> s.is(Blockphone.PHONE.get())));
            });
        }

        // ---- 9. Herausnehmen (Rechtsklick mit leerer Hand)
        if (ticks == 735) clickTripod(mc);
        if (ticks == 750) {
            onServer(server, uuid, sp -> {
                boolean inHand = sp.getMainHandItem().is(Blockphone.PHONE.get());
                boolean empty = sp.level().getBlockEntity(tripod) instanceof TripodBlockEntity be && !be.hasPhone();
                check("Herausnehmen: Handy wieder in der Hand, Stativ leer", inHand && empty && !TripodManager.hasPhoneOnTripod(sp));
            });
            check("Client weiss: Handy nicht mehr auf dem Stativ", !TripodClient.hasPlacedPhone());
        }
        if (ticks == 755) grab(mc, "stativ_leer");

        // ---- 10. Wieder einsetzen und das Stativ abbauen: Handy kommt zurueck
        if (ticks == 760) clickTripod(mc);
        if (ticks == 775) {
            onServer(server, uuid, sp -> {
                boolean in = sp.level().getBlockEntity(tripod) instanceof TripodBlockEntity be && be.hasPhone();
                // am Kopf abbauen: das ganze Stativ geht ab, genau ein Stativ faellt heraus
                boolean broke = sp.gameMode.destroyBlock(tripod.above());
                boolean air = sp.level().getBlockState(tripod).isAir() && sp.level().getBlockState(tripod.above()).isAir();
                boolean back = sp.getInventory().hasAnyMatching(s -> s.is(Blockphone.PHONE.get()));
                int drops = sp.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                new net.minecraft.world.phys.AABB(tripod).inflate(2), e -> e.getItem().is(Tripods.TRIPOD_ITEM.get()))
                        .stream().mapToInt(e -> e.getItem().getCount()).sum();
                check("Abbauen am Kopf: ganzes Stativ weg, 1 Stativ faellt heraus (" + drops + "), Handy zurueck (vorher eingesetzt: " + in + ")",
                        in && broke && air && back && drops == 1 && !TripodManager.hasPhoneOnTripod(sp));
            });
        }
        if (ticks == 790) {
            check("Client weiss: kein Handy mehr auf einem Stativ", !TripodClient.hasPlacedPhone());
//? if >=26.4 {
/*            var recipe = server.getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(Registries.RECIPE, ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "tripod")));
*///?} else {
            var recipe = server.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "tripod"));
//?}
            check("Rezept fuer das Stativ ist da", recipe.isPresent());
        }

        if (ticks == 800) {
            boolean ok;
            synchronized (RESULTS) {
                ok = !RESULTS.isEmpty() && RESULTS.stream().allMatch(r -> r.startsWith("OK"));
                RESULTS.add(ok ? "ALLES OK" : "FEHLER");
            }
            try {
                Files.write(mc.gameDirectory.toPath().resolve("stativ-test.txt"), RESULTS, StandardCharsets.UTF_8);
            } catch (Exception e) {
                LOG.warn("Blockphone: Testergebnis nicht gespeichert", e);
            }
        }
        if (ticks == 810) mc.stop();
    }

    // ------------------------------------------------------------ Hilfen

    private static void clickTripod(Minecraft mc) {
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(tripod), Direction.NORTH, tripod, false));
    }

    /** Spieler an eine Stelle setzen, Blick auf das Stativ (Kamerahoehe). */
    private static void teleport(IntegratedServer server, UUID uuid, Vec3 at, BlockPos lookAt, double lookY) {
        onServer(server, uuid, sp -> {
            float yaw = 0, pitch = 0;
            if (lookAt != null) {
                Vec3 target = Vec3.atBottomCenterOf(lookAt).add(0, lookY, 0);
                Vec3 d = target.subtract(at.add(0, sp.getEyeHeight(), 0));
                yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                pitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
            }
            sp.connection.teleport(at.x, at.y, at.z, yaw, pitch);
        });
    }

    /** Das kleine Kamerabild (genau das, was im Anruf verschickt wuerde) als PNG speichern. */
    private static void saveVideoFrame(Minecraft mc, String name) {
        if (SelfieCamera.texture() == null) {
            LOG.warn("Blockphone Stativ-Test: kein Videobild fuer {}", name);
            return;
        }
//? if >=26.4 {
/*        BlockphoneConfig.Quality q = BlockphoneConfig.VIDEO_QUALITY.get();
        var tex = mc.getTextureManager().getTexture(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "selfie"));
        var target = PhoneRenderTargets.create("Stativ-Test", q.width, q.height, false);
        try {
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.copyTextureToTexture(tex.textureView().texture(), target.getColorTexture(), 0, 0, 0, 0, 0, q.width, q.height);
            PhoneRenderTargets.read(target, img -> {
                try (img) {
                    File dir = new File(mc.gameDirectory, "screenshots");
                    dir.mkdirs();
                    img.writeToFile(new File(dir, "handyshot-" + name + ".png"));
                } catch (Exception e) {
                    LOG.warn("Blockphone Stativ-Test: Videobild nicht gespeichert", e);
                } finally {
                    target.destroyBuffers();
                }
            });
        } catch (RuntimeException e) {
            target.destroyBuffers();
            LOG.warn("Blockphone Stativ-Test: Videobild nicht gespeichert", e);
        }
*///?} else {
        BlockphoneConfig.Quality q = BlockphoneConfig.VIDEO_QUALITY.get();
        AbstractTexture tex = mc.getTextureManager().getTexture(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "selfie"));
        File dir = new File(mc.gameDirectory, "screenshots");
        dir.mkdirs();
        try (NativeImage img = new NativeImage(q.width, q.height, false)) {
            RenderSystem.bindTexture(tex.getId());
            img.downloadTexture(0, true);
            img.flipY();
            img.writeToFile(new File(dir, "handyshot-" + name + ".png"));
        } catch (Exception e) {
            LOG.warn("Blockphone Stativ-Test: Videobild nicht gespeichert", e);
        }
//?}
    }

    private static int countPhotos(Minecraft mc) {
        File[] files = new File(mc.gameDirectory, "screenshots/handy").listFiles((d, n) -> n.endsWith(".png"));
        return files == null ? 0 : files.length;
    }

    private static void copyNewestPhoto(Minecraft mc, String name) {
        File[] files = new File(mc.gameDirectory, "screenshots/handy").listFiles((d, n) -> n.endsWith(".png"));
        if (files == null || files.length == 0) return;
        File newest = java.util.Arrays.stream(files).max(Comparator.comparingLong(File::lastModified)).orElseThrow();
        try {
            Files.copy(newest.toPath(), new File(mc.gameDirectory, "screenshots/handyshot-" + name + ".png").toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            LOG.warn("Blockphone Stativ-Test: Foto nicht kopiert", e);
        }
    }

    static void openWorld(Minecraft mc) {
        // jedes Mal frisch, damit der Test immer gleich ablaeuft
        Path dir = mc.gameDirectory.toPath().resolve("saves").resolve(WORLD);
        try {
            if (Files.exists(dir)) {
                try (var walk = Files.walk(dir)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
        } catch (Exception e) {
            LOG.warn("Blockphone Stativ-Test: alte Welt nicht geloescht", e);
        }
//? if >=26.4 {
/*        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
*///?} else {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true,
                rules, WorldDataConfiguration.DEFAULT);
//?}
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261214L, false, false),
//? if >=26.4 {
/*                ra -> ra.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
*///?} else {
                ra -> ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
//?}
                mc.screen);
    }

    private static void check(String what, boolean ok) {
        String line = (ok ? "OK     " : "FEHLER ") + what;
        synchronized (RESULTS) {
            RESULTS.add(line);
        }
        LOG.info("Blockphone Stativ-Test: {}", line);
    }

    private static void cmd(IntegratedServer server, String command) {
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }

    private static void onServer(IntegratedServer server, UUID uuid, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) action.accept(sp);
        });
    }

    private static void grab(Minecraft mc, String name) {
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "handyshot-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }
}
