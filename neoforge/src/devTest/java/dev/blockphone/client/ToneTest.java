package dev.blockphone.client;

import com.mojang.logging.LogUtils;
import dev.blockphone.Blockphone;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
//? if >=26.4 {
/*import net.neoforged.neoforge.client.gui.modlist.ModListScreen;
*///?} else {
import net.neoforged.neoforge.client.gui.ModListScreen;
import net.neoforged.neoforge.client.gui.widget.ModListWidget;
//?}
import org.slf4j.Logger;

/**
 * Teil von runClientTestApps: Toene-Seite der Einstellungen (Bilder settings_sounds*) und der
 * Config-Bildschirm aus der Mod-Liste (Bilder modlist_config, config_*). Log: TOENETEST.
 */
final class ToneTest {
    private ToneTest() {}

    private static final Logger LOG = LogUtils.getLogger();
    static final int TICKS = 220;

    private static ModListScreen modList;

    static void tick(Minecraft mc, int t) {
        if (t == 0) {
            SettingsApp.debugOpenPage = "sounds";
            dev.blockphone.api.client.PhoneApps.open(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "settings"));
        }
        if (t == 25) AutoShot.grab(mc, "settings_sounds");
        if (t == 28) {
            SettingsApp.SoundsPage page = page(mc);
            boolean tapped = page != null && page.debugTap("lantern");
            LOG.info("TOENETEST Seite offen: {}, Laterne angetippt: {}, Klingelton jetzt: {}",
                    page != null, tapped, PhoneTones.ringtone().id());
        }
        if (t == 45) AutoShot.grab(mc, "settings_sounds_pick");
        if (t == 50) {
            SettingsApp.SoundsPage page = page(mc);
            if (page != null) page.scrollTo(9999);
        }
        if (t == 70) AutoShot.grab(mc, "settings_sounds_bottom");
        if (t == 72) {
            // wieder Standard, damit spaetere Testlaeufe gleich starten
            PhoneTones.setRingtone(PhoneTones.RINGTONES.get(0));
            PhoneTones.setMessageTone(PhoneTones.MESSAGE_TONES.get(0));
            PhoneTones.setVolume(PhoneTones.VOLUME_DEFAULT);
        }

        // Mod-Liste: Blockphone auswaehlen, der Knopf "Config" muss gehen
        if (t == 80) {
            mc.setScreen(null);
//? if >=26.4 {
/*            modList = ModListScreen.create(null);
*///?} else {
            modList = new ModListScreen(null);
//?}
            mc.setScreen(modList);
        }
        if (t == 85) {
//? if >=26.4 {
/*            try {
                var field = ModListScreen.class.getDeclaredField("displayList");
                field.setAccessible(true);
                var widget = (net.minecraft.client.gui.components.AbstractSelectionList<?>) field.get(modList);
                for (Object entry : widget.children()) {
                    var infoField = java.util.Arrays.stream(entry.getClass().getDeclaredFields())
                            .filter(f -> f.getType() == net.neoforged.neoforge.client.gui.modlist.ModDisplayInfo.class)
                            .findFirst().orElseThrow(NoSuchFieldException::new);
                    infoField.setAccessible(true);
                    var info = (net.neoforged.neoforge.client.gui.modlist.ModDisplayInfo) infoField.get(entry);
                    if (info.id().equals(Blockphone.MOD_ID)) {
                        var select = widget.getClass().getMethod("setSelected", entry.getClass());
                        select.setAccessible(true);
                        select.invoke(widget, entry);
                        break;
                    }
                }
            } catch (ReflectiveOperationException ex) {
                LOG.warn("TOENETEST Mod-Liste: konnte nicht auswaehlen", ex);
            }
*///?} else {
            try {
                var field = ModListScreen.class.getDeclaredField("modList");
                field.setAccessible(true);
                ModListWidget widget = (ModListWidget) field.get(modList);
                for (ModListWidget.ModEntry e : widget.children()) {
                    if (e.getInfo().getModId().equals(Blockphone.MOD_ID)) {
                        modList.setSelected(e);
                        widget.setSelected(e);
                    }
                }
            } catch (ReflectiveOperationException ex) {
                LOG.warn("TOENETEST Mod-Liste: konnte nicht auswaehlen", ex);
            }
//?}
            ModContainer c = ModList.get().getModContainerById(Blockphone.MOD_ID).orElseThrow();
            LOG.info("TOENETEST Config-Knopf in der Mod-Liste: {}", IConfigScreenFactory.getForMod(c.getModInfo()).isPresent());
        }
        if (t == 100) AutoShot.grab(mc, "modlist_config");
        if (t == 102) {
            ModContainer c = ModList.get().getModContainerById(Blockphone.MOD_ID).orElseThrow();
            IConfigScreenFactory.getForMod(c.getModInfo()).ifPresent(f -> mc.setScreen(f.createScreen(c, modList)));
        }
        if (t == 125) AutoShot.grab(mc, "config_main");
        if (t == 130) section(mc, ModConfig.Type.CLIENT);
        if (t == 145) AutoShot.grab(mc, "config_client");
        // "Bearbeiten" beim ersten Bereich (Kamera): Knopf rechts neben der Mitte, erste Zeile unter dem Titel
        if (t == 147 && mc.screen != null) NeoTestCompat.click(mc.screen, mc.getWindow().getGuiScaledWidth() / 2.0 + 80, 46);
        if (t == 165) AutoShot.grab(mc, "config_camera");
//? if >=26.4 {
/*        if (t == 170) section(mc, ModConfig.Type.SYNCED);
*///?} else {
        if (t == 170) section(mc, ModConfig.Type.SERVER);
//?}
        if (t == 190) AutoShot.grab(mc, "config_server");
        if (t == 200) {
            mc.setScreen(null);
            modList = null;
        }
    }

    private static void section(Minecraft mc, ModConfig.Type type) {
        for (ModConfig cfg : ModConfigs.getConfigSet(type)) {
            if (!cfg.getModId().equals(Blockphone.MOD_ID)) continue;
            mc.setScreen(new ConfigurationScreen.ConfigurationSectionScreen(modList, type, cfg,
                    Component.translatable("blockphone.configuration.section." + cfg.getFileName().replaceAll("[^a-zA-Z0-9]+", ".") + ".title", "Blockphone")));
            LOG.info("TOENETEST Config-Bereich {} geoeffnet ({})", type, cfg.getFileName());
        }
    }

    private static SettingsApp.SoundsPage page(Minecraft mc) {
        if (mc.screen instanceof PhoneScreen ps && ps.openApp() instanceof SettingsApp app
                && app.page() instanceof SettingsApp.SoundsPage sp) return sp;
        return null;
    }
}
