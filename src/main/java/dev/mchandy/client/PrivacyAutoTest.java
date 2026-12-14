package dev.mchandy.client;

import com.mojang.logging.LogUtils;
import dev.mchandy.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Nur fuer den Zwei-Fenster-Test (gradlew runServer, dann runClientTestPrivacy und
 * runClientTestPrivacy2): prueft "Nicht stoeren", Blockieren und das Foto ueber "+" im Chat.
 * Ergebnis: privacytest.txt im Spielordner, dazu Testbilder in screenshots/.
 *
 * <p>Ablauf (t = Ticks, seit der andere Spieler online ist):
 * B schaltet "Nicht stoeren" an, A ruft an (muss "Nicht erreichbar" sein, B darf nicht klingeln).
 * B schaltet es aus und blockiert A, A ruft an und schreibt (darf nicht ankommen).
 * B gibt A frei, A schreibt und schickt ein Foto ueber "+" (muss ankommen), A ruft an (B muss klingeln).
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = dev.mchandy.MCHandy.MOD_ID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class PrivacyAutoTest {
    private PrivacyAutoTest() {}

    private static final boolean ENABLED = Boolean.getBoolean("mchandy.autoshot");

    private static final Logger LOG = LogUtils.getLogger();
    private static int t, wait;
    private static final List<String> RESULTS = new ArrayList<>();
    private static boolean finished;

    // A
    private static boolean sawUnavailableDnd, sawUnavailableBlocked, sawRingingOutDnd, sawRingingOutBlocked, sawRingingOutFree;
    // B
    private static int rangAt = -1;
    private static boolean rangLate;
    private static int photosWhileBlocked = -1, textsWhileBlocked = -1;

    private static UUID other(Minecraft mc) {
        if (mc.getConnection() == null || mc.player == null) return null;
        for (var info : mc.getConnection().getOnlinePlayers()) {
            if (!info.getProfile().getId().equals(mc.player.getUUID())) return info.getProfile().getId();
        }
        return null;
    }

    private static void check(boolean ok, String what) {
        String line = (ok ? "OK      " : "FEHLER  ") + what;
        RESULTS.add(line);
        LOG.info("PRIVACYTEST {}", line);
    }

    private static void finish(Minecraft mc) {
        if (finished) return;
        finished = true;
        try {
            Files.write(mc.gameDirectory.toPath().resolve("privacytest.txt"), RESULTS, StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOG.warn("privacytest.txt", e);
        }
        mc.stop();
    }

    private static void grab(Minecraft mc, String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "handyshot-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    private static long origin = -1;
    private static long prevT = -1;
    private static boolean gave, startSent;

    /** Startsignal im Chat: beide Fenster zaehlen ab da mit der Spielzeit des Servers (laeuft gleich). */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onChat(net.neoforged.neoforge.client.event.ClientChatReceivedEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (ENABLED && origin < 0 && mc.level != null && event.getMessage().getString().contains("privacytest-start")) {
            origin = mc.level.getGameTime();
        }
    }

    /** true genau einmal, wenn die Zeit n erreicht ist. */
    private static boolean at(int n) {
        return prevT < n && t >= n;
    }

    private static boolean tick(Minecraft mc, boolean leader) {
        if (mc.player == null || mc.level == null) return false;
        prevT = t;
        UUID other = other(mc);
        if (other == null && origin < 0) {
            if (++wait > 6000) finish(mc);
            return false;
        }
        if (!gave) {
            gave = true;
            mc.player.connection.sendCommand("give @s mchandy:phone");
        }
        if (origin < 0) {
            if (leader && !startSent && ++wait > 100) {
                startSent = true;
                mc.player.connection.sendChat("privacytest-start");
            }
            if (++wait > 6000) finish(mc);
            return false;
        }
        t = (int) (mc.level.getGameTime() - origin);
        return true;
    }

    /** Ein buntes Testbild in die Fotos legen (die Kamera knipst im Hintergrundfenster nicht immer). */
    private static void makeTestPhoto() {
        java.io.File dir = Photos.dir();
        dir.mkdirs();
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(270, 480, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 480; y++) {
            for (int x = 0; x < 270; x++) img.setRGB(x, y, (x * 255 / 270) << 16 | (y * 255 / 480) << 8 | 0x80);
        }
        try {
            javax.imageio.ImageIO.write(img, "png", new java.io.File(dir, "privacytest.png"));
        } catch (Exception e) {
            LOG.warn("Testbild", e);
        }
        Photos.changed();
    }

    // ------------------------------------------------------------ Fenster A (Anrufer, Tester3)

    static void a(Minecraft mc) {
        if (!tick(mc, true)) return;
        UUID b = other(mc);
        CallState s = ClientCall.state();
        if (at(40) && Photos.list().isEmpty()) makeTestPhoto();

        // 1. "Nicht stoeren" bei B
        if (at(140)) ClientCall.call(b);
        if (t > 140 && t < 230) {
            if (s == CallState.UNAVAILABLE) sawUnavailableDnd = true;
            if (s == CallState.RINGING_OUT) sawRingingOutDnd = true;
        }
        if (at(150)) grab(mc, "privacy_a_dnd_call");
        if (at(230)) check(sawUnavailableDnd && !sawRingingOutDnd, "Nicht stoeren: Anrufer sieht \"Nicht erreichbar\", es klingelt nicht");

        // 2. B hat A blockiert
        if (at(460)) ClientCall.call(b);
        if (t > 460 && t < 540) {
            if (s == CallState.UNAVAILABLE) sawUnavailableBlocked = true;
            if (s == CallState.RINGING_OUT) sawRingingOutBlocked = true;
        }
        if (at(540)) check(sawUnavailableBlocked && !sawRingingOutBlocked, "Blockiert: Anruf geht nicht durch (\"Nicht erreichbar\")");
        if (at(545)) Messages.send(b, "Tester4", "geblockt?");
        if (at(560) && !Photos.list().isEmpty()) Messages.sendPhoto(b, "Tester4", Photos.list().get(0));

        // 3. wieder frei: Text und Foto ueber "+"
        if (at(760)) Messages.send(b, "Tester4", "hallo wieder");
        if (at(780)) {
            PhoneScreen ps = PhoneScreen.unlocked();
            mc.setScreen(ps);
            ps.debugShow("pick", b, "Tester4", "");
        }
        if (at(800)) grab(mc, "privacy_a_pick");
        if (at(810)) {
            check(!Photos.list().isEmpty(), "Foto vorhanden zum Verschicken");
            if (mc.screen instanceof PhoneScreen ps && !Photos.list().isEmpty()) ps.sendPickedPhoto(Photos.list().get(0));
        }
        if (at(850)) grab(mc, "privacy_a_chat");
        if (at(900)) {
            mc.setScreen(null);
            ClientCall.call(b);
        }
        if (t > 900 && t < 1000 && (s == CallState.RINGING_OUT || s == CallState.ACTIVE)) sawRingingOutFree = true;
        if (at(1000)) check(sawRingingOutFree, "Ohne Sperre: Anruf klingelt wieder");
        if (at(1150)) finish(mc);
    }

    // ------------------------------------------------------------ Fenster B (Angerufener, Tester4)

    static void b(Minecraft mc) {
        if (!tick(mc, false)) return;
        UUID a = other(mc);
        CallState s = ClientCall.state();
        if (s == CallState.RINGING_IN) {
            if (t < 800 && rangAt < 0) rangAt = t;
            if (t >= 800) {
                rangLate = true;
                ClientCall.declineOrHangUp();
            }
        }
        if (at(30)) PrivacyClient.setDnd(true);
        if (at(200)) {
            mc.setScreen(PhoneScreen.unlocked());
            boolean missed = PhoneNotifications.latest(5).stream()
                    .anyMatch(e -> e.type() == PhoneNotifications.Type.CALL && e.title().equals("Tester3"));
            check(missed, "Nicht stoeren: verpasster Anruf steht trotzdem in den Mitteilungen");
        }
        if (at(255)) grab(mc, "privacy_b_dnd_home");
        if (at(262)) {
            mc.setScreen(null);
            PrivacyClient.setDnd(false);
            PrivacyClient.setBlocked(a, "Tester3", true);
        }
        if (at(340)) {
            check(PrivacyClient.isBlocked(a), "Blockliste vom Server zurueck (Tester3 blockiert)");
            dev.mchandy.api.client.PhoneApps.open(SettingsApp.ID);
        }
        if (at(360)) grab(mc, "privacy_b_settings");
        if (at(370) && mc.screen instanceof PhoneScreen ps) ps.debugShow("chat_menu", a, "Tester3", "");
        if (at(390)) grab(mc, "privacy_b_menu");
        if (at(400)) mc.setScreen(null);

        if (at(640)) {
            Messages.Chat c = Messages.chat(a);
            textsWhileBlocked = c == null ? 0 : (int) c.msgs.stream().filter(m -> !m.mine && m.photo == null).count();
            photosWhileBlocked = c == null ? 0 : (int) c.msgs.stream().filter(m -> !m.mine && m.photo != null).count();
            check(textsWhileBlocked == 0 && photosWhileBlocked == 0, "Blockiert: keine Nachricht und kein Foto angekommen");
            check(rangAt < 0, "Nicht stoeren und Blockiert: es hat nie geklingelt");
            PrivacyClient.setBlocked(a, "Tester3", false);
        }
        if (at(1050)) {
            Messages.Chat c = Messages.chat(a);
            boolean text = c != null && c.msgs.stream().anyMatch(m -> !m.mine && "hallo wieder".equals(m.text));
            boolean photo = c != null && c.msgs.stream().anyMatch(m -> !m.mine && m.photo != null);
            check(text, "Freigegeben: Nachricht kommt an");
            check(photo, "Foto ueber \"+\" kommt an");
            check(rangLate, "Freigegeben: Anruf klingelt");
            check(!PrivacyClient.isBlocked(a), "Freigeben hat geklappt");
            PhoneScreen ps = PhoneScreen.unlocked();
            mc.setScreen(ps);
            ps.debugShow("chat", a, "Tester3", "");
        }
        if (at(1080)) grab(mc, "privacy_b_chat_end");
        if (at(1100)) finish(mc);
    }
}
