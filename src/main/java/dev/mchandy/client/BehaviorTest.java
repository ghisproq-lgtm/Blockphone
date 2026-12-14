package dev.mchandy.client;

import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import dev.mchandy.MCHandyConfig;
import dev.mchandy.api.client.GameClock;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Nur fuer das Testfenster (gradlew runClientTestBehavior): prueft das Verhalten des Handys
 * (Nebenhand, Minecraft-Uhrzeit, Handy bleibt beim Tod) und schreibt das Ergebnis nach
 * run-test/handy-verhalten-test.txt, dann beendet sich das Spiel.
 */
final class BehaviorTest {
    private BehaviorTest() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final List<String> RESULTS = new ArrayList<>();
    private static int ticks;
    private static Vec3 deathPos;

    static void tick(Minecraft mc) {
        ticks++;
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) return;
        UUID uuid = mc.player.getUUID();

        if (ticks == 40) {
            cmd(server, "gamemode survival @a");
            cmd(server, "difficulty easy");
            cmd(server, "gamerule doImmediateRespawn true");
            cmd(server, "gamerule keepInventory false");
            cmd(server, "gamerule doDaylightCycle true");
            cmd(server, "time set 1000");
            // Hotbar-Platz 0 auf dem Client waehlen (der Client sagt es dem Server)
            mc.player.getInventory().selected = 0;
            onServer(server, uuid, sp -> {
                sp.getInventory().clearContent();
                sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(MCHandy.PHONE.get()));
            });
        }
        // 1. Nebenhand: Rechtsklick oeffnet nicht
        if (ticks == 70) KeyMapping.click(mc.options.keyUse.getKey());
        if (ticks == 80) {
            check("Nebenhand: Rechtsklick oeffnet das Handy nicht", mc.player.getOffhandItem().is(MCHandy.PHONE.get()) && mc.screen == null);
        }
        // Essen mit Brot in der Haupthand, Handy in der Nebenhand
        if (ticks == 85) {
            onServer(server, uuid, sp -> {
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 4));
                sp.getFoodData().setFoodLevel(5);
            });
        }
        if (ticks == 95) mc.options.keyUse.setDown(true);
        if (ticks == 145) mc.options.keyUse.setDown(false);
        if (ticks == 150) {
            int food = mc.player.getFoodData().getFoodLevel();
            check("Nebenhand: Essen mit der Haupthand geht (Hunger 5 -> " + food + ")", food > 5 && mc.screen == null);
        }
        // Haupthand: Rechtsklick oeffnet weiter
        if (ticks == 155) {
            onServer(server, uuid, sp -> {
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MCHandy.PHONE.get()));
                sp.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            });
        }
        if (ticks == 165) KeyMapping.click(mc.options.keyUse.getKey());
        if (ticks == 175) check("Haupthand: Rechtsklick oeffnet das Handy", mc.screen instanceof PhoneScreen);
        // 2. Minecraft-Uhrzeit (time set 1000 = 07:00, gut 6 Sekunden spaeter)
        if (ticks == 180) {
            long t = mc.level.getDayTime();
            String shown = GameClock.hhmm();
            check("Uhrzeit: Welt-Tick " + t + " -> " + shown + " (" + GameClock.dayAndTime(t) + ")",
                    shown.startsWith("07:") && GameClock.hhmm(0).equals("06:00") && GameClock.hhmm(18000).equals("00:00")
                            && GameClock.hhmm(6000).equals("12:00") && GameClock.day(17999) == 1 && GameClock.day(18000) == 2);
            grab(mc, "verhalten_uhr");
        }
        // Taste P mit Handy in der Nebenhand
        if (ticks == 190) {
            mc.setScreen(null);
            onServer(server, uuid, sp -> {
                sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(MCHandy.PHONE.get()));
            });
        }
        if (ticks == 200) KeyMapping.click(MCHandyClient.OPEN_PHONE.getKey());
        if (ticks == 210) {
            check("Nebenhand: Taste P oeffnet das Handy", mc.screen instanceof PhoneScreen);
            grab(mc, "verhalten_nebenhand_p");
        }
        if (ticks == 220) mc.setScreen(null);

        // 3. Tod ohne keepInventory
        if (ticks == 230) die(server, uuid, false);
        if (ticks == 290) checkAfterDeath(server, uuid, "Tod ohne keepInventory", 2, 0, true);
        // Tod mit keepInventory
        if (ticks == 300) die(server, uuid, true);
        if (ticks == 360) checkAfterDeath(server, uuid, "Tod mit keepInventory", 2, 0, false);
        // Zurueck aus dem End (kein Tod): nichts doppelt
        if (ticks == 370) {
            cmd(server, "gamerule keepInventory false");
            onServer(server, uuid, sp -> {
                setup(sp);
                server.getPlayerList().respawn(sp, true, Entity.RemovalReason.CHANGED_DIMENSION);
            });
        }
        if (ticks == 420) checkAfterDeath(server, uuid, "Zurueck aus dem End", 2, 0, false);
        // Option ausgeschaltet: Handy faellt wie alles andere
        if (ticks == 430) {
            MCHandyConfig.KEEP_PHONE_ON_DEATH.set(false);
            die(server, uuid, false);
        }
        if (ticks == 490) {
            checkAfterDeath(server, uuid, "Option aus", 0, 2, true);
            MCHandyConfig.KEEP_PHONE_ON_DEATH.set(true);
        }
        if (ticks == 500) {
            boolean ok = RESULTS.stream().allMatch(r -> r.startsWith("OK"));
            RESULTS.add(ok ? "ALLES OK" : "FEHLER");
            try {
                Files.write(mc.gameDirectory.toPath().resolve("handy-verhalten-test.txt"), RESULTS, StandardCharsets.UTF_8);
            } catch (Exception e) {
                LOG.warn("MC-Handy: Testergebnis nicht gespeichert", e);
            }
        }
        if (ticks == 510) mc.stop();
    }

    /** Handy in Platz 4 und Nebenhand, Erde in Platz 0. */
    private static void setup(ServerPlayer sp) {
        Inventory inv = sp.getInventory();
        inv.clearContent();
        inv.setItem(0, new ItemStack(Items.DIRT, 16));
        inv.setItem(4, new ItemStack(MCHandy.PHONE.get()));
        inv.setItem(Inventory.SLOT_OFFHAND, new ItemStack(MCHandy.PHONE.get()));
    }

    private static void die(IntegratedServer server, UUID uuid, boolean keepInventory) {
        cmd(server, "gamerule keepInventory " + keepInventory);
        cmd(server, "kill @e[type=item]");
        onServer(server, uuid, sp -> {
            setup(sp);
            deathPos = sp.position();
            sp.kill();
        });
    }

    private static void checkAfterDeath(IntegratedServer server, UUID uuid, String name, int phonesInInv, int phonesOnGround, boolean dirtDropped) {
        onServer(server, uuid, sp -> {
            Inventory inv = sp.getInventory();
            int phones = 0;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (inv.getItem(i).is(MCHandy.PHONE.get())) phones++;
            }
            boolean sameSlots = phonesInInv == 0 || (inv.getItem(4).is(MCHandy.PHONE.get()) && inv.getItem(Inventory.SLOT_OFFHAND).is(MCHandy.PHONE.get()));
            int groundPhones = 0, groundDirt = 0;
            if (deathPos != null) {
                for (ItemEntity e : sp.serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(deathPos, deathPos).inflate(16))) {
                    if (e.getItem().is(MCHandy.PHONE.get())) groundPhones += e.getItem().getCount();
                    if (e.getItem().is(Items.DIRT)) groundDirt += e.getItem().getCount();
                }
            }
            boolean dirtOk = dirtDropped ? groundDirt > 0 : inv.getItem(0).is(Items.DIRT);
            check(name + ": Handys im Inventar " + phones + " (gleicher Platz: " + sameSlots + "), am Boden " + groundPhones
                            + ", Erde " + (dirtDropped ? "gefallen " + groundDirt : "behalten"),
                    phones == phonesInInv && groundPhones == phonesOnGround && sameSlots && dirtOk);
        });
    }

    private static void check(String what, boolean ok) {
        String line = (ok ? "OK     " : "FEHLER ") + what;
        synchronized (RESULTS) {
            RESULTS.add(line);
        }
        LOG.info("MC-Handy Verhaltenstest: {}", line);
    }

    private static void cmd(IntegratedServer server, String command) {
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }

    private static void onServer(IntegratedServer server, UUID uuid, java.util.function.Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) action.accept(sp);
        });
    }

    private static void grab(Minecraft mc, String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "handyshot-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }
}
