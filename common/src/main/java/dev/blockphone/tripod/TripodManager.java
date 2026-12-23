package dev.blockphone.tripod;

import dev.blockphone.server.SavedTags;
import dev.blockphone.net.TripodPayloads;
import dev.blockphone.server.call.CallManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import dev.blockphone.net.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Merkt sich auf dem Server, wessen Handy auf welchem Stativ steht (ein Handy pro Spieler),
 * auch ueber Neustarts ({@code data/blockphone_tripods.dat}). Ein Handy auf dem Stativ zaehlt weiter
 * als "hat ein Handy": man kann angerufen werden und Nachrichten schreiben.
 */
public final class TripodManager {
    private TripodManager() {}

    private static final String FILE = "blockphone_tripods";

    // ------------------------------------------------------------ Abfragen

    /** true, wenn das Handy dieses Spielers gerade auf einem Stativ steht. */
    public static boolean hasPhoneOnTripod(ServerPlayer p) {
        return where(p.server, p.getUUID()) != null;
    }

    /** Wo das Handy des Spielers steht, oder null. Prueft nebenbei, ob es noch stimmt. */
    public static GlobalPos where(MinecraftServer server, UUID owner) {
        Data d = data(server);
        if (d == null) return null;
        GlobalPos gp = d.places.get(owner);
        if (gp == null) return null;
        ServerLevel level = server.getLevel(gp.dimension());
        boolean gone = level == null;
        if (level != null && level.isLoaded(gp.pos())) {
            gone = !(level.getBlockEntity(gp.pos()) instanceof TripodBlockEntity be) || !be.hasPhone() || !owner.equals(be.owner());
        }
        if (gone) {
            d.places.remove(owner);
            d.setDirty();
            ServerPlayer p = server.getPlayerList().getPlayer(owner);
            if (p != null) sendStatus(p);
            return null;
        }
        return gp;
    }

    /** Darf der Spieler das Handy auf diesem Stativ herausnehmen, das Stativ drehen oder abbauen? */
    public static boolean mayUse(ServerPlayer p, TripodBlockEntity be) {
        if (!be.hasPhone()) return true;
        UUID owner = be.owner();
        return p.getUUID().equals(owner) || CallManager.activePeers(owner).contains(p.getUUID());
    }

    static Component notYours(TripodBlockEntity be) {
        return Component.translatable("tripod.blockphone.not_yours", be.ownerName());
    }

    // ------------------------------------------------------------ Aendern

    static void placed(ServerPlayer owner, ServerLevel level, BlockPos pos) {
        Data d = data(owner.server);
        if (d == null) return;
        d.places.put(owner.getUUID(), GlobalPos.of(level.dimension(), pos.immutable()));
        d.setDirty();
        sendStatus(owner);
    }

    static void cleared(MinecraftServer server, UUID owner) {
        Data d = data(server);
        if (d == null || owner == null) return;
        if (d.places.remove(owner) != null) d.setDirty();
        ServerPlayer p = server.getPlayerList().getPlayer(owner);
        if (p != null) sendStatus(p);
    }

    /**
     * Handy zurueckgeben: an den, der es herausnimmt, wenn er der Besitzer ist; sonst an den
     * Besitzer (ins Inventar), wenn er online ist; sonst faellt es beim Stativ heraus.
     */
    static void giveBack(ServerLevel level, BlockPos pos, ItemStack phone, UUID owner, ServerPlayer taker) {
        if (phone.isEmpty()) return;
        if (taker != null && taker.isAlive() && taker.getUUID().equals(owner)) {
            if (taker.getMainHandItem().isEmpty()) {
                taker.setItemInHand(InteractionHand.MAIN_HAND, phone);
            } else if (!taker.getInventory().add(phone)) {
                taker.drop(phone, false);
            }
            //? if >=26.4 {
            /*taker.sendOverlayMessage(Component.translatable("tripod.blockphone.taken"));
            *///?} else {
            taker.displayClientMessage(Component.translatable("tripod.blockphone.taken"), true);
            //?}
            return;
        }
        ServerPlayer o = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (o != null && o.isAlive()) {
            if (!o.getInventory().add(phone)) o.drop(phone, false);
            //? if >=26.4 {
            /*o.sendOverlayMessage(Component.translatable("tripod.blockphone.returned"));
            *///?} else {
            o.displayClientMessage(Component.translatable("tripod.blockphone.returned"), true);
            //?}
            //? if >=26.4 {
            /*if (taker != null) taker.sendOverlayMessage(Component.translatable("tripod.blockphone.sent_back", o.getGameProfile().getName()));
            *///?} else {
            if (taker != null) taker.displayClientMessage(Component.translatable("tripod.blockphone.sent_back", o.getGameProfile().getName()), true);
            //?}
            return;
        }
        Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, phone);
    }

    // ------------------------------------------------------------ Client informieren

    /** Sagt dem Spieler, ob und wo sein Handy auf einem Stativ steht (fuer die Kamera). */
    public static void sendStatus(ServerPlayer p) {
        // Fake-Spieler (Maschinen anderer Mods) haben keine echte Verbindung
        if (dev.blockphone.Platform.fake(p) || p.connection == null) return;
        if (!PacketDistributor.canSend(p, TripodPayloads.Status.TYPE)) return;
        Data d = data(p.server);
        GlobalPos gp = d == null ? null : d.places.get(p.getUUID());
        if (gp == null) {
            PacketDistributor.sendToPlayer(p, new TripodPayloads.Status(false, Level.OVERWORLD.location(), BlockPos.ZERO));
        } else {
            PacketDistributor.sendToPlayer(p, new TripodPayloads.Status(true, gp.dimension().location(), gp.pos()));
        }
    }

    // ------------------------------------------------------------ Speichern

    private static Data data(MinecraftServer server) {
        ServerLevel overworld = server == null ? null : server.overworld();
        if (overworld == null) return null;
//? if >=26.4 {
/*        dev.blockphone.server.WorldUpgrade.run(server);
        return overworld.getDataStorage().computeIfAbsent(FACTORY);
*///?} else {
        return overworld.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), FILE);
//?}
    }

//? if >=26.4 {
/*    private static final net.minecraft.world.level.saveddata.SavedDataType<Data> FACTORY =
            new net.minecraft.world.level.saveddata.SavedDataType<>(net.minecraft.resources.Identifier.withDefaultNamespace(FILE),
                    Data::new, CompoundTag.CODEC.xmap(Data::load, Data::writeTag),
                    net.minecraft.util.datafix.DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
*///?} else {

//?}
    static final class Data extends SavedData {
        final Map<UUID, GlobalPos> places = new HashMap<>();

//? if <26.4 {
        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            return load(tag);
        }
//?}
        static Data load(CompoundTag tag) {
            Data d = new Data();
            ListTag list = SavedTags.getList(tag, "Tripods", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = SavedTags.getCompound(list, i);
                if (!SavedTags.hasUUID(e, "Owner")) continue;
                ResourceLocation dim = ResourceLocation.tryParse(SavedTags.getString(e, "Dim"));
                if (dim == null) continue;
                d.places.put(SavedTags.getUUID(e, "Owner"),
                        GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(SavedTags.getLong(e, "Pos"))));
            }
            return d;
        }

//? if >=26.4 {
/*        private CompoundTag writeTag() {
            return writeTag(new CompoundTag());
        }
*///?} else {
        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            return writeTag(tag);
        }
//?}
        private CompoundTag writeTag(CompoundTag tag) {
            ListTag list = new ListTag();
            for (Map.Entry<UUID, GlobalPos> e : places.entrySet()) {
                CompoundTag c = new CompoundTag();
                SavedTags.putUUID(c, "Owner", e.getKey());
                c.putString("Dim", e.getValue().dimension().location().toString());
                c.putLong("Pos", e.getValue().pos().asLong());
                list.add(c);
            }
            tag.put("Tripods", list);
            return tag;
        }
    }
}
