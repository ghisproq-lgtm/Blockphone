package dev.mchandy.client;

import com.mojang.logging.LogUtils;
import dev.mchandy.api.client.PhoneApp;
import dev.mchandy.api.client.PhoneAppScreen;
import dev.mchandy.api.client.PhoneApps;
import dev.mchandy.api.client.PhoneStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Nur fuer das Testfenster (gradlew runClientTestApps): prueft die Schnittstelle fuer Zusatzmods
 * (PhoneStorage, PhoneAppSettings, Absturzschutz). Ergebnisse stehen im Log als Zeilen mit "APITEST".
 */
final class ApiTest {
    private ApiTest() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("apitest", "daten");
    private static final ResourceLocation BROKEN = ResourceLocation.fromNamespaceAndPath("apitest", "kaputt");
    private static final ResourceLocation NOTES = ResourceLocation.fromNamespaceAndPath("handynotizen", "notizen");

    record Item(String name, int count) {}

    private static void check(String what, boolean ok) {
        LOG.info("APITEST {} {}", ok ? "OK    " : "FEHLER", what);
    }

    /** t = Ticks seit dem Start dieses Teils. */
    static void tick(Minecraft mc, int t) {
        PhoneStorage all = PhoneStorage.global(ID), world = PhoneStorage.perWorld(ID);
        Path dir = mc.gameDirectory.toPath().resolve("config/mchandy/apps/apitest");
        if (t == 0) {
            all.set("zahl", 42);
            all.set("text", "Hällo");
            all.set("ja", true);
            all.set("liste", List.of("a", "b"));
            all.set("dinge", List.of(new Item("Holz", 3), new Item("Stein", 64)));
            all.set("weg", 1);
            all.remove("weg");
            world.set("ort", 7.5);
            check("Zahl, Text, Ja/Nein, Liste", all.getInt("zahl", 0) == 42 && all.getString("text", "").equals("Hällo")
                    && all.getBool("ja", false) && all.getStrings("liste").equals(List.of("a", "b")));
            check("Records", Arrays.equals(all.get("dinge", Item[].class, new Item[0]),
                    new Item[]{new Item("Holz", 3), new Item("Stein", 64)}));
            check("Geloescht, fehlend und falscher Typ geben den Standardwert", !all.has("weg")
                    && all.getInt("gibtsnicht", 5) == 5 && all.getInt("text", 6) == 6);
            check("Welt-Daten getrennt", world.getDouble("ort", 0) == 7.5 && !all.has("ort"));
        }
        if (t == 30) {
            check("Datei fuer alle Welten", Files.exists(dir.resolve("daten.json")));
            check("Datei dieser Welt", Files.exists(dir.resolve("daten/Tester3_welt-Test.json")));
            PhoneStorageImpl.enterWorld(); // alles neu von der Platte lesen
            check("Nach neuem Laden noch da", all.getInt("zahl", 0) == 42 && all.getString("text", "").equals("Hällo")
                    && world.getDouble("ort", 0) == 7.5);
        }
        if (t == 35) {
            PhoneApps.register(PhoneApp.builder(BROKEN).screen(Broken::new).build());
            check("Kaputte App angemeldet, oeffnet", PhoneApps.open(BROKEN));
        }
        if (t == 45) check("Fehler in der App schliesst nur die App", PhoneApps.isPhoneOpen() && !PhoneApps.isOpen(BROKEN));
        if (PhoneApps.get(NOTES).isPresent()) {
            PhoneStorage notes = PhoneStorage.global(NOTES);
            if (t == 50) PhoneApps.open(NOTES);
            if (t == 55 && mc.screen != null) {
                for (char c : "Test aus ApiTest".toCharArray()) mc.screen.charTyped(c, 0);
                mc.screen.keyPressed(257, 0, 0); // Enter
                List<String> list = notes.getStrings("notizen");
                check("Notiz eingetippt und gespeichert: " + list, list.contains("Test aus ApiTest"));
            }
            PhoneSettings.Entry toggle = PhoneSettings.entries().stream()
                    .filter(e -> e.id().equals("handynotizen:neue_oben")).findFirst().orElse(null);
            if (t == 60) {
                check("Schalter des Add-ons ist in den Einstellungen", toggle != null);
                if (toggle != null) {
                    boolean was = toggle.get().getAsBoolean();
                    toggle.set().accept(!was);
                    check("Schalter laesst sich umlegen", toggle.get().getAsBoolean() != was);
                    toggle.set().accept(was);
                }
                PhoneApps.open(SettingsApp.ID);
            }
            if (t == 62 && mc.screen instanceof PhoneScreen ps) ps.mouseScrolled(ps.width / 2.0, ps.height / 2.0, 0, -50);
            if (t == 66) AutoShot.grab(mc, "api_settings_end");
        }
    }

    /** Wie ein Add-on, das fuer eine andere Version gebaut wurde. */
    private static final class Broken extends PhoneAppScreen {
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            throw new NoSuchMethodError("Absicht (ApiTest)");
        }
    }
}
