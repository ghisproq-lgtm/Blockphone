package dev.blockphone.server;

import dev.blockphone.Blockphone;
import dev.blockphone.BlockphoneConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Handy bleibt beim Tod (wie keepInventory, nur fuers Handy). Server-Option keepPhoneOnDeath.
 * <p>
 * Beim Sterben (bevor die Sachen fallen) werden die Handys aus dem Inventar genommen und mit ihrem
 * Platz in den Daten des toten Spielers gemerkt (wird mitgespeichert, falls man im Todesbildschirm
 * das Spiel verlaesst). Beim Respawn (PlayerEvent.Clone nach dem Tod) kommen sie zurueck.
 * Bei keepInventory=true macht Minecraft das selbst, dann tun wir nichts. Beim Zurueckkommen aus dem
 * End (kein Tod) wird ebenfalls nichts gemacht, also nichts doppelt.
 */
public final class KeepPhoneOnDeath {
    private KeepPhoneOnDeath() {}

    private static final String KEY = "blockphone_kept_phones";

    public static void register() {
        // Zuletzt, damit andere Mods den Tod noch abbrechen koennen (z. B. eigene Totems)
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, KeepPhoneOnDeath::onDeath);
        NeoForge.EVENT_BUS.addListener(KeepPhoneOnDeath::onClone);
    }

    private static boolean enabled() {
        return !BlockphoneConfig.SERVER_SPEC.isLoaded() || BlockphoneConfig.KEEP_PHONE_ON_DEATH.get();
    }

    private static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isCanceled()) return;
        if (!enabled() || player.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;

        Inventory inv = player.getInventory();
        CompoundTag data = player.getPersistentData();
        // Falls noch etwas von frueher da ist: anhaengen, nichts verlieren
//? if >=26.4 {
/*        ListTag list = data.getListOrEmpty(KEY);
*///?} else {
        ListTag list = data.getList(KEY, Tag.TAG_COMPOUND);
//?}
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            ItemStack stack = inv.getItem(slot);
            if (stack.isEmpty() || !stack.is(Blockphone.PHONE.get())) continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", slot);
//? if >=26.4 {
/*            entry.store("Item", ItemStack.CODEC,
                    player.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), stack);
*///?} else {
            entry.put("Item", stack.save(player.registryAccess()));
//?}
            list.add(entry);
            inv.setItem(slot, ItemStack.EMPTY);
        }
        if (!list.isEmpty()) data.put(KEY, list);
    }

    private static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        Player original = event.getOriginal();
        Player player = event.getEntity();
        CompoundTag data = original.getPersistentData();
//? if >=26.4 {
/*        var stored = data.getList(KEY);
        if (stored.isEmpty()) return;
        ListTag list = stored.get();
*///?} else {
        if (!data.contains(KEY, Tag.TAG_LIST)) return;
        ListTag list = data.getList(KEY, Tag.TAG_COMPOUND);
//?}
        data.remove(KEY);

        Inventory inv = player.getInventory();
        for (int i = 0; i < list.size(); i++) {
//? if >=26.4 {
/*            CompoundTag entry = list.getCompoundOrEmpty(i);
            ItemStack stack = entry.read("Item", ItemStack.CODEC,
                    player.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
*///?} else {
            CompoundTag entry = list.getCompound(i);
            ItemStack stack = ItemStack.parse(player.registryAccess(), entry.getCompound("Item")).orElse(ItemStack.EMPTY);
//?}
            if (stack.isEmpty()) continue;
//? if >=26.4 {
/*            int slot = entry.getIntOr("Slot", 0);
*///?} else {
            int slot = entry.getInt("Slot");
//?}
            if (slot >= 0 && slot < inv.getContainerSize() && inv.getItem(slot).isEmpty()) {
                inv.setItem(slot, stack);
            } else {
                // Platz belegt: irgendwo hinlegen, notfalls fallen lassen
                inv.placeItemBackInInventory(stack);
            }
        }
    }
}
