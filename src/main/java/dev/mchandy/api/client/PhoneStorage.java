package dev.mchandy.api.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mchandy.client.PhoneStorageImpl;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Daten einer App auf diesem Rechner speichern (nur Client), ohne sich um Dateien zu kuemmern.
 *
 * <pre>{@code
 * private static final PhoneStorage DATEN = PhoneStorage.global(MeinAddon.APP_ID);
 *
 * int punkte = DATEN.getInt("punkte", 0);
 * DATEN.set("punkte", punkte + 1);
 *
 * record Notiz(String text, int farbe) {}
 * Notiz[] notizen = DATEN.get("notizen", Notiz[].class, new Notiz[0]);
 * }</pre>
 *
 * <ul>
 *   <li>{@link #global}: gilt ueberall, Datei {@code config/mchandy/apps/<modid>/<app>.json}.</li>
 *   <li>{@link #perWorld}: eigene Daten pro Welt bzw. Server, Datei {@code config/mchandy/apps/<modid>/<app>/<welt>.json}.</li>
 * </ul>
 *
 * Ein {@code PhoneStorage} darf man in einem static-Feld behalten; {@link #perWorld} wechselt beim Betreten
 * einer anderen Welt von selbst. {@link #set} schreibt nicht sofort auf die Platte, sondern gesammelt
 * etwa einmal pro Sekunde und beim Beenden, man darf es also oft aufrufen.
 *
 * <p>Die Daten liegen beim Spieler und lassen sich dort aendern. Was nicht geschummelt werden darf
 * (Geld, Bestenlisten), gehoert auf den Server.
 */
public final class PhoneStorage {
    private static final Gson GSON = new Gson();

    private final ResourceLocation app;
    private final boolean perWorld;

    private PhoneStorage(ResourceLocation app, boolean perWorld) {
        this.app = Objects.requireNonNull(app, "app");
        this.perWorld = perWorld;
    }

    /** Speicher dieser App fuer alle Welten und Server. */
    public static PhoneStorage global(ResourceLocation app) {
        return new PhoneStorage(app, false);
    }

    /** Speicher dieser App fuer die aktuelle Welt bzw. den aktuellen Server. Vor der ersten Welt ist er leer und merkt sich nichts. */
    public static PhoneStorage perWorld(ResourceLocation app) {
        return new PhoneStorage(app, true);
    }

    public boolean has(String key) {
        synchronized (PhoneStorageImpl.class) {
            return data().has(key);
        }
    }

    public String getString(String key, String def) {
        return get(key, String.class, def);
    }

    public int getInt(String key, int def) {
        return get(key, Integer.class, def);
    }

    public double getDouble(String key, double def) {
        return get(key, Double.class, def);
    }

    public boolean getBool(String key, boolean def) {
        return get(key, Boolean.class, def);
    }

    /** Liste von Texten (nicht aenderbar; zum Aendern kopieren und mit {@link #set} speichern). Ohne Eintrag leer. */
    public List<String> getStrings(String key) {
        String[] list = get(key, String[].class, new String[0]);
        return java.util.Arrays.stream(list).filter(Objects::nonNull).toList();
    }

    /**
     * Beliebiges Objekt lesen (Records, einfache Klassen, Arrays davon), gespeichert als JSON.
     * Fehlt der Eintrag oder passt er nicht zu diesem Typ, kommt {@code def} zurueck.
     */
    public <T> T get(String key, Class<T> type, T def) {
        synchronized (PhoneStorageImpl.class) {
            JsonElement el = data().get(key);
            if (el == null || el.isJsonNull()) return def;
            try {
                T value = GSON.fromJson(el, type);
                return value != null ? value : def;
            } catch (RuntimeException e) {
                return def;
            }
        }
    }

    /** Wert speichern: Text, Zahl, Ja/Nein, Liste, Record ... {@code null} loescht den Eintrag. */
    public void set(String key, @Nullable Object value) {
        JsonElement el = value == null ? null : GSON.toJsonTree(value);
        synchronized (PhoneStorageImpl.class) {
            JsonObject data = data();
            if (Objects.equals(el, data.get(key))) return;
            if (el == null) data.remove(key);
            else data.add(key, el);
            PhoneStorageImpl.changed(app, perWorld);
        }
    }

    public void remove(String key) {
        set(key, null);
    }

    private JsonObject data() {
        return PhoneStorageImpl.data(app, perWorld);
    }
}
