package com.example.handynotizen;

import dev.mchandy.api.PhoneServerApi;
import net.minecraft.commands.Commands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Beispiel-Add-on fuer das MC-Handy. Die App selbst steht in client/NotizenApp.java,
 * angemeldet wird sie in client/NotizenClient.java.
 */
@Mod(HandyNotizen.MOD_ID)
public class HandyNotizen {
    public static final String MOD_ID = "handynotizen";

    /** ID der App. Damit findet man sie wieder (z. B. fuer Mitteilungen). */
    public static final ResourceLocation APP_ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "notizen");

    public HandyNotizen(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(HandyNotizen::registerCommands);
    }

    /** /notizen ping: schickt dem eigenen Handy eine Mitteilung (Beispiel fuer den Server-Teil). */
    private static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("notizen")
                .then(Commands.literal("ping").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    PhoneServerApi.notify(player, APP_ID, "Erinnerung", "Vergiss nicht, Holz zu holen!");
                    return 1;
                })));
    }
}
