package dev.blockphone.client;

import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.net.Payloads.CallRequest;
import dev.blockphone.net.Payloads.SendMessage;
import dev.blockphone.server.call.CallManager;
import dev.blockphone.server.MessageManager;
import dev.blockphone.server.call.MissedCalls;
import dev.blockphone.server.PhoneAdvancements;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Nur fuer das Testfenster (gradlew runClientTestProgress, -Dblockphone.progresstest=true): legt die
 * flache Welt "ProgressTest" neu an und prueft die Fortschritte (Tab "Blockphone") und die
 * verpassten Anrufe fuer offline Spieler. Ergebnis in run-test-progress/fortschritte-test.txt,
 * Bilder in run-test-progress/screenshots/, dann beendet sich das Spiel.
 */
public final class ProgressTest {
    private ProgressTest() {}

    static final boolean ENABLED = Boolean.getBoolean("blockphone.progresstest");
    private static final Logger LOG = LogUtils.getLogger();
    private static final String WORLD = "ProgressTest";
    private static final List<String> RESULTS = new ArrayList<>();

    /** Ausgedachte Spieler: Alex war schon auf dem Server (Spielerdatei), Steve ruft an, Nobody gibt es nicht. */
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000a1e5");
    private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000057e5");
    private static final UUID NOBODY = UUID.fromString("00000000-0000-0000-0000-0000000000b0");

    private static int menuTicks, ticks;
    private static boolean started;

    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            if (ENABLED) tick(Minecraft.getInstance());
        }
    }

    static void tick(Minecraft mc) {
        AutoShot.resizeOnce(mc);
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
        UUID me = mc.player.getUUID();

        // ---- Aufbau: Handy ins Inventar (loest die Wurzel "Blockphone" ueber inventory_changed aus)
        if (ticks == 20) {
            mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            cmd(server, "gamemode survival @a");
            cmd(server, "time set 6000");
            onServer(server, me, sp -> {
                sp.getInventory().clearContent();
                sp.getInventory().setItem(0, new ItemStack(Blockphone.PHONE.get()));
            });
        }

        if (ticks == 40) {
            onServer(server, me, sp -> {
                check("Wurzel: Handy bekommen", done(sp, "root"));
                check("Noch kein erster Anruf", !done(sp, PhoneAdvancements.FIRST_CALL));

                // Alex war schon einmal hier (Spielerdatei), ist aber offline
                try {
                    Path dat = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(ALEX + ".dat");
                    Files.createDirectories(dat.getParent());
                    if (!Files.exists(dat)) Files.write(dat, new byte[0]);
                } catch (Exception e) {
                    LOG.warn("Blockphone Fortschritte-Test: Spielerdatei nicht angelegt", e);
                }

                // ---- verpasste Anrufe: echter Weg ueber CallManager.onRequest
                CallManager.onRequest(sp, new CallRequest(ALEX));
                check("Anruf an offline Alex gemerkt (1)", MissedCalls.debugCount(server, ALEX, me) == 1);
                CallManager.onRequest(sp, new CallRequest(ALEX));
                check("Gleich nochmal: Spam-Sperre, bleibt 1", MissedCalls.debugCount(server, ALEX, me) == 1);
                CallManager.onRequest(sp, new CallRequest(NOBODY));
                check("Unbekannter Spieler: nichts gemerkt", MissedCalls.debugCount(server, NOBODY, me) == 0);
                CallManager.onRequest(sp, new CallRequest(me));
                check("Sich selbst anrufen: nichts gemerkt", MissedCalls.debugCount(server, me, me) == 0);

                // ---- Fortschritt ueber den echten Weg: Nachricht an offline Alex (wird aufgehoben)
                MessageManager.onSend(sp, new SendMessage(ALEX, "hi"));
                check("Fortschritt Neue Nachricht", done(sp, PhoneAdvancements.SEND_MESSAGE));
                check("Foto noch nicht", !done(sp, PhoneAdvancements.SEND_PHOTO));
                // ein paar weitere fuer das Bild
                PhoneAdvancements.award(sp, PhoneAdvancements.FIRST_CALL);
                PhoneAdvancements.award(sp, PhoneAdvancements.TRIPOD);
                check("Vergeben: erster Videoanruf, Stativ", done(sp, PhoneAdvancements.FIRST_CALL) && done(sp, PhoneAdvancements.TRIPOD));
                PhoneAdvancements.award(sp, PhoneAdvancements.TRIPOD); // zweimal: kein Fehler

                // ---- verpasste Anrufe fuer den Testspieler (als ob er offline war): Steve 2x, Alex 1x, dann "einloggen"
                MissedCalls.debugAdd(server, me, STEVE, "Steve");
                MissedCalls.debugAdd(server, me, STEVE, "Steve");
                MissedCalls.debugAdd(server, me, ALEX, "Alex");
                check("Fuer den Testspieler gemerkt: Steve 2, Alex 1",
                        MissedCalls.debugCount(server, me, STEVE) == 2 && MissedCalls.debugCount(server, me, ALEX) == 1);
                check("Datei geschrieben", Files.exists(server.getWorldPath(LevelResource.ROOT).resolve("blockphone/missed_calls.json")));
                MissedCalls.deliver(sp); // das macht der Server beim Einloggen
                check("Nach dem Zustellen vergessen", MissedCalls.debugCount(server, me, STEVE) == 0);
            });
        }

        if (ticks == 60) {
            var list = PhoneNotifications.latest(5);
            boolean steve = list.stream().anyMatch(e -> e.type() == PhoneNotifications.Type.CALL && e.title().equals("Steve")
                    && e.text().contains("2"));
            boolean alex = list.stream().anyMatch(e -> e.type() == PhoneNotifications.Type.CALL && e.title().equals("Alex")
                    && e.text().isEmpty());
            check("Mitteilung: Steve mit 2 verpassten Anrufen", steve);
            check("Mitteilung: Alex mit einem verpassten Anruf", alex);
        }
        // erst warten, bis die Anrufanzeige vom Testanruf und die Fortschritt-Meldungen weg sind
        if (ticks == 260) mc.setScreen(new PhoneScreen()); // Sperrbildschirm mit den Mitteilungen
        if (ticks == 290) grab(mc, "verpasste_anrufe");

        if (ticks == 300) {
            mc.setScreen(null);
            var adv = mc.player.connection.getAdvancements();
            AdvancementsScreen screen = new AdvancementsScreen(adv);
            mc.setScreen(screen);
            AdvancementHolder root = adv.get(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "blockphone/root"));
            check("Client kennt den Tab Blockphone", root != null);
            if (root != null) adv.setSelectedTab(root, true);
        }
        if (ticks == 330) grab(mc, "fortschritte");

        if (ticks == 340) {
            try {
                Files.write(mc.gameDirectory.toPath().resolve("fortschritte-test.txt"), RESULTS, StandardCharsets.UTF_8);
            } catch (Exception e) {
                LOG.warn("Blockphone: Testergebnis nicht gespeichert", e);
            }
        }
        if (ticks == 350) mc.stop();
    }

    // ------------------------------------------------------------ Hilfen

    /** Jedes Mal frisch (flache Welt), damit der Test immer gleich ablaeuft. */
    private static void openWorld(Minecraft mc) {
        Path dir = mc.gameDirectory.toPath().resolve("saves").resolve(WORLD);
        try {
            if (Files.exists(dir)) {
                try (var walk = Files.walk(dir)) {
                    walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
        } catch (Exception e) {
            LOG.warn("Blockphone Fortschritte-Test: alte Welt nicht geloescht", e);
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
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261216L, false, false),
//? if >=26.4 {
/*                ra -> ra.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
*///?} else {
                ra -> ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
//?}
                mc.screen);
    }

    private static boolean done(ServerPlayer sp, String name) {
        AdvancementHolder h = sp.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "blockphone/" + name));
        return h != null && sp.getAdvancements().getOrStartProgress(h).isDone();
    }

    private static void check(String what, boolean ok) {
        String line = (ok ? "OK     " : "FEHLER ") + what;
        synchronized (RESULTS) {
            RESULTS.add(line);
        }
        LOG.info("Blockphone Fortschritte-Test: {}", line);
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
