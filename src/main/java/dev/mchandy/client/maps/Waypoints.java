package dev.mchandy.client.maps;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Eigene Markierungen der Maps-App. Nur auf diesem Rechner gespeichert, pro Welt bzw. Server:
 * config/mchandy/maps/&lt;spieler&gt;_&lt;welt-oder-server&gt;.json
 */
public final class Waypoints {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Farben zum Auswaehlen. */
    static final int[] COLORS = {0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF0A84FF, 0xFFAF52DE};

    public static final class Waypoint {
        public String name = "";
        public int x, y, z;
        public String dim = "minecraft:overworld";
        public int color = COLORS[0];

        boolean in(ResourceKey<Level> dimension) {
            return dimension.location().toString().equals(dim);
        }
    }

    private static List<Waypoint> list;
    private static Path file;

    private Waypoints() {}

    static List<Waypoint> all() {
        if (list == null) load();
        return list;
    }

    static Waypoint add(String name, int x, int y, int z, ResourceKey<Level> dim) {
        Waypoint w = new Waypoint();
        w.name = name;
        w.x = x;
        w.y = y;
        w.z = z;
        w.dim = dim.location().toString();
        w.color = COLORS[all().size() % COLORS.length];
        all().add(w);
        save();
        return w;
    }

    static void remove(Waypoint w) {
        all().remove(w);
        save();
    }

    /** Beim Betreten einer Welt / eines Servers. */
    public static void load() {
        Minecraft mc = Minecraft.getInstance();
        String key;
        if (mc.getSingleplayerServer() != null) {
            key = "welt-" + mc.getSingleplayerServer().getWorldData().getLevelName();
        } else if (mc.getCurrentServer() != null) {
            key = "server-" + mc.getCurrentServer().ip;
        } else {
            key = "unbekannt";
        }
        key = key.replaceAll("[^A-Za-z0-9._-]", "_");
        String player = mc.getUser().getName().replaceAll("[^A-Za-z0-9._-]", "_");
        file = mc.gameDirectory.toPath().resolve("config/mchandy/maps/" + player + "_" + key + ".json");
        list = new ArrayList<>();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                Type t = new TypeToken<List<Waypoint>>() {}.getType();
                List<Waypoint> loaded = GSON.fromJson(r, t);
                if (loaded != null) {
                    for (Waypoint w : loaded) if (w != null && w.dim != null) list.add(w);
                }
            } catch (Exception e) {
                LOG.warn("MC-Handy: Karten-Markierungen konnten nicht geladen werden ({})", file, e);
            }
        }
    }

    public static void save() {
        if (file == null || list == null) return;
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(list, w);
            }
        } catch (Exception e) {
            LOG.warn("MC-Handy: Karten-Markierungen konnten nicht gespeichert werden", e);
        }
    }

    public static void unload() {
        save();
        list = null;
        file = null;
    }
}
