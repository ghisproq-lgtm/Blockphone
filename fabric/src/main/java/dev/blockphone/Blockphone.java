package dev.blockphone;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import java.util.function.Supplier;

public final class Blockphone {
    public static final String MOD_ID = "blockphone";
//? if >=26.4 {
/*    private static final PhoneItem ITEM = new PhoneItem(new Item.Properties().stacksTo(1)
            .setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, id("phone"))));
*///?} else {
    private static final PhoneItem ITEM = new PhoneItem(new Item.Properties().stacksTo(1));
//?}
    public static final Supplier<PhoneItem> PHONE = () -> ITEM;

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
