package dev.blockphone.server.call;

import dev.blockphone.server.PrivacyManager;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.net.MissedCallPayloads;
import dev.blockphone.net.MissedCallPayloads.Caller;
import dev.blockphone.net.MissedCallPayloads.MissedWhileOffline;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import dev.blockphone.net.PacketDistributor;
import org.slf4j.Logger;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Verpasste Anrufe fuer Spieler, die gerade offline sind (oder sich waehrend des Klingelns
 * ausgeloggt haben). Beim naechsten Einloggen kommt eine Mitteilung aufs Handy
 * ("2 verpasste Videoanrufe" von Steve). Gespeichert in der Welt: blockphone/missed_calls.json,
 * hoechstens {@link MissedCallPayloads#MAX_CALLERS} Anrufer pro Spieler, Zahl bis
 * {@link MissedCallPayloads#MAX_COUNT}.
 */
public final class MissedCalls {
    private MissedCalls() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** Derselbe Anrufer beim selben Spieler zaehlt hoechstens alle 10 Sekunden einmal (gegen Spam). */
    private static final long MIN_GAP_MS = 10_000;
    /** Hoechstens so viele offline Spieler mit verpassten Anrufen von einem Anrufer (gegen Spam). */
    private static final int MAX_TARGETS_PER_CALLER = 20;

    private static final class Entry {
        String name;
        int count;
        long last;
    }

    /** Angerufener -> (Anrufer -> Eintrag), aeltester Anrufer zuerst. Schluessel als Text fuer die Datei. */
    private static Map<String, LinkedHashMap<String, Entry>> data;
    private static Path loadedFrom;

    // ------------------------------------------------------------ Eintragen

    /**
     * Anruf an einen offline Spieler (aus CallManager.onRequest). Prueft selbst: Anrufer hat ein Handy,
     * Ziel ist ein anderer Spieler, der schon einmal auf diesem Server war, und hat den Anrufer nicht blockiert.
     */
    public static void callToOffline(ServerPlayer from, UUID target) {
        MinecraftServer server = from.server;
        if (target == null || target.equals(from.getUUID())) return;
        if (server.getPlayerList().getPlayer(target) != null) return; // online: normaler Anruf
        if (!CallManager.hasPhone(from)) return;
        if (!knownPlayer(server, target)) return; // keine ausgedachten Spieler
        if (PrivacyManager.isBlocked(target, from.getUUID())) return; // blockiert: nichts merken
        int targets = 0;
        for (Map.Entry<String, LinkedHashMap<String, Entry>> e : data(server).entrySet()) {
            if (!e.getKey().equals(target.toString()) && e.getValue().containsKey(from.getUUID().toString())) targets++;
        }
        if (targets >= MAX_TARGETS_PER_CALLER) return;
        add(server, target, from.getUUID(), from.getGameProfile().getName());
    }

    /** Jemand hat sich ausgeloggt, waehrend es bei ihm klingelte (aus CallManager.onLogout). */
    static void rangWhileLeaving(MinecraftServer server, UUID target, UUID caller, String callerName) {
        if (caller == null || caller.equals(target)) return;
        if (PrivacyManager.isBlocked(target, caller)) return;
        add(server, target, caller, callerName);
    }

    private static void add(MinecraftServer server, UUID target, UUID caller, String callerName) {
        long now = System.currentTimeMillis();
        LinkedHashMap<String, Entry> mine = data(server).computeIfAbsent(target.toString(), k -> new LinkedHashMap<>());
        Entry e = mine.get(caller.toString());
        if (e != null && now - e.last < MIN_GAP_MS) return;
        if (e == null) {
            e = new Entry();
            mine.put(caller.toString(), e);
            // zu viele Anrufer: den aeltesten vergessen
            Iterator<String> it = mine.keySet().iterator();
            while (mine.size() > MissedCallPayloads.MAX_CALLERS && it.hasNext()) {
                it.next();
                it.remove();
            }
        }
        e.name = callerName;
        e.count = Math.min(e.count + 1, MissedCallPayloads.MAX_COUNT);
        e.last = now;
        save(server);
    }

    /** Spieler, der schon einmal auf diesem Server war (hat eine Spielerdatei). */
    private static boolean knownPlayer(MinecraftServer server, UUID id) {
        return Files.exists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"));
    }

    // ------------------------------------------------------------ Zustellen

    /** Alle gemerkten verpassten Anrufe an den Spieler schicken und vergessen. */
    public static void deliver(ServerPlayer p) {
        Map<String, LinkedHashMap<String, Entry>> all = data(p.server);
        LinkedHashMap<String, Entry> mine = all.get(p.getUUID().toString());
        if (mine == null || mine.isEmpty()) return;
        if (!PacketDistributor.canSend(p, MissedWhileOffline.TYPE)) return; // altes Handy: fuer spaeter aufheben
        all.remove(p.getUUID().toString());
        save(p.server);
        List<Caller> list = new ArrayList<>();
        for (Map.Entry<String, Entry> e : mine.entrySet()) {
            UUID caller;
            try {
                caller = UUID.fromString(e.getKey());
            } catch (IllegalArgumentException ex) {
                continue;
            }
            if (PrivacyManager.isBlocked(p.getUUID(), caller)) continue; // inzwischen blockiert
            list.add(new Caller(caller, e.getValue().name == null ? "?" : e.getValue().name, e.getValue().count));
        }
        if (!list.isEmpty()) PacketDistributor.sendToPlayer(p, new MissedWhileOffline(list));
    }

    /** Nur fuer den Testlauf: wie viele verpasste Anrufe von caller fuer target gemerkt sind. */
    public static int debugCount(MinecraftServer server, UUID target, UUID caller) {
        LinkedHashMap<String, Entry> mine = data(server).get(target.toString());
        Entry e = mine == null ? null : mine.get(caller.toString());
        return e == null ? 0 : e.count;
    }

    /** Nur fuer den Testlauf: einen verpassten Anruf eintragen (ohne Pruefungen). */
    public static void debugAdd(MinecraftServer server, UUID target, UUID caller, String name) {
        add(server, target, caller, name);
        LinkedHashMap<String, Entry> mine = data(server).get(target.toString());
        if (mine != null && mine.get(caller.toString()) != null) mine.get(caller.toString()).last = 0; // Sperre aus
    }

    // ------------------------------------------------------------ Ereignisse

    public static void onLogin(ServerPlayer p) {
        deliver(p);
    }

    public static void onServerStopped() {
        data = null; // naechste Welt liest ihre eigene Datei
        loadedFrom = null;
    }

    // ------------------------------------------------------------ Speichern

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockphone").resolve("missed_calls.json");
    }

    private static Map<String, LinkedHashMap<String, Entry>> data(MinecraftServer server) {
        Path f = file(server);
        if (data != null && f.equals(loadedFrom)) return data;
        data = new HashMap<>();
        loadedFrom = f;
        if (Files.exists(f)) {
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                Type t = new TypeToken<HashMap<String, LinkedHashMap<String, Entry>>>() {}.getType();
                Map<String, LinkedHashMap<String, Entry>> loaded = GSON.fromJson(r, t);
                if (loaded != null) data.putAll(loaded);
            } catch (Exception e) {
                LOG.warn("Blockphone: could not load missed calls ({})", f, e);
            }
        }
        return data;
    }

    private static void save(MinecraftServer server) {
        Path f = file(server);
        try {
            Files.createDirectories(f.getParent());
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                GSON.toJson(data(server), w);
            }
        } catch (Exception e) {
            LOG.warn("Blockphone: could not save missed calls ({})", f, e);
        }
    }
}
