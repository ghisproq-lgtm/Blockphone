package dev.blockphone;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Gehaeusefarbe des Handys: reine Optik, gespeichert am Item (Komponente "blockphone:color").
 * Kommt aus dem Rezept (Farbstoff oben). Ohne Farbe sieht das Handy aus wie immer.
 * Alles andere (Nachrichten, Apps, Anrufe) gehoert weiter dem Spieler, nicht dem Item.
 */
public final class PhoneColor {
    private PhoneColor() {}

    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Blockphone.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DyeColor>> COLOR =
            COMPONENTS.registerComponentType("color", b -> b
                    .persistent(DyeColor.CODEC)
                    .networkSynchronized(DyeColor.STREAM_CODEC));

    static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }

    /** Farbe des Handys oder null (klassisches Handy ohne Farbe). */
    public static DyeColor get(ItemStack stack) {
        return stack.isEmpty() ? null : stack.get(COLOR.get());
    }

    /** Ein Handy in dieser Farbe (null = ohne Farbe). */
    public static ItemStack phone(DyeColor color) {
        ItemStack stack = new ItemStack(Blockphone.PHONE.get());
        if (color != null) stack.set(COLOR.get(), color);
        return stack;
    }

    /** Farbe zum Einfaerben (ARGB, voll deckend) oder -1 (weiss = unveraendert). */
    public static int tint(ItemStack stack) {
        DyeColor c = get(stack);
//? if >=26.4 {
/*        return c == null ? -1 : 0xFF000000 | net.minecraft.world.item.component.DyedItemColor.applyDyes(
                (net.minecraft.world.item.component.DyedItemColor) null, java.util.List.of(c)).rgb();
*///?} else {
        return c == null ? -1 : 0xFF000000 | c.getTextureDiffuseColor();
//?}
    }
}
