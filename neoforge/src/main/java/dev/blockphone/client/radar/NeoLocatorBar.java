package dev.blockphone.client.radar;

import dev.blockphone.Blockphone;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;


import static dev.blockphone.client.radar.LocatorBar.*;

public final class NeoLocatorBar {
    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class Layers {
        @SubscribeEvent
        public static void register(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.EXPERIENCE_BAR, LAYER, LocatorBar::render);
        }

        /** Die Leiste ersetzt Erfahrungs- und Sprungleiste (die Level-Zahl bleibt). */
        @SubscribeEvent
        public static void replace(RenderGuiLayerEvent.Pre event) {
            boolean bar = event.getName().equals(VanillaGuiLayers.EXPERIENCE_BAR) || event.getName().equals(VanillaGuiLayers.JUMP_METER);
            if (bar && visible()) event.setCanceled(true);
        }
    }
}
