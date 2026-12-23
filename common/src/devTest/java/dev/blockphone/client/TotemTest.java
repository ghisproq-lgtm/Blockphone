package dev.blockphone.client;

import dev.blockphone.Blockphone;
import dev.blockphone.BlockphoneConfig;
import dev.blockphone.PhoneTotem;
import dev.blockphone.api.client.PhoneApps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Nur fuer das Testfenster (gradlew runClientTestTotem, -Dblockphone.totemtest=true):
 * legt die Welt "TotemTest" (Ueberleben) an, setzt ueber die Totem-App ein Totem ein und nimmt es heraus,
 * prueft die Rettung mit dem Handy in der Nebenhand und die Gegenproben (Haupthand, echtes Totem,
 * Option aus, /kill). Bilder nach run-test-totem/screenshots/, Ergebnis in run-test-totem/totem-test.txt.
 */
final class TotemTest {
    static final boolean ENABLED = Boolean.getBoolean("blockphone.totemtest");
    private static final Logger LOG = LoggerFactory.getLogger("TotemTest");
    private static final String WORLD = "TotemTest";
    private static final List<String> RESULTS = new ArrayList<>();
    private static int menuTicks, ticks;
    private static boolean started, sized;
    private static volatile int deathsBefore;

    private TotemTest() {}

    static void tick(Minecraft mc) {
        if (!sized) {
            sized = true;
            mc.options.pauseOnLostFocus = false; // sonst pausiert die Welt, wenn das Fenster nicht vorne ist
            String[] wh = System.getProperty("blockphone.totemtest.size", "1280x960").split("x");
            try {
//? if >=26.4 {
/*                mc.getWindow().setWindowed(Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
*///?} else {
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
//?}
            } catch (RuntimeException ignored) {
            }
        }
        if (mc.level == null || mc.player == null) {
            if (!started && ++menuTicks > 40 && mc.getOverlay() == null) {
                started = true;
                openWorld(mc);
            }
            return;
        }
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) return;
        if (mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) mc.setScreen(null);
        ticks++;
        UUID uuid = mc.player.getUUID();

        if (ticks == 20) {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            cmd(server, "gamemode survival @a");
            cmd(server, "gamerule doImmediateRespawn true");
            cmd(server, "gamerule keepInventory false");
            cmd(server, "time set 6000");
//? if >=26.4 {
/*            mc.player.getInventory().setSelectedSlot(0);
*///?} else {
            mc.player.getInventory().selected = 0;
//?}
            onServer(server, uuid, sp -> {
//? if >=26.4 {
/*                server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
                server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
*///?}
                Inventory inv = sp.getInventory();
                inv.clearContent();
                inv.setItem(0, new ItemStack(Blockphone.PHONE.get()));
                inv.setItem(3, new ItemStack(Items.TOTEM_OF_UNDYING));
                inv.setItem(4, new ItemStack(Items.TOTEM_OF_UNDYING));
                sp.setHealth(sp.getMaxHealth());
            });
        }

        // ---------------- App: einsetzen und herausnehmen
        if (ticks == 40) check(PhoneApps.open(TotemApp.ID), "Totem-App oeffnet sich");
        if (ticks == 70) {
            check(TotemApp.open != null && !PhoneTotem.hasTotem(mc.player.getMainHandItem()), "Anfang: kein Totem im Handy");
            grab(mc, "app_leer");
        }
        if (ticks == 75) check(TotemApp.open != null && TotemApp.open.debugPress(), "Knopf 'Totem einsetzen' gedrueckt");
        if (ticks == 95) {
            ItemStack phone = mc.player.getMainHandItem();
            check(PhoneTotem.hasTotem(phone) && totems(mc.player.getInventory()) == 1,
                    "Eingesetzt: Totem im Handy, eins weniger im Inventar (" + totems(mc.player.getInventory()) + ")");
            grab(mc, "app_drin_haupthand");
        }
        // zu oft: zweiter Wunsch im naechsten Tick wird ignoriert
        if (ticks == 100) TotemApp.send(false);
        if (ticks == 101) TotemApp.send(true);
        if (ticks == 120) {
            check(!PhoneTotem.hasTotem(mc.player.getMainHandItem()) && totems(mc.player.getInventory()) == 2,
                    "Herausgenommen, zweiter Wunsch sofort danach ignoriert (Totems im Inventar: " + totems(mc.player.getInventory()) + ")");
        }
        // Server glaubt dem Client nicht: ohne Totem im Inventar passiert nichts
        if (ticks == 122) onServer(server, uuid, sp -> {
            Inventory inv = sp.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) inv.setItem(i, ItemStack.EMPTY);
        });
        if (ticks == 135) TotemApp.send(true);
        if (ticks == 150) {
            check(!PhoneTotem.hasTotem(mc.player.getMainHandItem()), "Ohne Totem im Inventar: nichts eingesetzt");
            grab(mc, "app_kein_totem_im_inventar");
            onServer(server, uuid, sp -> {
                sp.getInventory().setItem(3, new ItemStack(Items.TOTEM_OF_UNDYING));
                sp.getInventory().setItem(4, new ItemStack(Items.TOTEM_OF_UNDYING));
            });
        }
        if (ticks == 160) check(TotemApp.open != null && TotemApp.open.debugPress(), "Wieder eingesetzt");
        // Handy in die Nebenhand
        if (ticks == 180) {
            check(PhoneTotem.hasTotem(mc.player.getMainHandItem()), "Totem im Handy");
            onServer(server, uuid, sp -> {
                ItemStack phone = sp.getMainHandItem().copy();
                sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                sp.setItemInHand(InteractionHand.OFF_HAND, phone);
            });
        }
        if (ticks == 195) {
            check(PhoneTotem.hasTotem(mc.player.getOffhandItem()), "Handy mit Totem in der Nebenhand");
            grab(mc, "app_drin_nebenhand");
            List<Component> lines = mc.player.getOffhandItem().getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
            String want = Component.translatable("tooltip.blockphone.totem_inside").getString();
            check(lines.stream().anyMatch(l -> l.getString().equals(want)), "Tooltip: '" + want + "'");
        }
        if (ticks == 200) mc.setScreen(null);

        // ---------------- 1. Nebenhand: toedlicher Schaden, Spieler ueberlebt
        if (ticks == 210) prepare(server, uuid, InteractionHand.OFF_HAND, false);
        if (ticks == 212) cmd(server, "damage " + mc.player.getGameProfile().getName() + " 100 minecraft:fall");
        if (ticks == 217) grab(mc, "gerettet");
        if (ticks == 225) onServer(server, uuid, sp -> check(sp.isAlive() && sp.getHealth() > 0
                        && sp.hasEffect(MobEffects.REGENERATION) && sp.hasEffect(MobEffects.FIRE_RESISTANCE)
                        && deaths(sp) == deathsBefore && sp.getOffhandItem().is(Blockphone.PHONE.get())
                        && !PhoneTotem.hasTotem(sp.getOffhandItem()),
                "Nebenhand: 100 Fallschaden ueberlebt (Gesundheit " + sp.getHealth() + ", Effekte da), Totem verbraucht"));
        if (ticks == 240) grab(mc, "gerettet_danach");

        // ---------------- 2. Gegenprobe Haupthand: stirbt, Totem bleibt im Handy
        if (ticks == 270) prepare(server, uuid, InteractionHand.MAIN_HAND, false);
        if (ticks == 272) cmd(server, "damage " + mc.player.getGameProfile().getName() + " 100 minecraft:fall");
        if (ticks == 310) onServer(server, uuid, sp -> check(deaths(sp) == deathsBefore + 1 && PhoneTotem.hasTotem(findPhone(sp)),
                "Haupthand: gestorben, Totem noch im Handy (Handy nach dem Tod behalten)"));

        // ---------------- 3. Echtes Totem in der Haupthand hat Vorrang
        if (ticks == 330) prepare(server, uuid, InteractionHand.OFF_HAND, true);
        // nach dem Tod in Test 2 ist man nach dem Respawn 60 Ticks unverwundbar, deshalb erst spaeter Schaden
        if (ticks == 350) cmd(server, "damage " + mc.player.getGameProfile().getName() + " 100 minecraft:fall");
        if (ticks == 376) onServer(server, uuid, sp -> check(sp.isAlive() && deaths(sp) == deathsBefore
                        && sp.getMainHandItem().isEmpty() && PhoneTotem.hasTotem(sp.getOffhandItem()),
                "Echtes Totem in der Hand: dieses verbraucht, Handy-Totem bleibt"));

        // ---------------- 4. Option aus: stirbt
        if (ticks == 380) {
            BlockphoneConfig.TOTEM_IN_PHONE.set(false);
            prepare(server, uuid, InteractionHand.OFF_HAND, false);
        }
        if (ticks == 382) cmd(server, "damage " + mc.player.getGameProfile().getName() + " 100 minecraft:fall");
        if (ticks == 420) {
            onServer(server, uuid, sp -> check(deaths(sp) == deathsBefore + 1 && PhoneTotem.hasTotem(findPhone(sp)),
                    "Option totemInPhone=false: gestorben, Totem bleibt im Handy"));
            BlockphoneConfig.TOTEM_IN_PHONE.set(true);
        }

        // ---------------- 5. /kill geht durch (wie beim echten Totem)
        if (ticks == 440) prepare(server, uuid, InteractionHand.OFF_HAND, false);
        if (ticks == 442) cmd(server, "kill @a");
        if (ticks == 480) onServer(server, uuid, sp -> check(deaths(sp) == deathsBefore + 1 && PhoneTotem.hasTotem(findPhone(sp)),
                "/kill: gestorben, Totem bleibt im Handy"));

        if (ticks == 500) {
            boolean ok;
            synchronized (RESULTS) {
                ok = RESULTS.stream().allMatch(r -> r.startsWith("OK"));
                RESULTS.add(ok ? "ALLES OK" : "FEHLER");
                try {
                    Files.write(mc.gameDirectory.toPath().resolve("totem-test.txt"), RESULTS, StandardCharsets.UTF_8);
                } catch (Exception e) {
                    LOG.warn("Blockphone: Testergebnis nicht gespeichert", e);
                }
            }
            LOG.info("TOTEMTEST {}", ok ? "ALLES OK" : "FEHLER");
        }
        if (ticks == 510) mc.stop();
    }

    /** Volle Gesundheit, keine Effekte, Handy mit Totem in der Hand, optional echtes Totem in der Haupthand. */
    private static void prepare(IntegratedServer server, UUID uuid, InteractionHand phoneHand, boolean realTotem) {
        onServer(server, uuid, sp -> {
            sp.removeAllEffects();
            sp.setHealth(sp.getMaxHealth());
//? if >=26.4 {
/*            sp.setInvulnerableTime(0);
            Inventory inv = sp.getInventory();
            inv.clearContent();
            inv.setSelectedSlot(0);
*///?} else {
            sp.invulnerableTime = 0;
            Inventory inv = sp.getInventory();
            inv.clearContent();
            inv.selected = 0;
//?}
            ItemStack phone = new ItemStack(Blockphone.PHONE.get());
            PhoneTotem.setTotem(phone, new ItemStack(Items.TOTEM_OF_UNDYING));
            sp.setItemInHand(phoneHand, phone);
            if (realTotem) sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            deathsBefore = deaths(sp);
        });
    }

    private static int deaths(ServerPlayer sp) {
        return sp.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS));
    }

    private static ItemStack findPhone(ServerPlayer sp) {
        return PhoneTotem.targetPhone(sp);
    }

    private static int totems(Inventory inv) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) n += inv.getItem(i).getCount();
        }
        return n;
    }

    private static void check(boolean ok, String what) {
        String line = (ok ? "OK     " : "FEHLER ") + what;
        synchronized (RESULTS) {
            RESULTS.add(line);
        }
        LOG.info("TOTEMTEST {}", line);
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

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(null));
            return;
        }
//? if >=26.4 {
/*        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
*///?} else {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true,
                rules, WorldDataConfiguration.DEFAULT);
//?}
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261216L, true, false),
                WorldPresets::createNormalWorldDimensions, mc.screen);
    }

    private static void grab(Minecraft mc, String name) {
        LOG.info("TOTEMTEST Bild {}", name);
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "totem-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }
}
