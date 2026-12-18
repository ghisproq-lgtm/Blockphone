package dev.blockphone.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Inhalt der Einstellungen-App: eine Liste aus Schaltern und Unterseiten. Weitere Teile des Handys
 * melden hier ihre Eintraege an ({@link #addToggle}, {@link #addPage}), die App zeigt sie sortiert
 * nach order an.
 *
 * <p>Einfache Werte lassen sich mit {@link #getBool}/{@link #setBool} (auch String und int) in
 * config/blockphone/settings.json speichern (gilt fuer alle Server und Welten).
 *
 * <pre>{@code
 * PhoneSettings.addToggle("meine_sache", 50,
 *         () -> Component.literal("Meine Sache"), () -> Component.literal("Erklaerung darunter"),
 *         () -> PhoneSettings.getBool("meine_sache", false),
 *         on -> PhoneSettings.setBool("meine_sache", on));
 * }</pre>
 */
public final class PhoneSettings {
    private PhoneSettings() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Eine Unterseite der Einstellungen (z. B. "Blockierte Kontakte"). Koordinaten in Handy-Pixeln. */
    public abstract static class Page {
        public abstract Component title();

        /** Zeichnet in die Flaeche x, y, w, h (Hintergrund ist schon da). */
        public abstract void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY);

        /** Klick in die Flaeche (dieselben Werte wie bei render). true = erledigt. */
        public boolean click(double mouseX, double mouseY, int x, int y, int w, int h) {
            return false;
        }

        public boolean scroll(double scrollY) {
            return false;
        }

        /** Maus mit gedrueckter Taste bewegt (z. B. Schieberegler). true = erledigt. */
        public boolean drag(double mouseX, double mouseY, int x, int y, int w, int h) {
            return false;
        }

        /** Maustaste losgelassen. true = erledigt. */
        public boolean release(double mouseX, double mouseY, int x, int y, int w, int h) {
            return false;
        }
    }

    /** Ein Eintrag: Schalter (get/set) oder Link zu einer Unterseite (page). */
    public record Entry(String id, int order, Supplier<Component> label, @Nullable Supplier<Component> hint,
                        @Nullable BooleanSupplier get, @Nullable Consumer<Boolean> set,
                        @Nullable Supplier<String> value, @Nullable Supplier<Page> page) {
        public boolean isToggle() {
            return get != null && set != null;
        }
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    /** Schalter mit Text und (optional) grauer Erklaerung darunter. */
    public static synchronized void addToggle(String id, int order, Supplier<Component> label, @Nullable Supplier<Component> hint,
                                              BooleanSupplier get, Consumer<Boolean> set) {
        add(new Entry(id, order, label, hint, get, set, null, null));
    }

    /** Zeile mit Pfeil, die eine Unterseite oeffnet. value = grauer Text rechts (oder null). */
    public static synchronized void addPage(String id, int order, Supplier<Component> label, @Nullable Supplier<String> value,
                                            Supplier<Page> page) {
        add(new Entry(id, order, label, null, null, null, value, page));
    }

    private static void add(Entry e) {
        ENTRIES.removeIf(o -> o.id().equals(e.id()));
        ENTRIES.add(e);
    }

    public static synchronized List<Entry> entries() {
        List<Entry> list = new ArrayList<>(ENTRIES);
        list.sort(Comparator.comparingInt(Entry::order));
        return List.copyOf(list);
    }

    // ------------------------------------------------------------ gespeicherte Werte

    private static JsonObject values;

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config/blockphone/settings.json");
    }

    private static synchronized JsonObject values() {
        if (values != null) return values;
        values = new JsonObject();
        Path f = file();
        if (Files.exists(f)) {
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                JsonElement el = JsonParser.parseReader(r);
                if (el.isJsonObject()) values = el.getAsJsonObject();
            } catch (Exception e) {
                LOG.warn("Blockphone: could not load settings ({})", f, e);
            }
        }
        return values;
    }

    public static synchronized boolean getBool(String key, boolean def) {
        JsonElement el = values().get(key);
        try {
            return el != null && el.isJsonPrimitive() ? el.getAsBoolean() : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    public static synchronized void setBool(String key, boolean value) {
        values().addProperty(key, value);
        save();
    }

    public static synchronized String getString(String key, String def) {
        JsonElement el = values().get(key);
        try {
            return el != null && el.isJsonPrimitive() ? el.getAsString() : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    public static synchronized void setString(String key, String value) {
        values().addProperty(key, value);
        save();
    }

    public static synchronized int getInt(String key, int def) {
        JsonElement el = values().get(key);
        try {
            return el != null && el.isJsonPrimitive() ? el.getAsInt() : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    public static synchronized void setInt(String key, int value) {
        values().addProperty(key, value);
        save();
    }

    private static void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                GSON.toJson(values(), w);
            }
        } catch (Exception e) {
            LOG.warn("Blockphone: could not save settings ({})", f, e);
        }
    }
}
