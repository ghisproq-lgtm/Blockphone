package dev.mchandy.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import dev.mchandy.net.Payloads.IncomingMessage;
import dev.mchandy.net.Payloads.IncomingPhoto;
import dev.mchandy.net.PrivacyPayloads.BlockList;
import dev.mchandy.net.PrivacyPayloads.Blocked;
import dev.mchandy.net.PrivacyPayloads.MissedCall;
import dev.mchandy.net.PrivacyPayloads.SetBlocked;
import dev.mchandy.net.PrivacyPayloads.SetDnd;
import dev.mchandy.net.PrivacyPayloads;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
 * <p>Die Blocklisten liegen in config/mchandy/blocked.json (auf dem Server), "Nicht stoeren"
 * meldet der Client bei jedem Einloggen neu.
 */
@EventBusSubscriber(modid = MCHandy.MOD_ID)
public final class PrivacyManager {
    private PrivacyManager() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Set<UUID> DND = new HashSet<>();
    /** Spieler -> (blockierter Spieler -> Name). */
    private static Map<String, LinkedHashMap<String, String>> blocked;

    // ------------------------------------------------------------ Abfragen (fuer CallManager / MessageManager)

    /** true, wenn owner den Spieler other blockiert hat. */
    public static boolean isBlocked(UUID owner, UUID other) {
        Map<String, String> list = data().get(owner.toString());
        return list != null && list.containsKey(other.toString());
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
        if (isBlocked(target.getUUID(), from.getUUID())) return true;
        if (isDnd(target.getUUID())) {
            MissedCall note = new MissedCall(from.getUUID(), from.getGameProfile().getName());
            if (target.connection.hasChannel(note.type())) PacketDistributor.sendToPlayer(target, note);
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
        if (!isBlocked(to, from.getUUID())) return false;
        from.displayClientMessage(Component.translatable("message.mchandy.not_reachable"), true);
        return true;
    }

    /** Fuer liegengebliebene Nachrichten beim Einloggen: von einem inzwischen blockierten Absender? */
    public static boolean blocksPayload(UUID receiver, CustomPacketPayload m) {
        UUID from = m instanceof IncomingMessage im ? im.from() : m instanceof IncomingPhoto ip ? ip.from() : null;
        return from != null && isBlocked(receiver, from);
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
        LinkedHashMap<String, String> list = all.computeIfAbsent(me, k -> new LinkedHashMap<>());
        if (msg.blocked()) {
            if (list.size() >= PrivacyPayloads.MAX_BLOCKED && !list.containsKey(msg.target().toString())) return;
            ServerPlayer target = from.server.getPlayerList().getPlayer(msg.target());
            String name = target != null ? target.getGameProfile().getName() : msg.name().strip();
            list.put(msg.target().toString(), name.isEmpty() ? "?" : name);
        } else {
            list.remove(msg.target().toString());
            if (list.isEmpty()) all.remove(me);
        }
        save();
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
        if (p.connection.hasChannel(msg.type())) PacketDistributor.sendToPlayer(p, msg);
    }

    // ------------------------------------------------------------ Ereignisse

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sendList(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        DND.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DND.clear();
        blocked = null; // naechster Server/naechste Welt liest die Datei neu
    }

    // ------------------------------------------------------------ Speichern

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("mchandy/blocked.json");
    }

    private static Map<String, LinkedHashMap<String, String>> data() {
        if (blocked != null) return blocked;
        blocked = new HashMap<>();
        Path f = file();
        if (Files.exists(f)) {
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                Type t = new TypeToken<HashMap<String, LinkedHashMap<String, String>>>() {}.getType();
                Map<String, LinkedHashMap<String, String>> loaded = GSON.fromJson(r, t);
                if (loaded != null) blocked.putAll(loaded);
            } catch (Exception e) {
                LOG.warn("MC-Handy: Blockliste konnte nicht geladen werden ({})", f, e);
            }
        }
        return blocked;
    }

    private static void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                GSON.toJson(data(), w);
            }
        } catch (Exception e) {
            LOG.warn("MC-Handy: Blockliste konnte nicht gespeichert werden ({})", f, e);
        }
    }
}
