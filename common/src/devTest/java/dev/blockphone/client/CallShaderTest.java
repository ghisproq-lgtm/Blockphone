package dev.blockphone.client;

import com.mojang.logging.LogUtils;
import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/**
 * Echte Videoanrufe zwischen mehreren Spielen auf einem PC, z. B. mit Shadern. Der Gastgeber (role=host) oeffnet eine
 * Welt nur auf 127.0.0.1, die Gaeste (role=guest) treten bei. Zwei Anrufe, je mit offenem Handy und Kamera aus/an.
 * Start: -Dblockphone.test.call=host|guest, -Dblockphone.test.call.dir=&lt;gemeinsamer Ordner&gt;,
 * -Dblockphone.test.call.players=2. Mit -Dblockphone.test.call.messages=true statt Anrufen: Nachrichten und Fotos
 * schnell hintereinander, alle muessen ankommen. Ergebnis im Log (CALLTEST), Bilder in screenshots.
 */
final class CallShaderTest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String ROLE = System.getProperty("blockphone.test.call");
    private static final int PLAYERS = Integer.getInteger("blockphone.test.call.players", 2), PORT = 25598, ROUNDS = 2;
    private static final long END = System.currentTimeMillis() + 9 * 60_000L;

    private static boolean opening, listening, done, wasActive;
    private static int menuTicks, ticks, active, idle, round, seconds, withVideo;
    private static long nextLog;

    private CallShaderTest() {}

    static void tick(Minecraft mc) {
        if (done) return;
        mc.options.pauseOnLostFocus = false;
        try {
            if (System.currentTimeMillis() > END) { LOG.error("CALLTEST {} ZEIT ABGELAUFEN", ROLE); finish(mc); return; }
            boolean host = "host".equals(ROLE);
            Path dir = Path.of(System.getProperty("blockphone.test.call.dir"));
            if (!opening) { open(mc, host, dir); return; }
            if (!host && opening && Files.exists(dir.resolve("done"))) { finish(mc); return; }
            if (mc.level == null || mc.player == null || mc.getConnection() == null) return;
            if (host && !listening) { listen(mc, dir); return; }
            var others = mc.getConnection().getOnlinePlayers().stream().map(i -> i.getProfile().getId())
                    .filter(id -> !id.equals(mc.player.getUUID())).toList();
            if (others.size() < PLAYERS - 1) return;
            ticks++;
            if (host) prepare(mc);
            if (ticks < 300) return;
            if (Boolean.getBoolean("blockphone.test.call.messages")) messages(mc, host, dir, others.get(0));
            else call(mc, host, dir, others);
        } catch (Exception e) {
            LOG.error("CALLTEST {} FEHLER", ROLE, e);
            finish(mc);
        }
    }

    private static void open(Minecraft mc, boolean host, Path dir) {
        if (!(mc.screen instanceof TitleScreen)) {
            if (mc.screen != null && ++menuTicks > 25) { menuTicks = 0; mc.setScreen(new TitleScreen()); }
            return;
        }
        if (!host) {
            if (!Files.exists(dir.resolve("ready"))) return;
            opening = true;
            String address = "127.0.0.1:" + PORT;
            ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(address),
                    new ServerData("Blockphone call test", address, ServerData.Type.OTHER), false, null);
            return;
        }
        opening = true;
        String world = "calltest-" + UUID.randomUUID();
//? if >=26.4 {
/*        var settings = new LevelSettings(world, GameType.CREATIVE,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
*///?} else {
        var settings = new LevelSettings(world, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new net.minecraft.world.level.GameRules(), WorldDataConfiguration.DEFAULT);
//?}
        mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(273841L, false, false),
                WorldPresets::createNormalWorldDimensions, mc.screen);
    }

    /** Nur auf 127.0.0.1 lauschen, nicht im Netzwerk sichtbar (wie MatrixHarness). */
    private static void listen(Minecraft mc, Path dir) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        listening = true;
        server.execute(() -> {
            try {
                server.setUsesAuthentication(false);
                server.getConnection().startTcpServerListener(java.net.InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), PORT);
                var port = net.minecraft.client.server.IntegratedServer.class.getDeclaredField("publishedPort");
                port.setAccessible(true);
                port.setInt(server, PORT);
                Files.createFile(dir.resolve("ready"));
            } catch (Exception e) {
                LOG.error("CALLTEST host FEHLER beim Oeffnen", e);
            }
        });
    }

    private static void prepare(Minecraft mc) {
        var c = mc.player.connection;
        if (ticks == 20) { c.sendCommand("time set noon"); c.sendCommand("weather clear"); }
        // alle in einer Reihe, damit man sich gegenseitig sieht
        if (ticks == 40) c.sendCommand("execute at @s run spreadplayers ~ ~ 3 6 false @a");
        if (ticks == 60) c.sendCommand("item replace entity @a armor.chest with diamond_chestplate");
        if (ticks == 80) c.sendCommand("item replace entity @a weapon.mainhand with blockphone:phone");
    }

    private static void call(Minecraft mc, boolean host, Path dir, List<UUID> others) throws Exception {
        CallState state = ClientCall.state();
        if (!host && state == CallState.RINGING_IN) { ClientCall.accept(); return; }
        if (state != CallState.ACTIVE) {
            if (wasActive) {
                wasActive = false;
                active = 0;
                idle = 0;
                round++;
                if (mc.screen != null) mc.setScreen(null);
                LOG.info("CALLTEST {} Anruf {} beendet, Sekunden={} davon mit Bild={}", ROLE, round, seconds, withVideo);
            }
            idle++;
            if (host && round > 0 && idle == 40) mc.player.connection.sendCommand("item replace entity @a weapon.mainhand with air");
            if (round > 0 && idle == 80) shot(mc, "nach-anruf-" + round); // Arm muss wieder normal stehen
            if (host && round >= ROUNDS && idle == 120) { Files.createFile(dir.resolve("done")); finish(mc); return; }
            if (host && round > 0 && idle == 120) mc.player.connection.sendCommand("item replace entity @a weapon.mainhand with blockphone:phone");
            if (host && round < ROUNDS && idle % 200 == 160) ClientCall.call(others.get(0));
            return;
        }
        if (!wasActive) { wasActive = true; active = seconds = withVideo = 0; }
        active++;
        if (host && others.size() > 1 && active % 100 == 20) {
            for (UUID o : others) if (!ClientCall.isMember(o)) { ClientCall.call(o); break; }
        }
        if (System.currentTimeMillis() >= nextLog) {
            nextLog = System.currentTimeMillis() + 1000;
            long videos = others.stream().filter(o -> VideoCache.get(o) != null).count();
            seconds++;
            if (videos > 0) withVideo++;
            LOG.info("CALLTEST {} anruf={} t={} teilnehmer={} bilder={} kameraAus={} vorschau={} fps={}", ROLE, round + 1, active,
                    ClientCall.joined().size(), videos, ClientCall.isCameraOff(), SelfieCamera.texture() != null, mc.getFps());
        }
        String name = "anruf-" + (round + 1) + "-";
        if (active == 160) shot(mc, name + "hand");
        if (active == 180) mc.setScreen(new PhoneScreen());
        if (active == 260) shot(mc, name + "offen");
        if (active == 280) mc.setScreen(null);
        if (host && active == 300) ClientCall.setCameraOff(true);
        if (active == 390) shot(mc, name + "gastgeber-kamera-aus");
        if (host && active == 400) ClientCall.setCameraOff(false);
        if (active == 480) shot(mc, name + "kamera-wieder-an");
        if (host && active == 540) ClientCall.declineOrHangUp();
    }

    private static void messages(Minecraft mc, boolean host, Path dir, UUID other) throws Exception {
        int t = ticks - 300;
        if (host && t == 0) {
            for (int i = 1; i <= 8; i++) Messages.send(other, "Gast", "Text " + i);
            for (int i = 1; i <= 3; i++) {
                Path file = mc.gameDirectory.toPath().resolve("calltest-foto-" + i + ".png");
                var img = new java.awt.image.BufferedImage(540, 960, java.awt.image.BufferedImage.TYPE_INT_RGB);
                var random = new java.util.Random(i); // Rauschen: das Foto wird so gross wie erlaubt
                for (int y = 0; y < 960; y++) for (int x = 0; x < 540; x++) img.setRGB(x, y, random.nextInt());
                javax.imageio.ImageIO.write(img, "png", file.toFile());
                Messages.sendPhoto(other, "Gast", file.toFile());
            }
        }
        if (!host && t % 40 == 0) {
            var chat = Messages.chat(other);
            var got = chat == null ? List.<Messages.Msg>of() : chat.msgs.stream().filter(m -> !m.mine).toList();
            LOG.info("CALLTEST guest nachrichten t={} texte={} fotos={}", t, got.stream().filter(m -> m.photo == null).map(m -> m.text).toList(),
                    got.stream().filter(m -> m.photo != null).count());
        }
        if (host && t == 500) { Files.createFile(dir.resolve("done")); finish(mc); }
    }

    private static void shot(Minecraft mc, String name) {
        PhoneRenderTargets.save(mc.gameDirectory, "calltest-" + name + ".png", mc.getMainRenderTarget(), msg -> {});
    }

    private static void finish(Minecraft mc) {
        done = true;
        LOG.info("CALLTEST {} FERTIG anrufe={}", ROLE, round);
        mc.stop();
    }
}
