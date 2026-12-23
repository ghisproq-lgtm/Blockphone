package dev.blockphone.client.games;

import dev.blockphone.Blockphone;
import dev.blockphone.api.client.PhoneApps;
import dev.blockphone.net.GamesPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import dev.blockphone.net.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Nur fuer das Testfenster (gradlew runClientTestGames, -Dblockphone.gamestest=true):
 * legt die Welt "GamesTest" an, spielt jedes Spiel kurz an (echte Tastendruecke ueber Minecraft),
 * macht Testbilder nach run-test-games/screenshots/, schreibt run-test-games/spiele-test.txt und beendet das Spiel.
 */
final class GamesTest {
    static final boolean ENABLED = Boolean.getBoolean("blockphone.gamestest");
    private static final String WORLD = "GamesTest";
    private static int menuTicks, ticks;
    private static boolean started, sized;
    private static final List<String> results = new ArrayList<>();
    private static Vec3 before;
    private static int pausedTicks;

    private GamesTest() {}

    static void tick(Minecraft mc) {
        if (!sized) {
            sized = true;
            String[] wh = System.getProperty("blockphone.gamestest.size", "1280x960").split("x");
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
        ticks++;
        var server = mc.getSingleplayerServer();
        GamesApp app = GamesApp.open;
        Game game = GamesApp.debugGame();

        if (ticks == 20 && server != null) {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE); // keine Tipps oben rechts
            UUID uuid = mc.player.getUUID();
            server.execute(() -> {
//? if >=26.4 {
/*                server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
*///?}
                ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
                if (sp != null) sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blockphone.PHONE.get()));
                // ausgedachte Mitspieler fuer die Bestenliste (immer dieselben, damit der Test gleich bleibt)
                String[] names = {"Alex_baut", "Steve42", "Creepy", "Bergbau_Bob", "Redstoner", "Lisa_MC", "Kupferkopf", "Nachtfalke", "Dorfi"};
                for (int i = 0; i < names.length; i++) {
                    UUID id = UUID.nameUUIDFromBytes(("games-test-" + i).getBytes(StandardCharsets.UTF_8));
                    dev.blockphone.server.GamesManager.debugAddEntry(server, 0, id, names[i], 4000 - i * 410);
                    dev.blockphone.server.GamesManager.debugAddEntry(server, 1, id, names[i], 310 - i * 30);
                    dev.blockphone.server.GamesManager.debugAddEntry(server, 2, id, names[i], 900 - i * 95);
                }
            });
        }
        if (ticks == 60) check(PhoneApps.open(GamesApp.ID), "Spiele-App oeffnet sich");
        if (ticks == 100) grab(mc, "spiele_menu");

        // ---------------- Blocksturz
        if (ticks == 105 && app != null) app.play(GameKind.FALLING);
        if (ticks == 125) grab(mc, "blocksturz_bereit");
        if (ticks == 130) press(mc, GLFW.GLFW_KEY_ENTER);
        if (ticks == 132) check(game != null && game.state == Game.State.RUNNING, "Blocksturz startet mit Enter");
        if (ticks == 135) press(mc, GLFW.GLFW_KEY_A);
        if (ticks == 138) press(mc, GLFW.GLFW_KEY_UP);
        if (ticks == 141) press(mc, GLFW.GLFW_KEY_D);
        if (ticks == 150 && game instanceof FallingBlocks fb) fb.debugSetupTetrisChance();
        if (ticks == 160) grab(mc, "blocksturz_spiel");
        if (ticks == 165) press(mc, GLFW.GLFW_KEY_SPACE);
        if (ticks == 168) grab(mc, "blocksturz_reihen_blitzen");
        if (ticks == 185 && game instanceof FallingBlocks fb) {
            check(fb.lines == 4, "Blocksturz: 4 Reihen auf einmal geloescht (Reihen=" + fb.lines + ", Punkte=" + fb.score + ")");
        }
        // Steuertasten duerfen den Spieler nicht bewegen
        if (ticks == 190) {
            before = mc.player.position();
            hold(mc, GLFW.GLFW_KEY_W, true);
            hold(mc, GLFW.GLFW_KEY_SPACE, true);
        }
        if (ticks == 210) {
            check(!mc.options.keyUp.isDown() && !mc.options.keyJump.isDown(),
                    "W und Leertaste gedrueckt: Minecraft-Tasten Laufen/Springen bleiben aus");
        }
        if (ticks == 230) {
            hold(mc, GLFW.GLFW_KEY_W, false);
            hold(mc, GLFW.GLFW_KEY_SPACE, false);
            double moved = mc.player.position().distanceTo(before);
            check(moved < 0.05, String.format("Spieler bewegt sich beim Spielen nicht (%.3f Bloecke)", moved));
        }
        if (ticks == 240) press(mc, GLFW.GLFW_KEY_ESCAPE);
        if (ticks == 242) check(game != null && game.state == Game.State.PAUSED, "Esc = Pause");
        if (ticks == 255) grab(mc, "blocksturz_pause");
        if (ticks == 258) press(mc, GLFW.GLFW_KEY_ESCAPE);
        if (ticks == 260) check(game != null && game.state == Game.State.RUNNING, "Esc in der Pause = weiter");
        if (ticks == 262) mc.setScreen(null); // Handy zu
        if (ticks == 270 && game != null) {
            check(game.state == Game.State.PAUSED, "Handy zu = automatische Pause");
            pausedTicks = game.ticks;
        }
        if (ticks == 300 && game != null) check(game.ticks == pausedTicks, "Bei geschlossenem Handy laeuft keine Spiel-Logik");
        if (ticks == 305) PhoneApps.open(GamesApp.ID);
        if (ticks == 315) check(app != null && app.debugPage() == GamesApp.Page.PLAY && game != null
                && game.state == Game.State.PAUSED, "Wieder geoeffnet: Spiel wartet pausiert");
        if (ticks == 330) grab(mc, "blocksturz_wieder_offen");
        if (ticks == 335) press(mc, GLFW.GLFW_KEY_ESCAPE);
        if (ticks == 340 && game instanceof FallingBlocks fb) fb.debugTopOut();
        if (ticks == 342) check(game != null && game.state == Game.State.OVER, "Blocksturz: Feld voll = Game Over");
        if (ticks == 370) grab(mc, "blocksturz_vorbei");

        // ---------------- Creeper-Schlange
        if (ticks == 380 && app != null) {
            app.debugMenu();
            app.play(GameKind.SNAKE);
        }
        if (ticks == 395) grab(mc, "schlange_bereit");
        if (ticks == 400) press(mc, GLFW.GLFW_KEY_D);
        if (ticks == 402) check(game != null && game.kind == GameKind.SNAKE && game.state == Game.State.RUNNING,
                "Schlange startet mit einer Richtungstaste");
        if (ticks == 405 && game instanceof SnakeGame s) s.debugAppleAhead();
        if (ticks == 440 && game instanceof SnakeGame s) check(s.apples >= 1 && s.body.size() >= 4,
                "Schlange frisst einen Apfel und wird laenger (Laenge " + s.body.size() + ")");
        if (ticks == 441) grab(mc, "schlange_spiel");
        if (ticks == 420) press(mc, GLFW.GLFW_KEY_DOWN);
        if (ticks == 445 && game instanceof SnakeGame s) s.debugLong(14);
        if (ticks == 455) press(mc, GLFW.GLFW_KEY_A);
        if (ticks == 485) press(mc, GLFW.GLFW_KEY_W);
        if (ticks == 500) {
            check(game != null && game.state == Game.State.RUNNING, "Schlange lebt noch nach drei Kurven");
            grab(mc, "schlange_lang");
        }
        // weiter nach oben bis an die Wand
        if (ticks == 600 && game != null) check(game.state == Game.State.OVER, "Schlange: angestossen = Game Over");
        if (ticks == 602) grab(mc, "schlange_vorbei");

        // ---------------- Baufeld
        if (ticks == 610 && app != null) {
            app.debugMenu();
            app.play(GameKind.PUZZLE);
        }
        if (ticks == 615) grab(mc, "baufeld_bereit");
        if (ticks == 620) press(mc, GLFW.GLFW_KEY_ENTER);
        if (ticks == 622 && game instanceof BlockPuzzle p) p.debugSetup();
        if (ticks == 640 && game instanceof BlockPuzzle p && app != null) {
            int[] c = p.debugTrayCenter(0);
            app.mouseClicked(c[0], c[1], 0);
        }
        if (ticks == 645 && game instanceof BlockPuzzle p && app != null && p.dragging == 0) {
            int[] c = p.debugBoardPoint(0, 4, 7);
            app.mouseDragged(c[0], c[1], 0, 0, 0);
        }
        if (ticks == 650) grab(mc, "baufeld_ziehen");
        if (ticks == 655 && game instanceof BlockPuzzle p && app != null) {
            int[] c = p.debugBoardPoint(0, 4, 7);
            app.mouseReleased(c[0], c[1], 0);
        }
        if (ticks == 657) grab(mc, "baufeld_reihe_weg");
        if (ticks == 660 && game instanceof BlockPuzzle p) {
            boolean rowEmpty = true;
            for (int c = 0; c < BlockPuzzle.N; c++) rowEmpty &= p.board[7][c] < 0;
            check(p.placed == 1 && rowEmpty && p.score > 4, "Baufeld: Form per Maus gezogen, volle Reihe verschwindet (Punkte " + p.score + ")");
        }
        if (ticks == 665) grab(mc, "baufeld_spiel");
        if (ticks == 670 && game instanceof BlockPuzzle p) p.debugFillUp();
        if (ticks == 680) grab(mc, "baufeld_nichts_passt");
        if (ticks == 705 && game != null) check(game.state == Game.State.OVER, "Baufeld: keine Form passt = Game Over");
        if (ticks == 710) grab(mc, "baufeld_vorbei");

        // ---------------- Bestenliste
        if (ticks == 715 && app != null) app.debugShowBoard(GameKind.PUZZLE);
        if (ticks == 740) {
            var b = GameScores.board(GameKind.PUZZLE);
            check(b != null && b.rows().size() == GamesPayloads.TOP && b.myRank() > 0,
                    "Bestenliste vom Server kommt an (" + (b == null ? "nichts" : b.rows().size() + " Eintraege, Platz " + b.myRank()) + ")");
            grab(mc, "bestenliste_baufeld");
        }
        if (ticks == 745) {
            // erfundene Punktzahl: 999999 Punkte mit 3 Aepfeln in 2 Sekunden
            PacketDistributor.sendToServer(new GamesPayloads.Submit(GameKind.SNAKE.id(), 999_999, 3, 40));
        }
        if (ticks == 780) {
            var b = GameScores.board(GameKind.SNAKE);
            check(b != null && b.myBest() < 999_999, "Server lehnt unmoegliche Punktzahl ab (Rekord bleibt "
                    + (b == null ? "?" : b.myBest()) + ")");
            if (app != null) app.debugShowBoard(GameKind.SNAKE);
        }
        if (ticks == 800) grab(mc, "bestenliste_schlange");
        if (ticks == 805 && app != null) app.debugMenu();
        if (ticks == 825) grab(mc, "spiele_menu_rekorde");
        if (ticks == 830) check(GameScores.localBest(GameKind.FALLING) > 0 && GameScores.localBest(GameKind.PUZZLE) > 0,
                "Eigene Rekorde gespeichert (config/blockphone/games.json)");
        if (ticks == 840) {
            write(mc);
            mc.stop();
        }
    }

    private static void check(boolean ok, String what) {
        String line = (ok ? "OK      " : "FEHLER  ") + what;
        results.add(line);
        org.slf4j.LoggerFactory.getLogger("GamesTest").info("SPIELETEST {}", line);
    }

    private static void write(Minecraft mc) {
        long ok = results.stream().filter(s -> s.startsWith("OK")).count();
        List<String> out = new ArrayList<>(results);
        out.add("");
        out.add(ok + " von " + results.size() + " OK");
        try {
            Files.write(mc.gameDirectory.toPath().resolve("spiele-test.txt"), out, StandardCharsets.UTF_8);
        } catch (IOException e) {
            org.slf4j.LoggerFactory.getLogger("GamesTest").warn("Ergebnis nicht geschrieben", e);
        }
    }

    /** Taste kurz druecken, ueber denselben Weg wie eine echte Taste. */
    private static void press(Minecraft mc, int key) {
//? if >=26.4 {
/*        long w = mc.getWindow().handle();
        var ev = new net.minecraft.client.input.KeyEvent(key, 0, 0, false);
        mc.keyboardHandler.keyPress(w, GLFW.GLFW_PRESS, ev);
        mc.keyboardHandler.keyPress(w, GLFW.GLFW_RELEASE, ev);
*///?} else {
        long w = mc.getWindow().getWindow();
        int scan = GLFW.glfwGetKeyScancode(key);
        mc.keyboardHandler.keyPress(w, key, scan, GLFW.GLFW_PRESS, 0);
        mc.keyboardHandler.keyPress(w, key, scan, GLFW.GLFW_RELEASE, 0);
//?}
    }

    private static void hold(Minecraft mc, int key, boolean down) {
//? if >=26.4 {
/*        mc.keyboardHandler.keyPress(mc.getWindow().handle(),
                down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, new net.minecraft.client.input.KeyEvent(key, 0, 0, false));
*///?} else {
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, GLFW.glfwGetKeyScancode(key),
                down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, 0);
//?}
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(null));
            return;
        }
//? if >=26.4 {
/*        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
*///?} else {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                rules, WorldDataConfiguration.DEFAULT);
//?}
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261214L, true, false),
                WorldPresets::createNormalWorldDimensions, mc.screen);
    }

    private static void grab(Minecraft mc, String name) {
        org.slf4j.LoggerFactory.getLogger("GamesTest").info("SPIELETEST Bild {}", name);
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "spiele-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }
}
