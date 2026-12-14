package dev.mchandy.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Dateien hinter {@link dev.mchandy.api.client.PhoneStorage}. Jede Datei wird einmal gelesen und bleibt im
 * Speicher; Aenderungen gehen gesammelt auf die Platte ({@link #tick}, {@link #flush}).
 */
public final class PhoneStorageImpl {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<Path, JsonObject> OPEN = new HashMap<>();
    private static final Set<Path> CHANGED = new HashSet<>();
    /** Aktuelle Welt. Bleibt nach dem Verlassen stehen, weil Apps erst danach geschlossen werden und dann noch speichern. */
    private static String world;
    private static int ticks;

    private PhoneStorageImpl() {}

    /** Beim Betreten einer Welt / eines Servers. */
    static synchronized void enterWorld() {
        flush();
        OPEN.clear();
        world = worldKey();
    }

    /** Name der aktuellen Welt bzw. des Servers als Dateiname, mit Spielername davor. */
    private static String worldKey() {
        Minecraft mc = Minecraft.getInstance();
        String key;
        if (mc.getSingleplayerServer() != null) {
            // Ordnername statt Anzeigename: zwei Welten koennen gleich heissen
            key = "welt-" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        } else if (mc.getCurrentServer() != null) {
            key = "server-" + mc.getCurrentServer().ip;
        } else {
            key = "unbekannt";
        }
        return (mc.getUser().getName() + "_" + key).replaceAll("[^A-Za-z0-9._-]", "_");
    }

    @Nullable
    private static Path file(ResourceLocation app, boolean perWorld) {
        if (perWorld && world == null) return null;
        Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("config/mchandy/apps").resolve(app.getNamespace());
        return perWorld ? dir.resolve(app.getPath()).resolve(world + ".json") : dir.resolve(app.getPath() + ".json");
    }

    public static synchronized JsonObject data(ResourceLocation app, boolean perWorld) {
        Path f = file(app, perWorld);
        return f == null ? new JsonObject() : OPEN.computeIfAbsent(f, PhoneStorageImpl::read);
    }

    public static synchronized void changed(ResourceLocation app, boolean perWorld) {
        Path f = file(app, perWorld);
        if (f != null) CHANGED.add(f);
    }

    static synchronized void tick() {
        if (++ticks % 20 == 0) flush();
    }

    static synchronized void flush() {
        for (Path f : CHANGED) write(f, OPEN.get(f));
        CHANGED.clear();
    }

    private static JsonObject read(Path f) {
        if (!Files.exists(f)) return new JsonObject();
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            JsonElement el = JsonParser.parseReader(r);
            if (el.isJsonObject()) return el.getAsJsonObject();
            LOG.warn("MC-Handy: App-Daten {} sind kein JSON-Objekt", f);
        } catch (Exception e) {
            LOG.warn("MC-Handy: App-Daten {} konnten nicht gelesen werden", f, e);
        }
        try { // unlesbare Datei aufheben statt ueberschreiben
            Files.copy(f, f.resolveSibling(f.getFileName() + ".kaputt"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            LOG.warn("MC-Handy: Sicherung von {} ging nicht", f, e);
        }
        return new JsonObject();
    }

    /** Erst in eine zweite Datei schreiben, dann tauschen: so bleibt bei einem Absturz nie eine halbe Datei uebrig. */
    private static void write(Path f, @Nullable JsonObject data) {
        if (data == null) return;
        Path tmp = f.resolveSibling(f.getFileName() + ".neu");
        try {
            Files.createDirectories(f.getParent());
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            LOG.warn("MC-Handy: App-Daten {} konnten nicht gespeichert werden", f, e);
        }
    }
}
