package dev.blockphone;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/**
 * Totem im Handy: ein Totem der Unsterblichkeit steckt im Handy-Item (Datenkomponente "blockphone:totem").
 * Es geht mit dem Handy mit (Inventar, Stativ, Tod mit keepPhoneOnDeath). Wirkung nur, wenn das Handy
 * in der Nebenhand ist, siehe {@link dev.blockphone.server.TotemManager}.
 *
 * <p>Gespeichert wird das ganze Totem (ItemContainerContents ist unveraenderlich), damit beim
 * Herausnehmen genau dasselbe zurueckkommt, z. B. mit eigenem Namen.
 */
public final class PhoneTotem {
    private PhoneTotem() {}

    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Blockphone.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> TOTEM =
            COMPONENTS.registerComponentType("totem", b -> b
                    .persistent(ItemContainerContents.CODEC)
                    .networkSynchronized(ItemContainerContents.STREAM_CODEC));

    /** Einmal beim Start aus {@link Blockphone}. */
    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }

    /** Server-Option totemInPhone (Standard an). Auf dem Client gilt der Wert, den der Server geschickt hat. */
    public static boolean enabled() {
        return !BlockphoneConfig.SERVER_SPEC.isLoaded() || BlockphoneConfig.TOTEM_IN_PHONE.get();
    }

    /** Anzeige auf dem Client: der Server entscheidet, nicht die lokalen Optionen. */
    public static boolean enabledOnClient() { return enabled(); }

    /** true, wenn in diesem Handy ein Totem steckt. */
    public static boolean hasTotem(ItemStack phone) {
        return !totem(phone).isEmpty();
    }

    /** Kopie des Totems im Handy, sonst leer. */
    public static ItemStack totem(ItemStack phone) {
        if (phone.isEmpty() || !phone.is(Blockphone.PHONE.get())) return ItemStack.EMPTY;
        ItemContainerContents contents = phone.get(TOTEM.get());
        return contents == null ? ItemStack.EMPTY : contents.copyOne();
    }

    /** Totem ins Handy legen (genau eins) oder mit einem leeren Stack entfernen. */
    public static void setTotem(ItemStack phone, ItemStack totem) {
        if (totem.isEmpty()) {
            phone.remove(TOTEM.get());
        } else {
            phone.set(TOTEM.get(), ItemContainerContents.fromItems(List.of(totem.copyWithCount(1))));
        }
    }

    /**
     * Das Handy, das die Totem-App meint: zuerst die Nebenhand (dort wirkt es), dann die Haupthand,
     * dann das erste Handy im Inventar. Leer, wenn der Spieler keins hat.
     */
    public static ItemStack targetPhone(Player player) {
        ItemStack off = player.getItemInHand(InteractionHand.OFF_HAND);
        if (off.is(Blockphone.PHONE.get())) return off;
        ItemStack main = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (main.is(Blockphone.PHONE.get())) return main;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Blockphone.PHONE.get())) return s;
        }
        return ItemStack.EMPTY;
    }

    /** Platz eines Totems der Unsterblichkeit im Inventar (Haupthand zuerst), sonst -1. */
    public static int findTotemSlot(Player player) {
        Inventory inv = player.getInventory();
        if (inv.getSelected().is(Items.TOTEM_OF_UNDYING)) return inv.selected;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) return i;
        }
        return -1;
    }
}
