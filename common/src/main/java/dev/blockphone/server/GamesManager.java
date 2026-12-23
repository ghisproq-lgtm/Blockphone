package dev.blockphone.server;

import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import dev.blockphone.net.GamesPayloads;
import dev.blockphone.net.GamesPayloads.Board;
import dev.blockphone.net.GamesPayloads.Request;
import dev.blockphone.net.GamesPayloads.Row;
import dev.blockphone.net.GamesPayloads.Submit;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import dev.blockphone.net.PacketDistributor;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bestenliste der Spiele-App auf dem Server. Jeder Spieler hat pro Spiel einen Rekord, alle sehen
 * dieselbe Liste (die besten {@link GamesPayloads#TOP}). Gespeichert in der Welt
 * ({@code data/blockphone_games.dat}), ueberlebt also Neustarts.
 *
 * <p>Der Server rechnet die Spiele nicht nach, er prueft nur grob, ob eine Punktzahl in der
 * gemeldeten Spielzeit ueberhaupt moeglich ist (siehe {@link #plausible}).
 */
public final class GamesManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Hoechstens eine Meldung pro Sekunde und Spieler. */
    private static final int MIN_TICKS_BETWEEN_SUBMITS = 20;
    /** Laengste Runde, die angenommen wird: 12 Stunden reine Spielzeit. */
    private static final int MAX_TICKS = 20 * 60 * 60 * 12;

    private GamesManager() {}

    static final class Entry {
        String name;
        int score;
        int count;
        int ticks;
        long when;

        Entry(String name, int score, int count, int ticks, long when) {
            this.name = name;
            this.score = score;
            this.count = count;
            this.ticks = ticks;
            this.when = when;
        }
    }

    static final class Data extends SavedData {
        @SuppressWarnings("unchecked")
        final Map<UUID, Entry>[] games = new Map[GamesPayloads.GAMES];

        Data() {
            for (int i = 0; i < games.length; i++) games[i] = new HashMap<>();
        }

//? if <26.4 {
        static Data load(CompoundTag tag, HolderLookup.Provider lookup) {
            return load(tag);
        }

//?}
        static Data load(CompoundTag tag) {
            Data d = new Data();
            for (int g = 0; g < GamesPayloads.GAMES; g++) {
                ListTag list = SavedTags.getList(tag, "game" + g, Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag e = SavedTags.getCompound(list, i);
                    if (!SavedTags.hasUUID(e, "id")) continue;
                    d.games[g].put(SavedTags.getUUID(e, "id"), new Entry(SavedTags.getString(e, "name"), SavedTags.getInt(e, "score"),
                            SavedTags.getInt(e, "count"), SavedTags.getInt(e, "ticks"), SavedTags.getLong(e, "when")));
                }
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
            for (int g = 0; g < GamesPayloads.GAMES; g++) {
                ListTag list = new ListTag();
                for (Map.Entry<UUID, Entry> en : games[g].entrySet()) {
                    Entry e = en.getValue();
                    CompoundTag t = new CompoundTag();
                    SavedTags.putUUID(t, "id", en.getKey());
                    t.putString("name", e.name);
                    t.putInt("score", e.score);
                    t.putInt("count", e.count);
                    t.putInt("ticks", e.ticks);
                    t.putLong("when", e.when);
                    list.add(t);
                }
                tag.put("game" + g, list);
            }
            return tag;
        }

        /** Alle Eintraege eines Spiels, bester zuerst (bei Gleichstand der fruehere). */
        List<Map.Entry<UUID, Entry>> sorted(int game) {
            List<Map.Entry<UUID, Entry>> list = new ArrayList<>(games[game].entrySet());
            list.sort(Comparator.<Map.Entry<UUID, Entry>>comparingInt(e -> -e.getValue().score)
                    .thenComparingLong(e -> e.getValue().when));
            return list;
        }
    }

//? if >=26.4 {
/*    private static final net.minecraft.world.level.saveddata.SavedDataType<Data> FACTORY =
            new net.minecraft.world.level.saveddata.SavedDataType<>(net.minecraft.resources.Identifier.withDefaultNamespace("blockphone_games"),
                    Data::new, CompoundTag.CODEC.xmap(Data::load, Data::writeTag),
                    net.minecraft.util.datafix.DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
*///?} else {
    private static final SavedData.Factory<Data> FACTORY = new SavedData.Factory<>(Data::new, Data::load, null);
//?}

    private static Data data(MinecraftServer server) {
//? if >=26.4 {
/*        WorldUpgrade.run(server);
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY);
*///?} else {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "blockphone_games");
//?}
    }

    /** Wann jeder online gekommen ist (Server-Ticks) und wann er zuletzt etwas gemeldet hat. */
    private static final Map<UUID, Integer> loginTick = new HashMap<>();
    private static final Map<UUID, Integer> lastSubmit = new HashMap<>();

    // ------------------------------------------------------------ vom Client

    public static void onSubmit(ServerPlayer p, Submit msg) {
        int game = msg.game();
        if (game < 0 || game >= GamesPayloads.GAMES) return;
        MinecraftServer server = p.server;
        int now = server.getTickCount();
        Integer last = lastSubmit.get(p.getUUID());
        if (last != null && now - last < MIN_TICKS_BETWEEN_SUBMITS) return; // zu schnell hintereinander
        lastSubmit.put(p.getUUID(), now);

        // Die Runde kann nicht laenger gedauert haben, als der Spieler online ist (etwas Spielraum).
        int online = now - loginTick.getOrDefault(p.getUUID(), 0);
        boolean ok = plausible(game, msg.score(), msg.count(), msg.ticks()) && msg.ticks() <= online + 200;
        if (!ok) {
            LOGGER.warn("Blockphone: score from {} in game {} rejected (score {}, count {}, play time {} ticks)",
                    p.getGameProfile().getName(), game, msg.score(), msg.count(), msg.ticks());
        } else if (msg.score() > 0) {
            Data d = data(server);
            Entry e = d.games[game].get(p.getUUID());
            String name = p.getGameProfile().getName();
            if (e == null || msg.score() > e.score) {
                d.games[game].put(p.getUUID(), new Entry(name, msg.score(), msg.count(), msg.ticks(), System.currentTimeMillis()));
                d.setDirty();
                // Fortschritt: jetzt an der Spitze der Bestenliste dieses Servers
                if (d.sorted(game).get(0).getKey().equals(p.getUUID())) PhoneAdvancements.award(p, PhoneAdvancements.GAME_RECORD);
            } else if (!e.name.equals(name)) {
                e.name = name; // Name geaendert
                d.setDirty();
            }
        }
        sendBoard(p, game);
    }

    public static void onRequest(ServerPlayer p, Request msg) {
        int game = msg.game();
        if (game < 0 || game >= GamesPayloads.GAMES) return;
        sendBoard(p, game);
    }

    private static void sendBoard(ServerPlayer p, int game) {
        if (!PacketDistributor.canSend(p, Board.TYPE)) return;
        List<Map.Entry<UUID, Entry>> sorted = data(p.server).sorted(game);
        List<Row> rows = new ArrayList<>();
        int myRank = 0, myBest = 0;
        for (int i = 0; i < sorted.size(); i++) {
            Map.Entry<UUID, Entry> e = sorted.get(i);
            if (i < GamesPayloads.TOP) rows.add(new Row(e.getKey(), e.getValue().name, e.getValue().score));
            if (e.getKey().equals(p.getUUID())) {
                myRank = i + 1;
                myBest = e.getValue().score;
            }
        }
        PacketDistributor.sendToPlayer(p, new Board((byte) game, rows, myBest, myRank, sorted.size()));
    }

    /**
     * Grobe Pruefung, ob die Punkte in der Spielzeit moeglich sind. Grosszuegig: gute Spieler sollen
     * nie abgelehnt werden, nur offensichtlich erfundene Zahlen.
     */
    static boolean plausible(int game, int score, int count, int ticks) {
        if (score < 0 || count < 0 || ticks < 20 || ticks > MAX_TICKS) return false;
        double seconds = ticks / 20.0;
        return switch (game) {
            case 0 -> { // Blocksturz: count = Reihen; 4 Reihen auf einmal bringen 300 pro Reihe mal (Stufe + 1)
                long level = Math.max(count / 10, ticks / 1800) + 1;
                yield count <= seconds * 1.5 + 4
                        && score <= (long) count * 300 * (level + 1) + (long) ticks * 20 + 200;
            }
            case 1 -> // Schlange: count = Aepfel, hoechstens 50 Punkte pro Apfel, fruehestens alle 2 Ticks einer
                    count <= ticks / 2 + 2 && score <= (long) count * 50;
            case 2 -> // Baufeld: count = gelegte Formen, hoechstens 9 + 360 + 50 (Serie) Punkte pro Form
                    count <= seconds * 4 + 3 && score <= (long) count * 420;
            default -> false;
        };
    }

    // @dev
    /** Nur fuer den Testlauf: einen ausgedachten Eintrag in die Bestenliste legen. */
    public static void debugAddEntry(MinecraftServer server, int game, UUID id, String name, int score) {
        Data d = data(server);
        d.games[game].put(id, new Entry(name, score, 0, 0, System.currentTimeMillis()));
        d.setDirty();
    }
    // @end-dev

    // ------------------------------------------------------------ Ereignisse

    public static void onLogin(ServerPlayer p) {
        loginTick.put(p.getUUID(), p.server.getTickCount());
    }

    public static void onLogout(ServerPlayer p) {
        loginTick.remove(p.getUUID());
        lastSubmit.remove(p.getUUID());
    }

    public static void onServerStopped() {
        loginTick.clear();
        lastSubmit.clear();
    }
}
