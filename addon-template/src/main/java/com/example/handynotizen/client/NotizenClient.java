package com.example.handynotizen.client;

import com.example.handynotizen.HandyNotizen;
import dev.mchandy.api.client.PhoneApp;
import dev.mchandy.api.client.PhoneAppSettings;
import dev.mchandy.api.client.PhoneIcon;
import dev.mchandy.api.client.PhoneUi;
import dev.mchandy.api.client.RegisterPhoneAppsEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Meldet die App und ihren Schalter beim Handy an. Laeuft nur auf dem Client (value = Dist.CLIENT); NeoForge haengt das Event selbst an den Mod-Bus. */
@EventBusSubscriber(modid = HandyNotizen.MOD_ID, value = Dist.CLIENT)
public final class NotizenClient {
    /** Schalter in der Einstellungen-App des Handys. Den Wert speichert das Handy. */
    public static final PhoneAppSettings.Toggle NEUE_OBEN = PhoneAppSettings.addToggle(
            ResourceLocation.fromNamespaceAndPath(HandyNotizen.MOD_ID, "neue_oben"),
            Component.translatable("settings.handynotizen.neue_oben"),
            Component.translatable("settings.handynotizen.neue_oben_hint"), true);

    private NotizenClient() {}

    @SubscribeEvent
    public static void registerApps(RegisterPhoneAppsEvent event) {
        event.register(PhoneApp.builder(HandyNotizen.APP_ID)
                .name(Component.translatable("app.handynotizen.notizen"))
                .icon(PhoneIcon.item(Items.WRITABLE_BOOK, PhoneUi.YELLOW))
                .screen(NotizenApp::new)
                .build());
    }
}
