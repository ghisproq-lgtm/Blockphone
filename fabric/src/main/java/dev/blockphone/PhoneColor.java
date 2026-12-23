package dev.blockphone;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

/**
 * Gehaeusefarbe des Handys: reine Optik, gespeichert am Item (Komponente "blockphone:color").
 * Kommt aus dem Rezept (Farbstoff oben). Ohne Farbe sieht das Handy aus wie immer.
 * Alles andere (Nachrichten, Apps, Anrufe) gehoert weiter dem Spieler, nicht dem Item.
 */
public final class PhoneColor {
    private PhoneColor() {}

    private static final DataComponentType<DyeColor> COLOR =
            DataComponentType.<DyeColor>builder().persistent(DyeColor.CODEC)
                    .networkSynchronized(DyeColor.STREAM_CODEC).build();

    public static void register() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE,
                Blockphone.id("color"), COLOR);
    }

    /** Farbe des Handys oder null (klassisches Handy ohne Farbe). */
    public static DyeColor get(ItemStack stack) {
        return stack.isEmpty() ? null : stack.get(COLOR);
    }

    /** Ein Handy in dieser Farbe (null = ohne Farbe). */
    public static ItemStack phone(DyeColor color) {
        ItemStack stack = new ItemStack(Blockphone.PHONE.get());
        if (color != null) stack.set(COLOR, color);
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
