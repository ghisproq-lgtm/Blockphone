package dev.blockphone.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;

import java.io.File;
import java.util.UUID;

/**
 * Misst, ob die Handy-Kamera die normale Ansicht stoert: Welt einfrieren, Spieler stillhalten und jedes fertige
 * Bild mit dem vorigen vergleichen. Ohne Kamera muss die Abweichung dieselbe sein wie mit Kamera.
 * Start mit -Dblockphone.test.flicker=true, Ergebnis im Log (FLICKER) und in flicker/*.png.
 */
final class FlickerTest {
    static final boolean ENABLED = Boolean.getBoolean("blockphone.test.flicker");
    private static final Logger LOG = LogUtils.getLogger();
    private static final int WARMUP = Integer.getInteger("blockphone.test.flicker.warmup", 400);
    private static final int LENGTH = 160;
    /** Unter der Erde messen: heller Raum, Tunnel und ein Schacht zum Himmel. Schwarz gehoert dort nirgends hin. */
    private static final boolean CAVE = Boolean.getBoolean("blockphone.test.flicker.cave");

    private static boolean opening, done;
    private static int menuTicks, ticks;
    private static Phase phase;
    private static int frames, changed, worst;
    private static long sum;
    private static int[] previous;
    private static boolean reading;

    private enum Phase { OFF_STILL, ON_STILL, OFF_AGAIN, OFF_TURN, ON_TURN }

    private FlickerTest() {}

    static void tick(Minecraft mc) {
        if (done) return;
        mc.options.pauseOnLostFocus = false;
        if (!opening) {
            if (mc.screen instanceof TitleScreen) {
                opening = true;
                String world = "flicker-" + UUID.randomUUID();
//? if >=26.4 {
/*                var settings = new LevelSettings(world, GameType.CREATIVE,
                        new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false),
                        true, WorldDataConfiguration.DEFAULT);
*///?} else {
                var settings = new LevelSettings(world, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new net.minecraft.world.level.GameRules(), WorldDataConfiguration.DEFAULT);
//?}
                mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(273841L, false, false),
                        WorldPresets::createNormalWorldDimensions, mc.screen);
            } else if (mc.screen != null && ++menuTicks > 25) {
                menuTicks = 0;
                mc.setScreen(new TitleScreen());
            }
            return;
        }
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        if (mc.screen != null) { mc.setScreen(null); return; }
        ticks++;
        if (ticks == 5) {
            mc.player.connection.sendCommand("time set noon");
            mc.player.connection.sendCommand("weather clear");
        }
        if (CAVE && ticks == 10) mc.player.connection.sendCommand("tp @s 0.5 10 0.5");
        if (CAVE && ticks == 60) for (String c : new String[]{
                "effect give @s night_vision infinite 0 true",
                "fill -8 8 -8 8 16 8 glowstone hollow",
                "fill -2 9 -60 2 13 60 air",
                "fill -8 9 -30 8 60 -12 air"}) mc.player.connection.sendCommand(c);
        if (ticks == 30 && Boolean.getBoolean("blockphone.test.flicker.armor")) {
            mc.player.connection.sendCommand("item replace entity @s armor.chest with diamond_chestplate");
            mc.player.connection.sendCommand("item replace entity @s armor.head with iron_helmet");
        }
        if (ticks == WARMUP - 250) mc.player.connection.sendCommand("tick freeze");
        int t = ticks - WARMUP;
        if (t < 0) { look(mc, 0); return; }
        int index = t / LENGTH, inside = t % LENGTH;
        if (index >= Phase.values().length) {
            done = true;
            LOG.info("FLICKER FERTIG");
            mc.stop();
            return;
        }
        Phase now = Phase.values()[index];
        boolean on = now == Phase.ON_STILL || now == Phase.ON_TURN, turn = now == Phase.OFF_TURN || now == Phase.ON_TURN;
        ArmPoses.debugUntil = on ? System.currentTimeMillis() + 500 : 0;
        // Wie im echten Anruf: Handy in der Haupthand, waehrend die Kamera laeuft
        if (inside == 0) {
            mc.player.getInventory().setItem(0, on ? dev.blockphone.PhoneColor.phone(net.minecraft.world.item.DyeColor.BLUE)
                    : net.minecraft.world.item.ItemStack.EMPTY);
        }
        // langsam drehen, dann stehen: in beiden Faellen genau gleich
        look(mc, turn ? Math.min(inside, 60) * 3 : 0);
        if (inside == 0) { frames = changed = worst = 0; sum = 0; previous = null; }
        // die ersten Ticks nach dem Umschalten nicht mitzaehlen
        phase = inside >= (turn ? 70 : 30) ? now : null;
        if (phase == null) previous = null;
        if (inside % 20 == 18 && inside > 70 && on) saveSmall(mc, now.name() + inside);
        if (inside == LENGTH - 1) {
            LOG.info("FLICKER {} bilder={} gestoert={} schlimmstes={} promille mittel={} promille fps={}", now, frames, changed, worst,
                    frames == 0 ? 0 : sum / frames, mc.getFps());
            phase = null;
        }
    }

    private static void look(Minecraft mc, float yaw) {
        var p = mc.player;
        p.getAbilities().flying = true;
        p.setDeltaMovement(0, 0, 0);
        p.setYRot(yaw); p.yRotO = yaw;
        p.setXRot(8); p.xRotO = 8;
        p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = yaw;
    }

    /** Nach jedem fertigen Bild. */
    static void frame(Minecraft mc) {
        if (done || phase == null || reading) return;
        Phase mine = phase;
        reading = true;
        PhoneRenderTargets.read(mc.getMainRenderTarget(), img -> {
            reading = false;
            try (img) {
                if (phase != mine) return;
                int w = img.getWidth(), h = img.getHeight(), step = 2, n = 0, diff = 0;
                int[] now = new int[(w / step + 1) * (h / step + 1)];
                boolean compare = previous != null && previous.length == now.length;
                for (int y = 0; y < h; y += step) for (int x = 0; x < w; x += step) {
                    int c = PhoneImageTexture.pixelAbgr(img, x, y);
                    now[n] = c;
                    if (compare) {
                        int o = previous[n];
                        int d = Math.abs((c & 255) - (o & 255)) + Math.abs((c >> 8 & 255) - (o >> 8 & 255)) + Math.abs((c >> 16 & 255) - (o >> 16 & 255));
                        if (d > 24) diff++;
                    }
                    n++;
                }
                previous = now;
                if (!compare) return;
                int promille = (int) (diff * 1000L / n);
                frames++;
                sum += promille;
                if (promille >= 2) changed++;
                if (promille > worst) { worst = promille; save(img, mine + "-schlimmstes"); }
                else if (frames == 1) save(img, mine + "-normal");
            }
        });
    }

    private static void saveSmall(Minecraft mc, String name) {
        SelfieCamera.debugRead(img -> {
            try (img) {
                int black = 0, n = img.getWidth() * img.getHeight();
                for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
                    if ((PhoneImageTexture.pixelAbgr(img, x, y) & 0xFFFFFF) == 0) black++;
                }
                LOG.info("FLICKER {} handybild schwarz={} promille", name, black * 1000L / n);
                save(img, name + "-handybild");
            }
        });
    }

    private static void save(NativeImage img, String name) {
        try {
            File dir = new File(Minecraft.getInstance().gameDirectory, "flicker");
            dir.mkdirs();
            img.writeToFile(new File(dir, name + ".png"));
        } catch (Exception e) {
            LOG.warn("FLICKER Bild nicht gespeichert", e);
        }
    }
}
