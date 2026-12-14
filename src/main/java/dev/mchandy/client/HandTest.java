package dev.mchandy.client;

import dev.mchandy.MCHandy;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Nur fuer das Testfenster (gradlew runClientTestHand): wie das Handy von aussen in der Hand aussieht.
 * Haupthand, Nebenhand, schleichend und beim Filmen, Bilder run-test/screenshots/handyshot-hand_*.
 */
final class HandTest {
    private HandTest() {}

    private static int ticks;

    static void tick(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        mc.options.pauseOnLostFocus = false;
        ticks++;
        if (ticks == 40) server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon"));
        if (ticks == 41) hold(mc, false);
        if (ticks == 100) SelfieCamera.outsideShots = "rechts";
        if (ticks == 110) mc.options.keyShift.setDown(true);
        if (ticks == 130) SelfieCamera.outsideShots = "schleichen";
        if (ticks == 135) mc.options.keyShift.setDown(false);
        if (ticks == 150) ArmPoses.debugUntil = System.currentTimeMillis() + 2500;
        if (ticks == 170) SelfieCamera.outsideShots = "filmen";
        if (ticks == 220) hold(mc, true);
        if (ticks == 260) SelfieCamera.outsideShots = "links";
        if (ticks == 270) ArmPoses.debugUntil = System.currentTimeMillis() + 2500;
        if (ticks == 290) SelfieCamera.outsideShots = "links_filmen";
        if (ticks == 330) mc.stop();
    }

    private static void hold(Minecraft mc, boolean off) {
        mc.getSingleplayerServer().execute(() -> {
            ServerPlayer p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            if (p == null) return;
            p.setItemInHand(InteractionHand.MAIN_HAND, off ? ItemStack.EMPTY : new ItemStack(MCHandy.PHONE.get()));
            p.setItemInHand(InteractionHand.OFF_HAND, off ? new ItemStack(MCHandy.PHONE.get()) : ItemStack.EMPTY);
        });
    }
}
