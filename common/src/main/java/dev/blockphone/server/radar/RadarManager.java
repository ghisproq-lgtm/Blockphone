package dev.blockphone.server.radar;

import dev.blockphone.server.SavedTags;
import dev.blockphone.server.PrivacyManager;
import dev.blockphone.server.PhoneAdvancements;
import dev.blockphone.LocationVisibility;
import dev.blockphone.Blockphone;
import dev.blockphone.api.PhoneServerApi;
import dev.blockphone.net.RadarPayloads;
import dev.blockphone.net.RadarPayloads.Answer;
import dev.blockphone.net.RadarPayloads.Incoming;
import dev.blockphone.net.RadarPayloads.Moved;
import dev.blockphone.net.RadarPayloads.Outgoing;
import dev.blockphone.net.RadarPayloads.Share;
import dev.blockphone.net.RadarPayloads.Spot;
import dev.blockphone.net.RadarPayloads.State;
import dev.blockphone.net.RadarPayloads.Stop;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import dev.blockphone.net.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Radar-App: Wer teilt seinen Standort mit wem. Der Server ist die Wahrheit.
 *
 * <ul>
 *   <li>Gespeichert wird in der Welt (Datei {@code data/blockphone_radar.dat}), ueberlebt also Ausloggen und Neustart.</li>
 *   <li>Einmal pro Sekunde wird geprueft, wer sich bewegt hat (mehr als 1 Block). Nur dann bekommen die
 *       Empfaenger einen neuen Ort, gesammelt in einer Nachricht pro Empfaenger.</li>
 *   <li>Orte gehen nur an Spieler, mit denen geteilt wird und die das nicht ausgeblendet haben.</li>
 *   <li>Beim Schleichen bleibt die Freigabe bestehen, der Ort wird auch offline vergessen.</li>
 *   <li>Ablaufzeiten sind echte Zeit (Uhr des Servers, Millisekunden), laufen also auch weiter, wenn der Server aus ist.</li>
 * </ul>
 */
public final class RadarManager {
    private RadarManager() {}

    public static final ResourceLocation APP_ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "radar");

    /** So oft wird nach Bewegungen geschaut (Ticks). */
    private static final int CHECK_EVERY = 20;
    /** Ab so viel Bewegung (Bloecke, zum Quadrat) geht ein neuer Ort raus. */
    private static final double MIN_MOVE_SQR = 1.0;
    /** Hoechstens so viele Leute, mit denen einer gleichzeitig teilt. */
    private static final int MAX_SHARES = 64;
    private static final long MIN_REFRESH_MS = 1000;

    /** Sharer, deren Ort seit dem Einloggen schon rausging (sonst einmal "online" melden). */
    private static final Set<UUID> LIVE = new HashSet<>();
    private static final Map<UUID, Long> LAST_REFRESH = new HashMap<>();

    // ------------------------------------------------------------ gespeicherte Daten

    static final class ShareEntry {
        final UUID from, to;
        String toName;
        long start, end; // end = RadarPayloads.LIVE oder Zeitpunkt in Millisekunden
        boolean hidden, unseen;

        ShareEntry(UUID from, UUID to, String toName, long start, long end) {
            this.from = from;
            this.to = to;
            this.toName = toName;
            this.start = start;
            this.end = end;
        }
    }

    /** Letzter bekannter Ort eines Spielers, der etwas teilt. */
    static final class Known {
        String name;
        ResourceLocation dim;
        double x, y, z;
        long time;

        Known(String name, ResourceLocation dim, double x, double y, double z, long time) {
            this.name = name;
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
        }
    }

    static final class Data extends SavedData {
        /** von -> (an -> Teilen) */
        final Map<UUID, Map<UUID, ShareEntry>> byFrom = new LinkedHashMap<>();
        final Map<UUID, Known> spots = new HashMap<>();

        /** Datei von vor Version 0.2.0: Zeiten sind noch Spielticks (siehe {@link #toRealTime}). */
        boolean oldTicks;

        /** Alte Zeiten einmalig umrechnen: 1 Tick = 50 Millisekunden ab jetzt. */
        void toRealTime(long gameTime) {
            long zero = System.currentTimeMillis() - gameTime * 50;
            for (Map<UUID, ShareEntry> m : byFrom.values()) {
                for (ShareEntry e : m.values()) {
                    e.start = zero + e.start * 50;
                    if (e.end != RadarPayloads.LIVE) e.end = zero + e.end * 50;
                }
            }
            for (Known k : spots.values()) k.time = zero + k.time * 50;
            oldTicks = false;
            setDirty();
        }

//? if <26.4 {
        static Data load(CompoundTag tag, HolderLookup.Provider lookup) {
            return load(tag);
        }

//?}
        static Data load(CompoundTag tag) {
            Data d = new Data();
            d.oldTicks = !SavedTags.getBoolean(tag, "realTime");
            ListTag shares = SavedTags.getList(tag, "shares", Tag.TAG_COMPOUND);
            for (int i = 0; i < shares.size(); i++) {
                CompoundTag s = SavedTags.getCompound(shares, i);
                if (!SavedTags.hasUUID(s, "from") || !SavedTags.hasUUID(s, "to")) continue;
                ShareEntry e = new ShareEntry(SavedTags.getUUID(s, "from"), SavedTags.getUUID(s, "to"), SavedTags.getString(s, "toName"),
                        SavedTags.getLong(s, "start"), SavedTags.getLong(s, "end"));
                e.hidden = SavedTags.getBoolean(s, "hidden");
                e.unseen = SavedTags.getBoolean(s, "unseen");
                d.byFrom.computeIfAbsent(e.from, k -> new LinkedHashMap<>()).put(e.to, e);
            }
            ListTag spots = SavedTags.getList(tag, "spots", Tag.TAG_COMPOUND);
            for (int i = 0; i < spots.size(); i++) {
                CompoundTag s = SavedTags.getCompound(spots, i);
                ResourceLocation dim = ResourceLocation.tryParse(SavedTags.getString(s, "dim"));
                if (!SavedTags.hasUUID(s, "id") || dim == null) continue;
                d.spots.put(SavedTags.getUUID(s, "id"), new Known(SavedTags.getString(s, "name"), dim,
                        SavedTags.getDouble(s, "x"), SavedTags.getDouble(s, "y"), SavedTags.getDouble(s, "z"), SavedTags.getLong(s, d.oldTicks ? "tick" : "time")));
            }
            return d;
        }

//? if >=26.4 {
/*        private CompoundTag writeTag() {
            return writeTag(new CompoundTag());
        }
*///?} else {
        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            return writeTag(tag);
        }
//?}

        private CompoundTag writeTag(CompoundTag tag) {
            ListTag shares = new ListTag();
            for (Map<UUID, ShareEntry> m : byFrom.values()) {
                for (ShareEntry e : m.values()) {
                    CompoundTag s = new CompoundTag();
                    SavedTags.putUUID(s, "from", e.from);
                    SavedTags.putUUID(s, "to", e.to);
                    s.putString("toName", e.toName);
                    s.putLong("start", e.start);
                    s.putLong("end", e.end);
                    s.putBoolean("hidden", e.hidden);
                    s.putBoolean("unseen", e.unseen);
                    shares.add(s);
                }
            }
            tag.put("shares", shares);
            ListTag list = new ListTag();
            for (Map.Entry<UUID, Known> en : spots.entrySet()) {
                Known k = en.getValue();
                CompoundTag s = new CompoundTag();
                SavedTags.putUUID(s, "id", en.getKey());
                s.putString("name", k.name);
                s.putString("dim", k.dim.toString());
                s.putDouble("x", k.x);
                s.putDouble("y", k.y);
                s.putDouble("z", k.z);
                s.putLong("time", k.time);
                list.add(s);
            }
            tag.put("spots", list);
            tag.putBoolean("realTime", true);
            return tag;
        }

        ShareEntry get(UUID from, UUID to) {
            Map<UUID, ShareEntry> m = byFrom.get(from);
            return m == null ? null : m.get(to);
        }

        void remove(ShareEntry e) {
            Map<UUID, ShareEntry> m = byFrom.get(e.from);
            if (m == null) return;
            m.remove(e.to);
            if (m.isEmpty()) {
                byFrom.remove(e.from);
                spots.remove(e.from); // teilt mit niemandem mehr: Ort vergessen
            }
            setDirty();
        }
    }

//? if >=26.4 {
/*    private static final net.minecraft.world.level.saveddata.SavedDataType<Data> FACTORY =
            new net.minecraft.world.level.saveddata.SavedDataType<>(net.minecraft.resources.Identifier.withDefaultNamespace("blockphone_radar"),
                    Data::new, CompoundTag.CODEC.xmap(Data::load, Data::writeTag),
                    net.minecraft.util.datafix.DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
*///?} else {
    private static final SavedData.Factory<Data> FACTORY = new SavedData.Factory<>(Data::new, Data::load, null);
//?}

    private static Data data(MinecraftServer server) {
//? if >=26.4 {
/*        dev.blockphone.server.WorldUpgrade.run(server);
        Data d = server.overworld().getDataStorage().computeIfAbsent(FACTORY);
*///?} else {
        Data d = server.overworld().getDataStorage().computeIfAbsent(FACTORY, "blockphone_radar");
//?}
        if (d.oldTicks) d.toRealTime(server.overworld().getGameTime());
        return d;
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    // Alte Welten koennen noch Freigaben zwischen blockierten Spielern enthalten.
    public static void removeBlockedShares(MinecraftServer server) {
        Data d = data(server);
        List<ShareEntry> stale = new ArrayList<>();
        for (var shares : d.byFrom.values()) {
            for (ShareEntry e : shares.values()) {
                if (PrivacyManager.eitherBlocked(e.from, e.to)) stale.add(e);
            }
        }
        stale.forEach(d::remove);
    }

    public static void onBlock(ServerPlayer player, UUID other) {
        Data d = data(player.server);
        ShareEntry outgoing = d.get(player.getUUID(), other);
        ShareEntry incoming = d.get(other, player.getUUID());
        if (outgoing == null && incoming == null) return;
        if (outgoing != null) d.remove(outgoing);
        if (incoming != null) d.remove(incoming);
        sendState(player);
        sendState(player.server.getPlayerList().getPlayer(other));
    }

    // ------------------------------------------------------------ vom Client

    public static void onShare(ServerPlayer from, Share msg) {
        MinecraftServer server = from.server;
        if (msg.target().equals(from.getUUID())) return;
        if (PrivacyManager.eitherBlocked(from.getUUID(), msg.target())) return;
        if (!PhoneServerApi.hasPhone(from)) return; // nur mit Handy
        ServerPlayer target = server.getPlayerList().getPlayer(msg.target());
        Data d = data(server);
        ShareEntry e = d.get(from.getUUID(), msg.target());
        if (target == null && e == null) return; // neue Leute nur, wenn sie gerade online sind
        long now = now();
        long end;
        if (msg.duration() == RadarPayloads.LIVE) {
            end = RadarPayloads.LIVE;
        } else if (msg.duration() > 0) {
            end = now + Math.min(msg.duration(), RadarPayloads.MAX_DURATION);
        } else {
            return;
        }

        boolean isNew = e == null;
        if (isNew) {
            Map<UUID, ShareEntry> mine = d.byFrom.computeIfAbsent(from.getUUID(), k -> new LinkedHashMap<>());
            if (mine.size() >= MAX_SHARES) return;
            e = new ShareEntry(from.getUUID(), msg.target(), target.getGameProfile().getName(), now, end);
            mine.put(msg.target(), e);
        } else {
            e.end = end;
            e.start = now;
            if (target != null) e.toName = target.getGameProfile().getName();
        }
        boolean visibilityChanged = syncVisibility(d, from, now);
        if (!visibilityChanged && !LocationVisibility.sneaking(from)) remember(d, from, now);
        d.setDirty();
        PhoneAdvancements.award(from, PhoneAdvancements.SHARE_LOCATION);

        if (isNew) {
            if (target != null && PacketDistributor.canSend(target, State.TYPE)) {
                PhoneServerApi.notify(target, APP_ID, from.getGameProfile().getName(), "radar.blockphone.notify_shared");
            } else {
                e.unseen = true; // Mitteilung beim naechsten Einloggen
            }
        }
        sendState(from);
        if (visibilityChanged) {
            for (UUID id : d.byFrom.get(from.getUUID()).keySet()) sendState(server.getPlayerList().getPlayer(id));
        } else if (target != null) sendState(target);
    }

    public static void onStop(ServerPlayer from, Stop msg) {
        Data d = data(from.server);
        ShareEntry e = d.get(from.getUUID(), msg.target());
        if (e == null) return;
        d.remove(e);
        sendState(from);
        sendState(from.server.getPlayerList().getPlayer(msg.target()));
    }

    public static void onAnswer(ServerPlayer me, Answer msg) {
        Data d = data(me.server);
        ShareEntry e = d.get(msg.sharer(), me.getUUID());
        if (e == null) return;
        ServerPlayer sharer = me.server.getPlayerList().getPlayer(msg.sharer());
        switch (msg.action()) {
            case Answer.DECLINE -> {
                d.remove(e);
                if (sharer != null) {
                    PhoneServerApi.notify(sharer, APP_ID, me.getGameProfile().getName(), "radar.blockphone.notify_declined");
                    sendState(sharer);
                }
            }
            case Answer.HIDE -> e.hidden = true;
            case Answer.SHOW -> e.hidden = false;
            default -> { return; }
        }
        d.setDirty();
        sendState(me);
    }

    public static void onRefresh(ServerPlayer p) {
        long ms = System.currentTimeMillis();
        Long last = LAST_REFRESH.get(p.getUUID());
        if (last != null && ms - last < MIN_REFRESH_MS) return;
        LAST_REFRESH.put(p.getUUID(), ms);
        sendState(p);
    }

    // ------------------------------------------------------------ Liste schicken

    private static boolean online(MinecraftServer server, UUID id, UUID leaving) {
        return !id.equals(leaving) && server.getPlayerList().getPlayer(id) != null;
    }

    private static void sendState(ServerPlayer p) {
        sendState(p, null);
    }

    /** Die ganze Liste an p. leaving = Spieler, der gerade ausloggt (zaehlt schon als offline), oder null. */
    private static void sendState(ServerPlayer p, UUID leaving) {
        if (p == null || !PacketDistributor.canSend(p, State.TYPE)) return;
        MinecraftServer server = p.server;
        Data d = data(server);
        UUID me = p.getUUID();
        List<Incoming> in = new ArrayList<>();
        for (Map<UUID, ShareEntry> m : d.byFrom.values()) {
            ShareEntry e = m.get(me);
            if (e == null || PrivacyManager.eitherBlocked(e.from, me)) continue;
            Known k = d.spots.get(e.from);
            ServerPlayer source = server.getPlayerList().getPlayer(e.from);
            if (k == null || (source != null && LocationVisibility.sneaking(source))) continue;
            Spot spot = e.hidden ? null
                    : new Spot(k.dim, k.x, k.y, k.z, k.time, online(server, e.from, leaving));
            in.add(new Incoming(e.from, k.name, e.start, e.end, e.hidden, spot));
        }
        List<Outgoing> out = new ArrayList<>();
        Map<UUID, ShareEntry> mine = d.byFrom.get(me);
        if (mine != null) {
            for (ShareEntry e : mine.values()) {
                out.add(new Outgoing(e.to, e.toName, e.start, e.end, online(server, e.to, leaving)));
            }
        }
        PacketDistributor.sendToPlayer(p, new State(now(), in, out));
    }

    /** Ohne Ort fehlt der Spieler in der Empfaengerliste. Die Freigabe und ihre Frist bleiben erhalten. */
    private static boolean syncVisibility(Data d, ServerPlayer p, long now) {
        UUID id = p.getUUID();
        if (LocationVisibility.sneaking(p)) {
            if (d.spots.remove(id) == null) return false;
            d.setDirty();
        } else {
            if (d.spots.containsKey(id)) return false;
            remember(d, p, now);
        }
        return true;
    }

    /** Aktuellen Ort eines Spielers merken. */
    private static Known remember(Data d, ServerPlayer p, long now) {
        Known k = d.spots.get(p.getUUID());
        ResourceLocation dim = p.level().dimension().location();
        if (k == null) {
            k = new Known(p.getGameProfile().getName(), dim, p.getX(), p.getY(), p.getZ(), now);
            d.spots.put(p.getUUID(), k);
        } else {
            k.name = p.getGameProfile().getName();
            k.dim = dim;
            k.x = p.getX();
            k.y = p.getY();
            k.z = p.getZ();
            k.time = now;
        }
        d.setDirty();
        return k;
    }

    // ------------------------------------------------------------ Ereignisse

    public static void onServerTick(MinecraftServer server) {
        Data d = data(server);
        if (d.byFrom.isEmpty()) return;
        long now = now();
        boolean checkMovement = server.getTickCount() % CHECK_EVERY == 0;
        Set<UUID> changed = new HashSet<>();
        // Schleichen und Aufstehen auch ohne Bewegung erkennen. Eine neue Liste entfernt alte Punkte.
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Map<UUID, ShareEntry> mine = d.byFrom.get(p.getUUID());
            if (mine != null && syncVisibility(d, p, now)) changed.addAll(mine.keySet());
        }
        if (!checkMovement) {
            for (UUID id : changed) sendState(server.getPlayerList().getPlayer(id));
            return;
        }

        // 1. Abgelaufenes entfernen
        List<ShareEntry> expired = new ArrayList<>();
        for (Map<UUID, ShareEntry> m : d.byFrom.values()) {
            for (ShareEntry e : m.values()) {
                if (e.end != RadarPayloads.LIVE && e.end <= now) expired.add(e);
            }
        }
        for (ShareEntry e : expired) {
            d.remove(e);
            changed.add(e.from);
            changed.add(e.to);
        }

        // 2. Wer hat sich bewegt? Pro Empfaenger eine Nachricht sammeln.
        Map<ServerPlayer, Moved> batches = new HashMap<>();
        for (Iterator<Map.Entry<UUID, Map<UUID, ShareEntry>>> it = d.byFrom.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Map<UUID, ShareEntry>> en = it.next();
            ServerPlayer sharer = server.getPlayerList().getPlayer(en.getKey());
            if (sharer == null || LocationVisibility.sneaking(sharer)) continue;
            Known k = d.spots.get(en.getKey());
            ResourceLocation dim = sharer.level().dimension().location();
            boolean moved = k == null || !LIVE.contains(en.getKey()) || !k.dim.equals(dim)
                    || sharer.distanceToSqr(k.x, k.y, k.z) > MIN_MOVE_SQR;
            if (!moved) continue;
            k = remember(d, sharer, now);
            LIVE.add(en.getKey());
            Spot spot = new Spot(k.dim, k.x, k.y, k.z, k.time, true);
            for (ShareEntry e : en.getValue().values()) {
                if (e.hidden || PrivacyManager.eitherBlocked(e.from, e.to)) continue;
                ServerPlayer to = server.getPlayerList().getPlayer(e.to);
                if (to == null || changed.contains(e.to) || !PacketDistributor.canSend(to, Moved.TYPE)) continue;
                Moved batch = batches.computeIfAbsent(to, x -> new Moved(new ArrayList<>(), new ArrayList<>()));
                if (batch.who().size() >= RadarPayloads.MAX_ENTRIES) continue;
                batch.who().add(e.from);
                batch.spots().add(spot);
            }
        }
        for (Map.Entry<ServerPlayer, Moved> b : batches.entrySet()) PacketDistributor.sendToPlayer(b.getKey(), b.getValue());
        for (UUID id : changed) sendState(server.getPlayerList().getPlayer(id));
    }

    public static void onLogin(ServerPlayer p) {
        MinecraftServer server = p.server;
        Data d = data(server);
        LIVE.remove(p.getUUID());
        sendState(p);
        // Mitteilungen fuer Teilen, das waehrend der Abwesenheit begonnen hat
        for (Map<UUID, ShareEntry> m : d.byFrom.values()) {
            ShareEntry e = m.get(p.getUUID());
            if (e == null || PrivacyManager.eitherBlocked(e.from, e.to)) continue;
            if (e.unseen && PacketDistributor.canSend(p, State.TYPE)) {
                e.unseen = false;
                d.setDirty();
                Known k = d.spots.get(e.from);
                PhoneServerApi.notify(p, APP_ID, k != null ? k.name : "?", "radar.blockphone.notify_shared");
            }
            sendState(server.getPlayerList().getPlayer(e.from)); // "online" bei denen, die mit mir teilen
        }
    }

    public static void onLogout(ServerPlayer p) {
        MinecraftServer server = p.server;
        LAST_REFRESH.remove(p.getUUID());
        LIVE.remove(p.getUUID());
        Data d = data(server);
        Map<UUID, ShareEntry> mine = d.byFrom.get(p.getUUID());
        if (mine != null) {
            // Beim Ausloggen im Schleichen weder den letzten noch den aktuellen Ort preisgeben.
            if (LocationVisibility.sneaking(p)) syncVisibility(d, p, now());
            else remember(d, p, now());
            for (ShareEntry e : mine.values()) {
                ServerPlayer to = server.getPlayerList().getPlayer(e.to);
                if (to != p) sendState(to, p.getUUID());
            }
        }
        for (Map<UUID, ShareEntry> m : d.byFrom.values()) {
            ShareEntry e = m.get(p.getUUID());
            if (e == null) continue;
            ServerPlayer sharer = server.getPlayerList().getPlayer(e.from);
            if (sharer != null && sharer != p) {
                // "offline" bei denen, die mit mir teilen (ich bin beim Ausloggen noch in der Liste)
                sendState(sharer, p.getUUID());
            }
        }
    }

    public static void onServerStopped() {
        LIVE.clear();
        LAST_REFRESH.clear();
    }
}
