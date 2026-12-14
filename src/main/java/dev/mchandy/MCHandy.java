package dev.mchandy;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import dev.mchandy.net.ModNetwork;
import dev.mchandy.server.CallManager;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(MCHandy.MOD_ID)
public class MCHandy {
    public static final String MOD_ID = "mchandy";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

    public static final DeferredItem<PhoneItem> PHONE =
            ITEMS.register("phone", () -> new PhoneItem(new Item.Properties().stacksTo(1)));

    public MCHandy(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, MCHandyConfig.CLIENT_SPEC);
        container.registerConfig(ModConfig.Type.SERVER, MCHandyConfig.SERVER_SPEC);
        ITEMS.register(modBus);
        modBus.addListener(MCHandy::addToCreativeTab);
        modBus.addListener(ModNetwork::register);
        NeoForge.EVENT_BUS.addListener(CallManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(CallManager::onLogout);
        NeoForge.EVENT_BUS.addListener(dev.mchandy.server.MessageManager::onLogin);
        NeoForge.EVENT_BUS.addListener(dev.mchandy.server.MessageManager::onLogout);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> dev.mchandy.server.MessageManager.onServerStopped());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> CallManager.onServerStopped());
        dev.mchandy.server.KeepPhoneOnDeath.register();
        dev.mchandy.tripod.Tripods.register(modBus); // Stativ
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(PHONE.get());
        }
    }
}
