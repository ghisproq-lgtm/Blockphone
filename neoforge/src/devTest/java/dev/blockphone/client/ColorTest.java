package dev.blockphone.client;

import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.PhoneColor;
import dev.blockphone.tripod.TripodBlock;
import dev.blockphone.tripod.TripodBlockEntity;
import dev.blockphone.tripod.Tripods;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=26.4 {
/*import net.minecraft.world.level.gamerules.GameRules;
*///?} else {
import net.minecraft.world.level.GameRules;
//?}
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
//? if <26.4 {
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;
//?}
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Nur fuer das Testfenster (gradlew runClientTestColors, -Dblockphone.colortest=true): flache Welt
 * "ColorTest", bunte Handys in der Hotbar, ein gefaerbtes Handy in der Hand und auf dem Stativ,
 * der eigene Kreativ-Reiter und das Rezept in der Werkbank. Prueft dazu, dass die Farbe beim
 * Einsetzen ins Stativ und Herausnehmen bleibt und dass das Rezept die Farbe setzt.
 * Ergebnis in run-test-colors/farben-test.txt, Bilder in run-test-colors/screenshots/handyshot-farben_*.
 */
public final class ColorTest {
    private ColorTest() {}

    static final boolean ENABLED = Boolean.getBoolean("blockphone.colortest");
    private static final Logger LOG = LogUtils.getLogger();
    private static final String WORLD = "ColorTest";
    private static final List<String> RESULTS = new ArrayList<>();
    private static final DyeColor[] HOTBAR = {DyeColor.RED, DyeColor.ORANGE, DyeColor.YELLOW, DyeColor.LIME,
            DyeColor.LIGHT_BLUE, DyeColor.BLUE, DyeColor.PURPLE, DyeColor.PINK, null};

    private static int menuTicks, ticks;
    private static boolean started;
    private static volatile BlockPos base, tripod, table;
    private static volatile boolean ready;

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
        UUID uuid = mc.player.getUUID();

        if (ticks == 2) {
            try {
                NeoTestCompat.resize(mc, 1280, 720);
            } catch (Exception ignored) {
            }
        }
        // ---- Aufbau
        if (ticks == 20) {
            mc.options.pauseOnLostFocus = false;
            mc.options.fov().set(70);
            cmd(server, "gamemode creative @a");
            cmd(server, "time set 6000");
            cmd(server, "weather clear");
            onServer(server, uuid, sp -> {
                ServerLevel level = sp.serverLevel();
//? if >=26.4 {
/*                BlockPos s = level.getRespawnData().pos();
*///?} else {
                BlockPos s = level.getSharedSpawnPos();
//?}
                base = new BlockPos(s.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                        s.getX(), s.getZ()), s.getZ());
                tripod = base.offset(0, 0, -3);
                table = base.offset(3, 0, 0);
                level.setBlock(tripod, Tripods.TRIPOD.get().defaultBlockState().setValue(TripodBlock.ROTATION, 0), 3);
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(tripod), Direction.SOUTH, tripod, false);

                // Einsetzen und Herausnehmen: Farbe muss bleiben
                sp.getInventory().clearContent();
                sp.setItemInHand(InteractionHand.MAIN_HAND, PhoneColor.phone(DyeColor.CYAN));
                level.getBlockState(tripod).useItemOn(sp.getMainHandItem(), level, sp, InteractionHand.MAIN_HAND, hit);
                boolean onTripod = level.getBlockEntity(tripod) instanceof TripodBlockEntity be
                        && be.hasPhone() && PhoneColor.get(be.phone()) == DyeColor.CYAN;
                check("Stativ: eingesetztes Handy behaelt die Farbe", onTripod);
                sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                level.getBlockState(tripod).useWithoutItem(level, sp, hit);
                boolean back = sp.getInventory().hasAnyMatching(st -> PhoneColor.get(st) == DyeColor.CYAN);
                check("Stativ: herausgenommenes Handy behaelt die Farbe", back);
                // fuer die Bilder wieder hinein
                sp.getInventory().clearContent();
                sp.setItemInHand(InteractionHand.MAIN_HAND, PhoneColor.phone(DyeColor.CYAN));
                level.getBlockState(tripod).useItemOn(sp.getMainHandItem(), level, sp, InteractionHand.MAIN_HAND, hit);

                // NBT hin und zurueck
                ItemStack red = PhoneColor.phone(DyeColor.RED);
//? if >=26.4 {
/*                var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
                ItemStack loaded = ItemStack.CODEC.encodeStart(ops, red).result()
                        .flatMap(tag -> ItemStack.CODEC.parse(ops, tag).result()).orElse(ItemStack.EMPTY);
*///?} else {
                ItemStack loaded = ItemStack.parseOptional(level.registryAccess(), (net.minecraft.nbt.CompoundTag) red.save(level.registryAccess()));
//?}
                check("Speichern: Farbe bleibt nach Speichern und Laden", PhoneColor.get(loaded) == DyeColor.RED);
                check("Ohne Farbe: altes Handy hat keine Farbe", PhoneColor.get(new ItemStack(Blockphone.PHONE.get())) == null);

                for (int i = 0; i < HOTBAR.length; i++) sp.getInventory().setItem(i, PhoneColor.phone(HOTBAR[i]));
                sp.getInventory().add(new ItemStack(Items.IRON_INGOT)); // schaltet die Handy-Rezepte frei
                NeoTestCompat.selectSlot(sp.getInventory(), 0);
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                ready = true;
            });
        }
        // warten, bis der Server alles aufgebaut hat
        if (ticks > 20 && !ready) {
            ticks = 20;
            return;
        }
        if (ticks == 25) NeoTestCompat.selectSlot(mc.player.getInventory(), 0);
        if (ticks == 30) teleport(server, uuid, Vec3.atBottomCenterOf(tripod).add(0.7, 0, 2.2), tripod, 1.3);

        // ---- Hand + Hotbar + Stativ
        if (ticks == 70) grab(mc, "farben_hand");
        if (ticks == 72) {
            NeoTestCompat.hideHud(mc, true);
            teleport(server, uuid, Vec3.atBottomCenterOf(tripod).add(0.35, 0.1, 1.15), tripod, 1.35);
        }
        if (ticks == 100) grab(mc, "farben_stativ");
        // ---- von aussen
        if (ticks == 102) {
            // vom Stativ weg schauen: die Kamera steht dann vor dem Spieler, das Stativ dahinter
            teleport(server, uuid, Vec3.atBottomCenterOf(tripod).add(1.0, 0, 2.2), tripod.offset(1, 0, 12), 1.0);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (ticks == 130) grab(mc, "farben_aussen");

        // ---- Kreativ-Reiter
        if (ticks == 132) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            NeoTestCompat.hideHud(mc, false);
            CreativeModeInventoryScreen screen = new CreativeModeInventoryScreen(mc.player,
                    mc.player.connection.enabledFeatures(), mc.options.operatorItemsTab().get());
            mc.setScreen(screen);
            try {
                CreativeModeTab tab = Blockphone.TAB.get();
//? if <26.4 {
                var pagesField = CreativeModeInventoryScreen.class.getDeclaredField("pages");
                pagesField.setAccessible(true);
                @SuppressWarnings("unchecked")
                List<CreativeTabsScreenPage> pages = (List<CreativeTabsScreenPage>) pagesField.get(screen);
                for (CreativeTabsScreenPage page : pages) {
                    if (page.getVisibleTabs().contains(tab)) screen.setCurrentPage(page);
                }
//?}
                var select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
                select.setAccessible(true);
                select.invoke(screen, tab);
                check("Kreativ-Reiter: 18 Sachen (Handy, 16 Farben, Stativ)", tab.getDisplayItems().size() == 18);
            } catch (Exception e) {
                LOG.warn("Blockphone Farben-Test: Reiter nicht gewaehlt", e);
                check("Kreativ-Reiter: auswaehlbar", false);
            }
        }
        // Maus auf das rote Handy (zweites Feld), damit die Zusatzzeile mit der Farbe zu sehen ist
//? if >=26.4 {
/*        if (ticks == 136 && mc.screen instanceof AbstractContainerScreen<?> s) hover(mc, s.getLeftPos() + 9 + 18 + 8, s.getTopPos() + 18 + 8);
*///?} else {
        if (ticks == 136 && mc.screen instanceof AbstractContainerScreen<?> s) hover(mc, s.getGuiLeft() + 9 + 18 + 8, s.getGuiTop() + 18 + 8);
//?}
        if (ticks == 160) grab(mc, "farben_creative");

        // ---- Rezept in der Werkbank
        if (ticks == 162) {
            mc.setScreen(null);
            onServer(server, uuid, sp -> {
                ServerLevel level = sp.serverLevel();
                level.setBlock(table, net.minecraft.world.level.block.Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
                sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new CraftingMenu(id, inv,
                        ContainerLevelAccess.create(level, table)), Component.translatable("container.crafting")));
                if (sp.containerMenu instanceof CraftingMenu menu) {
//? if >=26.4 {
/*                    menu.getSlot(2).set(new ItemStack(Items.DYE.red()));
*///?} else {
                    menu.getSlot(2).set(new ItemStack(Items.RED_DYE));
//?}
                    menu.getSlot(4).set(new ItemStack(Items.IRON_INGOT));
                    menu.getSlot(5).set(new ItemStack(Items.GLASS_PANE));
                    menu.getSlot(6).set(new ItemStack(Items.IRON_INGOT));
                    menu.getSlot(8).set(new ItemStack(Items.REDSTONE));
                    menu.broadcastChanges();
                    ItemStack result = menu.getSlot(0).getItem();
                    check("Rezept: roter Farbstoff ergibt rotes Handy",
                            result.is(Blockphone.PHONE.get()) && PhoneColor.get(result) == DyeColor.RED);
                    check("Rezeptbuch: Handy-Rezepte freigeschaltet (Eisen im Inventar)", sp.getRecipeBook().contains(
//? if >=26.4 {
/*                            net.minecraft.resources.ResourceKey.create(Registries.RECIPE, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "phone_red"))));
*///?} else {
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "phone_red")));
//?}
                } else {
                    check("Rezept: Werkbank offen", false);
                }
            });
        }
//? if >=26.4 {
/*        if (ticks == 172 && mc.screen instanceof AbstractContainerScreen<?> s) hover(mc, s.getLeftPos() + 124 + 8, s.getTopPos() + 35 + 8);
*///?} else {
        if (ticks == 172 && mc.screen instanceof AbstractContainerScreen<?> s) hover(mc, s.getGuiLeft() + 124 + 8, s.getGuiTop() + 35 + 8);
//?}
        if (ticks == 195) grab(mc, "farben_rezept");

        if (ticks == 200) {
            writeResults(mc);
            mc.stop();
        }
    }

    /** Mauszeiger auf eine Stelle der Oberflaeche setzen (fuer den Tooltip). */
    private static void hover(Minecraft mc, double guiX, double guiY) {
        double scale = mc.getWindow().getGuiScale();
        try {
            var x = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
            var y = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
            x.setAccessible(true);
            y.setAccessible(true);
            x.setDouble(mc.mouseHandler, guiX * scale);
            y.setDouble(mc.mouseHandler, guiY * scale);
        } catch (Exception e) {
            LOG.warn("Blockphone Farben-Test: Maus nicht gesetzt", e);
        }
    }

    private static void check(String what, boolean ok) {
        String line = (ok ? "OK    " : "FEHLER") + "  " + what;
        synchronized (RESULTS) {
            RESULTS.add(line);
        }
        LOG.info("FARBENTEST {}", line);
    }

    private static void writeResults(Minecraft mc) {
        try {
            List<String> lines;
            synchronized (RESULTS) {
                lines = new ArrayList<>(RESULTS);
            }
            Files.write(mc.gameDirectory.toPath().resolve("farben-test.txt"), lines, StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOG.warn("Blockphone Farben-Test: Ergebnis nicht geschrieben", e);
        }
    }

    private static void openWorld(Minecraft mc) {
        Path dir = mc.gameDirectory.toPath().resolve("saves").resolve(WORLD);
        try {
            if (Files.exists(dir)) {
                try (var walk = Files.walk(dir)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
        } catch (Exception e) {
            LOG.warn("Blockphone Farben-Test: alte Welt nicht geloescht", e);
        }
//? if >=26.4 {
/*        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
*///?} else {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                rules, WorldDataConfiguration.DEFAULT);
//?}
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261216L, false, false),
//? if >=26.4 {
/*                ra -> ra.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
*///?} else {
                ra -> ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
//?}
                mc.screen);
    }

    private static void teleport(IntegratedServer server, UUID uuid, Vec3 at, BlockPos lookAt, double lookY) {
        onServer(server, uuid, sp -> {
            Vec3 target = Vec3.atBottomCenterOf(lookAt).add(0, lookY, 0);
            Vec3 d = target.subtract(at.add(0, sp.getEyeHeight(), 0));
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float pitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
            sp.connection.teleport(at.x, at.y, at.z, yaw, pitch);
        });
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
