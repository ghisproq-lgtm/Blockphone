package dev.blockphone.client.feed;

import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.api.client.PhoneApps;
import dev.blockphone.client.Photos;
import dev.blockphone.client.PrivacyClient;
import dev.blockphone.net.FeedPayloads;
import dev.blockphone.net.FeedPayloads.Comment;
import dev.blockphone.net.FeedPayloads.Post;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import org.slf4j.Logger;

import java.io.File;
import java.util.List;
import java.util.UUID;

/**
 * Nur fuer das Testfenster (runClientTestFeed oeffnet die Welt im LAN, dann runClientTestFeed2): A (Tester3) postet,
 * B (Tester4) gibt ein Herz, kommentiert, versucht zu schummeln und blockiert. Ergebnisse im Log mit "FEEDTEST".
 */
@EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
public final class FeedTest {
    private FeedTest() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final boolean ENABLED = System.getProperty("blockphone.autoshot.role", "").startsWith("feed_");
    private static final String TEXT = "Mein neues Haus am See, endlich mit Dach!";
    private static long origin = -1;
    private static int t, prevT, wait;
    private static boolean published;
    private static int id;

    private static void check(boolean ok, String what) {
        LOG.info("FEEDTEST {} {}", ok ? "OK    " : "FEHLER", what);
    }

    /** Startsignal im Chat, danach zaehlen beide Fenster mit der Spielzeit des Servers. */
    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (ENABLED && origin < 0 && mc.level != null && event.getMessage().getString().contains("feedtest-start")) origin = mc.level.getGameTime();
    }

    private static boolean at(int n) {
        return prevT < n && t >= n;
    }

    private static void grab(Minecraft mc, String name) {
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "feed-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    private static boolean tick(Minecraft mc, boolean leader) {
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return false;
        prevT = t;
        mc.options.pauseOnLostFocus = false;
        var server = mc.getSingleplayerServer();
        wait++;
        if (!published && server != null && wait > 60) {
            published = true;
            server.setUsesAuthentication(false); // Testnamen haben kein Konto
            dev.blockphone.client.NeoTestCompat.openLan(server, false, 25599); // false: Gaeste sind keine Operatoren
        }
        if (server != null && wait % 40 == 0) server.execute(() -> {
            for (var p : server.getPlayerList().getPlayers()) {
                if (!dev.blockphone.api.PhoneServerApi.hasPhone(p)) p.getInventory().add(new net.minecraft.world.item.ItemStack(Blockphone.PHONE.get()));
            }
        });
        if (origin < 0) {
            if (wait > 6000) mc.stop();
            boolean both = mc.getConnection().getOnlinePlayers().size() > 1;
            if (leader && both && wait % 100 == 0) mc.player.connection.sendChat("feedtest-start");
            return false;
        }
        t = Math.max(t, (int) (mc.level.getGameTime() - origin)); // die Zeit springt beim Abgleich mit dem Server kurz zurueck
        return true;
    }

    private static Post mine(String author) {
        for (Post p : FeedClient.posts()) if (p.name().equals(author) && p.caption().equals(TEXT)) return p;
        return null;
    }

    private static UUID other(Minecraft mc) {
        for (var i : mc.getConnection().getOnlinePlayers()) {
            if (!i.getProfile().getId().equals(mc.player.getUUID())) return i.getProfile().getId();
        }
        return null;
    }

    // ------------------------------------------------------------ A, Tester3

    public static void a(Minecraft mc) {
        if (!tick(mc, true)) return;
        List<File> photos = Photos.list();
        if (at(20)) {
            check(photos.size() >= 2, "Testfotos vorhanden (" + photos.size() + ")");
            PhoneApps.open(FeedApp.ID);
        }
        if (at(50)) grab(mc, "a1_start");
        if (at(60)) {
            for (Post p : List.copyOf(FeedClient.posts())) FeedClient.send(new FeedPayloads.Delete(p.id(), 0)); // Reste vom letzten Test
        }
        if (at(80)) {
            check(FeedClient.loaded() && FeedClient.posts().isEmpty(), "Liste geladen, alte Beitraege geloescht");
            FeedApp.open.debugPick();
        }
        if (at(110)) grab(mc, "a2_pick");
        if (at(115)) FeedApp.open.debugPost(photos.get(0), TEXT);
        if (at(140)) grab(mc, "a3_neu");
        if (at(145)) FeedApp.open.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0);
        if (at(200)) {
            Post p = mine("Tester3");
            id = p == null ? 0 : p.id();
            check(p != null && p.mayDelete() && !p.liked(), "Beitrag ist da");
            check(FeedApp.open.debugPage() == FeedApp.Page.FEED, "Nach dem Posten zurueck zur Liste");
            grab(mc, "a4_feed");
            FeedApp.open.debugPost(photos.get(1), "zu schnell");
        }
        if (at(205)) FeedApp.open.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0);
        if (at(250)) {
            check(FeedClient.sending() == FeedClient.Sending.TOO_FAST && FeedClient.posts().size() == 1, "Zweiter Beitrag sofort danach: abgelehnt");
            grab(mc, "a5_zu_schnell");
        }
        if (at(260)) mc.setScreen(null); // Handy zu: Herz und Kommentar muessen als Mitteilung kommen
        if (at(415)) {
            check(PhoneApps.unseen(FeedApp.ID) == 2, "Handy zu: zwei Mitteilungen (Herz, Kommentar), Zahl am Symbol " + PhoneApps.unseen(FeedApp.ID));
            mc.setScreen(dev.blockphone.client.PhoneScreen.unlocked());
        }
        if (at(425)) {
            grab(mc, "a5b_startbildschirm");
            PhoneApps.open(FeedApp.ID);
            FeedApp.open.debugPost(photos.get(1), "Ausblick");
        }
        if (at(430)) FeedApp.open.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0); // jetzt darf er
        if (at(480)) {
            check(FeedClient.posts().size() == 2, "Zweiter Beitrag nach der Pause: geht");
            check(mine("Tester3") != null && mine("Tester3").likes() == 1 && mine("Tester3").comments() == 1, "Herz und Kommentar von Tester4 sind da");
            mc.setScreen(null);
        }
        if (at(500)) PhoneApps.open(FeedApp.ID);
        if (at(510)) FeedApp.open.debugComments(id);
        if (at(530)) {
            grab(mc, "a6_kommentare");
            FeedClient.send(new FeedPayloads.Write(id, "Danke! Als Nächstes kommt der Garten mit einem langen Weg bis zum Wasser."));
        }
        if (at(560)) {
            List<Comment> c = FeedClient.comments(id);
            check(c != null && c.size() == 2, "Eigener Kommentar steht drunter");
            grab(mc, "a7_kommentare2");
            FeedApp.open.debugProfile(mc.player.getUUID(), "Tester3");
        }
        if (at(590)) {
            grab(mc, "a8_profil");
            FeedApp.open.debugView(id);
        }
        if (at(620)) grab(mc, "a9_gross");
        // zweimal auf "Loeschen" klicken (letzte Klickflaeche der Seite)
        if (at(820)) FeedApp.open.debugClick(-1);
        if (at(830)) {
            check(FeedClient.post(id) != null, "Ein Klick auf Loeschen loescht noch nicht");
            FeedApp.open.debugClick(-1);
        }
        if (at(850)) check(FeedClient.post(id) == null && FeedApp.open.debugPage() != FeedApp.Page.VIEW, "Geloescht und Seite verlassen");
        if (at(1000)) mc.stop();
    }

    // ------------------------------------------------------------ B, Tester4

    public static void b(Minecraft mc) {
        if (!tick(mc, false)) return;
        // Konto "Notch", hier nie online: der Skin muss trotzdem kommen (braucht Internet)
        UUID offline = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        dev.blockphone.client.PlayerHeads.skin(offline); // wie beim Zeichnen staendig fragen, Minecraft vergisst Skins nach 15 Sekunden
//? if >=26.4 {
/*        if (at(720)) check(dev.blockphone.client.PlayerHeads.skin(offline).body().texturePath() != null, "Skin eines Offline-Spielers geladen");
*///?} else {
        if (at(720)) check(dev.blockphone.client.PlayerHeads.skin(offline).textureUrl() != null, "Skin eines Offline-Spielers geladen");
//?}
        if (at(270)) PhoneApps.open(FeedApp.ID);
        if (at(310)) {
            Post p = mine("Tester3");
            id = p == null ? 0 : p.id();
            check(p != null && !p.mayDelete(), "B sieht den Beitrag und darf ihn nicht loeschen");
            check(FeedClient.image(id, false) != null && FeedClient.image(id, false).height() > 256, "Grosses Bild geladen");
            FeedApp.open.debugClick(2); // Herz des ersten Beitrags
        }
        if (at(330)) {
            check(FeedClient.post(id).liked() && FeedClient.post(id).likes() == 1, "Klick aufs Herz zaehlt");
            grab(mc, "b1_feed_herz");
            FeedClient.send(new FeedPayloads.Like(id, true)); // doppelt geben darf nichts aendern
            FeedClient.send(new FeedPayloads.Delete(id, 0)); // fremder Beitrag
            FeedClient.send(new FeedPayloads.Upload(1, 0, 1, 10, "kein Bild", new byte[500])); // kaputtes Bild
        }
        if (at(350)) {
            FeedClient.refresh();
            FeedApp.open.debugComments(id);
        }
        if (at(370)) {
            check(FeedClient.post(id) != null && FeedClient.post(id).likes() == 1, "Schummeln (Herz doppelt, fremdes loeschen): nichts passiert");
            check(FeedClient.posts().size() == 1 && FeedClient.sending() == FeedClient.Sending.FAILED, "Kein echtes Bild: abgelehnt");
            for (char c : "Sieht super aus".toCharArray()) dev.blockphone.client.NeoTestCompat.type(mc.screen, c);
        }
        if (at(375)) dev.blockphone.client.NeoTestCompat.key(mc.screen, org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER);
        if (at(400)) {
            List<Comment> c = FeedClient.comments(id);
            check(c != null && c.size() == 1 && c.get(0).text().equals("Sieht super aus"), "Getippter Kommentar ist da");
            grab(mc, "b2_kommentar");
        }
        if (at(640)) PrivacyClient.setBlocked(other(mc), "Tester3", true);
        if (at(660)) FeedClient.refresh();
        if (at(680)) {
            check(FeedClient.posts().isEmpty(), "Blockiert: keine Beitraege von Tester3");
            grab(mc, "b3_blockiert");
            PrivacyClient.setBlocked(other(mc), "Tester3", false);
        }
        if (at(700)) FeedClient.refresh();
        if (at(720)) check(FeedClient.posts().size() == 2, "Freigegeben: Beitraege wieder da");
        if (at(730)) FeedApp.open.debugView(id);
        if (at(760)) grab(mc, "b4_gross");
        if (at(765)) mc.setScreen(null);
        if (at(790)) grab(mc, "b5_hand");
        if (at(870)) PhoneApps.open(FeedApp.ID);
        if (at(900)) check(FeedClient.posts().size() == 1 && FeedClient.post(id) == null, "Geloeschter Beitrag ist auch bei B weg");
        if (at(980)) mc.stop();
    }
}
