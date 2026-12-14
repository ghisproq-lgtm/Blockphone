package dev.mchandy.client.games;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import dev.mchandy.net.GamesPayloads;
import dev.mchandy.net.GamesPayloads.Board;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Rekorde und Bestenliste auf dem Handy.
 * <ul>
 *   <li>Eigene Rekorde pro Spieler in {@code config/mchandy/games.json} (gehen auch ohne Server-Mod).</li>
 *   <li>Bestenliste vom Server (alle sehen dieselbe), solange die App offen ist zwischengespeichert.</li>
 * </ul>
 */
public final class GameScores {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private GameScores() {}

    /** Datei: { "<uuid>": { "falling": 1234, ... } } */
    private static JsonObject local;
    private static final Board[] boards = new Board[GamesPayloads.GAMES];
    private static final long[] requested = new long[GamesPayloads.GAMES];

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("mchandy").resolve("games.json");
    }

    private static JsonObject local() {
        if (local == null) {
            local = new JsonObject();
            Path f = file();
            if (Files.isRegularFile(f)) {
                try {
                    local = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
                } catch (IOException | RuntimeException e) {
                    LOGGER.warn("MC-Handy: Rekorde konnten nicht gelesen werden", e);
                }
            }
        }
        return local;
    }

    private static String me() {
        Minecraft mc = Minecraft.getInstance();
        UUID id = mc.player != null ? mc.player.getUUID() : mc.getUser().getProfileId();
        return id != null ? id.toString() : "local";
    }

    /** Eigener Rekord auf diesem PC. */
    public static int localBest(GameKind kind) {
        JsonObject mine = local().getAsJsonObject(me());
        if (mine == null || !mine.has(kind.key)) return 0;
        try {
            return mine.get(kind.key).getAsInt();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Eigener Rekord: der hoehere aus diesem PC und dem Server. */
    public static int best(GameKind kind) {
        Board b = boards[kind.ordinal()];
        return Math.max(localBest(kind), b != null ? b.myBest() : 0);
    }

    /** Bestenliste vom Server oder null (noch nicht da / Server ohne Handy-Mod). */
    public static Board board(GameKind kind) {
        return boards[kind.ordinal()];
    }

    /** true, wenn der Server eine Bestenliste hat (Handy-Mod mit Spielen auf dem Server). */
    public static boolean serverSupports() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getConnection() != null && mc.getConnection().hasChannel(GamesPayloads.Request.TYPE);
    }

    /** Bestenliste anfragen (hoechstens alle 2 Sekunden pro Spiel). */
    public static void request(GameKind kind) {
        long now = System.currentTimeMillis();
        if (now - requested[kind.ordinal()] < 2000 || !serverSupports()) return;
        requested[kind.ordinal()] = now;
        PacketDistributor.sendToServer(new GamesPayloads.Request(kind.id()));
    }

    /**
     * Runde vorbei: Rekord merken und dem Server melden.
     *
     * @return true, wenn das ein neuer eigener Rekord ist
     */
    public static boolean submit(GameKind kind, int score, int count, int ticks) {
        boolean record = score > 0 && score > best(kind);
        if (score > localBest(kind)) {
            JsonObject mine = local().getAsJsonObject(me());
            if (mine == null) {
                mine = new JsonObject();
                local().add(me(), mine);
            }
            mine.addProperty(kind.key, score);
            save();
        }
        if (score > 0 && serverSupports()) {
            requested[kind.ordinal()] = System.currentTimeMillis();
            PacketDistributor.sendToServer(new GamesPayloads.Submit(kind.id(), score, count, ticks));
        }
        return record;
    }

    private static void save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(local()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("MC-Handy: Rekorde konnten nicht gespeichert werden", e);
        }
    }

    /** Vom Server (Netzwerk-Thread ist schon auf den Haupt-Thread gewechselt). */
    public static void onBoard(Board b) {
        GameKind kind = GameKind.byId(b.game());
        if (kind != null) boards[kind.ordinal()] = b;
    }

    /** Beim Verlassen eines Servers: Liste vergessen (gehoert zum alten Server). */
    static void clearBoards() {
        for (int i = 0; i < boards.length; i++) {
            boards[i] = null;
            requested[i] = 0;
        }
    }
}
