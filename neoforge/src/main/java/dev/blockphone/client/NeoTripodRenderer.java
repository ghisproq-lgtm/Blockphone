package dev.blockphone.client;

import dev.blockphone.Blockphone;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;


import static dev.blockphone.client.TripodRenderer.*;

public final class NeoTripodRenderer {
    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class Models {
//? if >=26.4 {
/*        @SubscribeEvent
        public static void registerModels(ModelEvent.RegisterStandalone event) {
            ClientPlatform.registerExtraModels(event, HEAD_ID, LEG_ID, BASE_ID);
        }
*///?} else {
        @SubscribeEvent
        public static void registerItem(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
            event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                private ItemRenderer renderer;

                @Override
                public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) renderer = new ItemRenderer();
                    return renderer;
                }
            }, dev.blockphone.tripod.Tripods.TRIPOD_ITEM.get());
        }

        @SubscribeEvent
        public static void registerModels(ModelEvent.RegisterAdditional event) {
            event.register(HEAD_MODEL);
            event.register(LEG_MODEL);
            event.register(BASE_MODEL);
        }
//?}
    }
}
