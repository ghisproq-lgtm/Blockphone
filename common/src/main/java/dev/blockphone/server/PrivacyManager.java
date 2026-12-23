package dev.blockphone.server;

import dev.blockphone.JsonFiles;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.net.Payloads.IncomingMessage;
import dev.blockphone.net.Payloads.IncomingPhoto;
import dev.blockphone.net.PrivacyPayloads.BlockList;
import dev.blockphone.net.PrivacyPayloads.Blocked;
import dev.blockphone.net.PrivacyPayloads.MissedCall;
import dev.blockphone.net.PrivacyPayloads.SetBlocked;
import dev.blockphone.net.PrivacyPayloads.SetDnd;
import dev.blockphone.net.PrivacyPayloads;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import dev.blockphone.net.PacketDistributor;
import org.slf4j.Logger;

import java.lang.reflect.Type;
import java.nio.file.Files;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "Nicht stoeren" und blockierte Spieler auf dem Server. Der Server entscheidet: wer blockiert ist,
 * kann nicht anrufen, keine Nachrichten oder Fotos schicken und einen nicht in Gruppenanrufe holen.
 * Blockierte bekommen nur "Nicht erreichbar" zu sehen.
 *
 * <p>Die Blocklisten liegen im blockphone-Ordner der jeweiligen Welt, "Nicht stoeren"
 * meldet der Client bei jedem Einloggen neu.
 */
public final class PrivacyManager {
    private PrivacyManager() {}

    private static final Logger LOG = LogUtils.getLogger();

    private static final Set<UUID> DND = new HashSet<>();
    /** Spieler -> (blockierter Spieler -> Name). */
    private static Map<String, LinkedHashMap<String, String>> blocked;

    private static Path worldFile;
    private static boolean dirty;
    private static long retryAt;
    // Unveraenderliche Sicht fuer den Voice-Chat-Thread. Nur bei Aenderungen ersetzen.
    private static volatile Map<UUID, Set<UUID>> policy = Map.of();

    private static void publishPolicy() {
        Map<UUID, Set<UUID>> next = new HashMap<>();
        for (var entry : data().entrySet()) {
            if (entry.getValue() == null) continue;
            try {
                UUID owner = UUID.fromString(entry.getKey());
                Set<UUID> others = new HashSet<>();
                for (String id : entry.getValue().keySet()) {
                    try { others.add(UUID.fromString(id)); } catch (IllegalArgumentException ignored) {}
                }
                if (!others.isEmpty()) next.put(owner, Set.copyOf(others));
            } catch (IllegalArgumentException ignored) {}
        }
        policy = Map.copyOf(next);
    }

    // ------------------------------------------------------------ Abfragen (fuer CallManager / MessageManager)

    /** true, wenn owner den Spieler other blockiert hat. */
    public static boolean isBlocked(UUID owner, UUID other) {
        return policy.getOrDefault(owner, Set.of()).contains(other);
    }

    /** true, wenn einer der beiden den anderen blockiert hat. */
    public static boolean eitherBlocked(UUID a, UUID b) {
        return isBlocked(a, b) || isBlocked(b, a);
    }

    public static boolean isDnd(UUID player) {
        return DND.contains(player);
    }

    /**
     * Darf from den Spieler target gerade anrufen (oder in einen Anruf holen)? Nein, wenn target from
     * blockiert hat oder "Nicht stoeren" an hat. Bei "Nicht stoeren" bekommt target still einen
     * verpassten Anruf in die Mitteilungen.
     * @return true = abweisen (der Anrufer sieht "Nicht erreichbar")
     */
    public static boolean refusesCall(ServerPlayer from, ServerPlayer target) {
        if (eitherBlocked(target.getUUID(), from.getUUID())) return true;
        if (isDnd(target.getUUID())) {
            MissedCall note = new MissedCall(from.getUUID(), from.getGameProfile().getName());
            if (PacketDistributor.canSend(target, note.type())) PacketDistributor.sendToPlayer(target, note);
            return true;
        }
        return false;
    }

    /** true, wenn target mit irgendwem aus members gegenseitig blockiert ist (dann nicht in denselben Anruf). */
    public static boolean blockedWithAny(UUID target, Collection<UUID> members) {
        for (UUID m : members) if (!m.equals(target) && eitherBlocked(target, m)) return true;
        return false;
    }

    /**
     * Nachricht oder Foto von from an to: true = nicht zustellen. Der Absender sieht dann
     * nur "Nicht erreichbar".
     */
    public static boolean refusesMessage(ServerPlayer from, UUID to) {
        if (!eitherBlocked(to, from.getUUID())) return false;
        //? if >=26.4 {
        /*from.sendOverlayMessage(Component.translatable("message.blockphone.not_reachable"));
        *///?} else {
        from.displayClientMessage(Component.translatable("message.blockphone.not_reachable"), true);
        //?}
        return true;
    }

    /** Fuer liegengebliebene Nachrichten beim Einloggen: von einem inzwischen blockierten Absender? */
    public static boolean blocksPayload(UUID receiver, CustomPacketPayload m) {
        UUID from = m instanceof IncomingMessage im ? im.from() : m instanceof IncomingPhoto ip ? ip.from() : null;
        return from != null && eitherBlocked(receiver, from);
    }

    // ------------------------------------------------------------ Nachrichten vom Client

    public static void onDnd(ServerPlayer from, SetDnd msg) {
        if (msg.on()) DND.add(from.getUUID());
        else DND.remove(from.getUUID());
    }

    public static void onSetBlocked(ServerPlayer from, SetBlocked msg) {
        if (msg.target().equals(from.getUUID())) return;
        String me = from.getUUID().toString();
        Map<String, LinkedHashMap<String, String>> all = data();
        LinkedHashMap<String, String> list = all.get(me);
        if (msg.blocked()) {
            if (list == null) { list = new LinkedHashMap<>(); all.put(me, list); }
            if (list.size() >= PrivacyPayloads.MAX_BLOCKED && !list.containsKey(msg.target().toString())) return;
            ServerPlayer target = from.server.getPlayerList().getPlayer(msg.target());
            String name = target != null ? target.getGameProfile().getName() : msg.name().strip();
            String normalized = name.isEmpty() ? "?" : name;
            if (normalized.equals(list.put(msg.target().toString(), normalized))) return;
        } else {
            if (list == null || list.remove(msg.target().toString()) == null) return;
            if (list.isEmpty()) all.remove(me);
        }
        publishPolicy();
        dirty = true;
        if (msg.blocked()) dev.blockphone.server.radar.RadarManager.onBlock(from, msg.target());
        sendList(from);
    }

    private static void sendList(ServerPlayer p) {
        List<Blocked> list = new ArrayList<>();
        Map<String, String> mine = data().get(p.getUUID().toString());
        if (mine != null) {
            for (var e : mine.entrySet()) {
                try {
                    list.add(new Blocked(UUID.fromString(e.getKey()), e.getValue()));
                } catch (IllegalArgumentException ignored) {
                    // kaputter Eintrag in der Datei
                }
            }
        }
        BlockList msg = new BlockList(list);
        if (PacketDistributor.canSend(p, msg.type())) PacketDistributor.sendToPlayer(p, msg);
    }

    // ------------------------------------------------------------ Ereignisse

    public static void onLogin(ServerPlayer p) {
        sendList(p);
    }

    public static void onLogout(ServerPlayer p) {
        DND.remove(p.getUUID());
    }

    public static void onServerStopped() {
        flush();
        DND.clear();
        blocked = null;
        worldFile = null;
        policy = Map.of();
        dirty = false;
        retryAt = 0;
    }

    // Vor dem Zustellen wartender Nachrichten und Anrufe die Regeln der Welt laden.
    public static void enterWorld(MinecraftServer server) {
        Path f = server.getWorldPath(LevelResource.ROOT).resolve("blockphone/blocked.json");
        if (f.equals(worldFile)) return;
        onServerStopped();
        worldFile = f;
        blocked = new HashMap<>();
        Path source = f;
        if (Files.notExists(f)) {
            // Altdaten als Ausgangspunkt uebernehmen, ohne die globale Datei zu veraendern.
            source = dev.blockphone.Platform.configDir().resolve("blockphone/blocked.json");
        }
        if (!Files.notExists(source)) {
            try {
                Type t = new TypeToken<HashMap<String, LinkedHashMap<String, String>>>() {}.getType();
                Map<String, LinkedHashMap<String, String>> loaded = JsonFiles.read(source, t);
                blocked.putAll(loaded);
                dirty = !source.equals(f);
            } catch (Exception e) {
                LOG.warn("Blockphone: could not load block list ({})", source, e);
            }
        }
        publishPolicy();
        dev.blockphone.server.radar.RadarManager.removeBlockedShares(server);
    }

    private static Map<String, LinkedHashMap<String, String>> data() {
        if (blocked == null) throw new IllegalStateException("Block list not initialized");
        return blocked;
    }

    // Mehrere Aenderungen innerhalb einer Sekunde zusammenfassen.
    public static void onServerTick() {
        long now = System.nanoTime();
        if (dirty && (retryAt == 0 || now - retryAt >= 0)) {
            retryAt = now + 1_000_000_000L;
            flush();
        }
    }

    private static void flush() {
        if (!dirty || worldFile == null) return;
        try {
            JsonFiles.write(worldFile, data());
            dirty = false;
        } catch (Exception e) {
            LOG.warn("Blockphone: could not save block list ({})", worldFile, e);
        }
    }
}
