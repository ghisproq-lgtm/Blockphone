package dev.blockphone;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import dev.blockphone.net.ModNetwork;
import dev.blockphone.server.call.CallManager;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Blockphone.MOD_ID)
public class Blockphone {
    public static final String MOD_ID = "blockphone";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

    public static final DeferredItem<PhoneItem> PHONE =
//? if >=26.4 {
/*            ITEMS.registerItem("phone", PhoneItem::new, properties -> properties.stacksTo(1));
*///?} else {
            ITEMS.register("phone", () -> new PhoneItem(new Item.Properties().stacksTo(1)));
//?}

    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    /** Eigener Reiter im Kreativ-Inventar: Handy (ohne Farbe und in allen 16 Farben) und Stativ. */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.blockphone"))
            .icon(() -> new net.minecraft.world.item.ItemStack(PHONE.get()))
            .displayItems((params, out) -> {
                out.accept(PHONE.get());
                for (DyeColor c : DyeColor.values()) out.accept(PhoneColor.phone(c));
                out.accept(dev.blockphone.tripod.Tripods.TRIPOD_ITEM.get());
            })
            .build());

    public Blockphone(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, BlockphoneConfig.CLIENT_SPEC);
//? if >=26.4 {
/*        container.registerConfig(ModConfig.Type.SYNCED, BlockphoneConfig.SERVER_SPEC, "blockphone-server.toml");
*///?} else {
        container.registerConfig(ModConfig.Type.SERVER, BlockphoneConfig.SERVER_SPEC);
//?}
        ITEMS.register(modBus);
        PhoneColor.register(modBus);
        TABS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e) -> ModNetwork.register(new dev.blockphone.net.PayloadRegistrar(e.registrar(ModNetwork.VERSION).optional())));
        dev.blockphone.server.KeepPhoneOnDeath.register();
        dev.blockphone.tripod.Tripods.register(modBus); // Stativ
        PhoneTotem.register(modBus); // Totem im Handy (Datenkomponente)
    }
}
