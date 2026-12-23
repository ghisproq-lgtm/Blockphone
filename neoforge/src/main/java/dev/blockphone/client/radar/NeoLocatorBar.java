package dev.blockphone.client.radar;

import dev.blockphone.Blockphone;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
//? if >=26.4 {
/*import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RenderHudLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
*///?} else {
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
//?}


import static dev.blockphone.client.radar.LocatorBar.*;

public final class NeoLocatorBar {
    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class Layers {
//? if >=26.4 {
/*        @SubscribeEvent
        public static void register(RegisterHudLayersEvent event) {
            event.registerAbove(VanillaHudLayers.CONTEXTUAL_INFO_BAR, LAYER, g -> LocatorBar.render(g, g.deltaTracker()));
        }

        // Die Leiste ersetzt Erfahrungs- und Sprungleiste (die Level-Zahl bleibt).
        @SubscribeEvent
        public static void replace(RenderHudLayerEvent.Pre event) {
            boolean bar = event.getName().equals(VanillaHudLayers.CONTEXTUAL_INFO_BAR);
            if (bar && visible()) event.setCanceled(true);
        }
*///?} else {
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
//?}
    }
}
