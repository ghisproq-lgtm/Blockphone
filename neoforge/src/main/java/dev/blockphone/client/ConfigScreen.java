package dev.blockphone.client;

import dev.blockphone.Blockphone;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Nur auf dem Client: Knopf "Config" in der Mod-Liste. Zeigt die Werte aus BlockphoneConfig
 * (Client immer, Server nur in der eigenen Einzelspieler-Welt) mit dem Einstellungs-Bildschirm von NeoForge.
 * Texte: blockphone.configuration.* in den Sprachdateien.
 */
@Mod(value = Blockphone.MOD_ID, dist = Dist.CLIENT)
public final class ConfigScreen {
    public ConfigScreen(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
