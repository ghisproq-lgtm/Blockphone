package dev.blockphone.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.blockphone.Blockphone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

@EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
public final class DevClientEvents {
    private DevClientEvents() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        AutoShot.tick(mc);
        PlayTest.tick(mc);
    }

    /** Testbefehl: /handytest [name] schickt eine Test-Nachricht, /handytest clear leert alles. */
    @SubscribeEvent
    public static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("handytest")
                .executes(ctx -> handyTest("Steve"))
                .then(Commands.literal("clear").executes(ctx -> {
                    PhoneNotifications.clear();
                    feedback("Blockphone: notifications cleared");
                    return 1;
                }))
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> handyTest(StringArgumentType.getString(ctx, "name")))));
    }

    /** /handyshot: speichert Testbilder (Selfie, von aussen, Ich-Ansicht) in run/screenshots. */
    @SubscribeEvent
    public static void registerShotCommand(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("handyshot").executes(ctx -> {
            SelfieCamera.requestShots();
            feedback("Blockphone: test images coming (screenshots/handyshot-*.png)");
            return 1;
        }));
    }

    private static int handyTest(String name) {
        PhoneNotifications.message(name, "Hey, are you online? Let's have a video call!");
        feedback("Blockphone: test message from " + name);
        return 1;
    }

//? if >=26.4 {
/*        private static void feedback(String text) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(Component.literal(text));
    }
*///?} else {
    private static void feedback(String text) {
        Player player = Minecraft.getInstance().player;
        if (player != null) player.displayClientMessage(Component.literal(text), false);
    }
//?}
}
