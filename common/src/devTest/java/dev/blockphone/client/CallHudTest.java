package dev.blockphone.client;

import dev.blockphone.Blockphone;
import dev.blockphone.PhoneColor;
import dev.blockphone.client.radar.RadarApp;
import dev.blockphone.client.radar.SharedLocations;
import dev.blockphone.net.Payloads.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;

import java.util.List;
import java.util.UUID;

/** Nur im eigenen Testfenster mit -Dblockphone.test.callHud=true und lokaler Testwelt. */
final class CallHudTest {
    private static int ticks, radarVersion;
    private static PhoneScreen screen;
    private static final UUID PEER = new UUID(123, 456);

    static void tick(Minecraft mc) {
        if (!mc.hasSingleplayerServer() || mc.player == null || mc.level == null) return;
        if (ticks == 0 && mc.screen != null) return;
        switch (++ticks) {
            case 20 -> {
                check(ClientCall.serverHasMod(), "network");
                //? if >=26.4 {
                /*var phoneModel = mc.getModelManager().getItemModel(
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(Blockphone.MOD_ID, "phone"));
                check(phoneModel != null && !(phoneModel instanceof net.minecraft.client.renderer.item.MissingItemModel),
                        "phone item model");
                *///?}
                var phone = PhoneColor.phone(DyeColor.BLUE);
                mc.player.setItemInHand(InteractionHand.MAIN_HAND, phone);
                Blockphone.PHONE.get().use(mc.level, mc.player, InteractionHand.MAIN_HAND);
                check(mc.screen instanceof PhoneScreen, "item use");
                screen = (PhoneScreen) mc.screen;
                PhoneSettings.setBool("mini_call", true);
                PhoneSettings.setInt("mini_x", 1000);
                PhoneSettings.setInt("mini_y", 0);
            }
            case 35 -> {
                shot(mc, "lock");
                ClientCall.onState(new CallStateMsg(17, CallState.ACTIVE, PEER, "Tester", 8000, List.of()));
            }
            case 60 -> {
                shot(mc, "call");
                screen.mouseClicked(screen.cx(), screen.sy1() - 5, 0);
                check(ClientCall.minimized(), "home");
                check(SharedLocations.serverSupports(), "radar channel");
                radarVersion = SharedLocations.version();
                check(PhoneAppsImpl.open(RadarApp.ID), "open radar");
                check(RadarApp.ID.equals(screen.openAppId()), "radar");
            }
            case 80 -> {
                check(SharedLocations.version() > radarVersion, "radar response");
                shot(mc, "radar");
                screen.mouseClicked(screen.width - 12, 10, 0);
                screen.mouseDragged(55, 60, 0, 0, 0);
                screen.mouseReleased(55, 60, 0);
                check(PhoneSettings.getInt("mini_x", 1000) < 200, "drag");
                screen.mouseClicked(1, 1, 0);
//? if >=26.4 {
/*                mc.player.getInventory().setSelectedSlot((mc.player.getInventory().getSelectedSlot() + 1) % 9);
*///?} else {
                mc.player.getInventory().selected = (mc.player.getInventory().selected + 1) % 9;
//?}
            }
            case 100 -> {
                check(mc.screen == null && ClientCall.state() == CallState.ACTIVE, "park");
                shot(mc, "hud");
                ClientHooks.openPhone();
                check(mc.screen == screen && RadarApp.ID.equals(screen.openAppId()), "restore");
                screen.mouseClicked(screen.cx(), screen.sy0() + 6, 0);
                check(!ClientCall.minimized() && ClientCall.callId() == 17, "return");
            }
            case 120 -> {
                ClientCall.reset();
                com.mojang.logging.LogUtils.getLogger().info("BLOCKPHONE_CALL_HUD_OK apps={}", PhoneAppsImpl.all().size());
                mc.stop();
            }
        }
    }

    private static void check(boolean ok, String step) {
        if (!ok) throw new AssertionError("Blockphone HUD test: " + step);
    }

    private static void shot(Minecraft mc, String name) {
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "hud-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }
}
