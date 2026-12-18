package dev.blockphone.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.blockphone.Blockphone;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ChatType;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import dev.blockphone.tripod.Tripods;

/** Client-Setup: Tasten, 3D-Renderer, Kamerabilder, Anruf-Banner (Klingelton: PhoneTones). */
public final class BlockphoneClient implements ClientModInitializer {
    public static final KeyMapping OPEN_PHONE = new KeyMapping(
            "key.blockphone.open_phone", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.blockphone");
    public static final KeyMapping ACCEPT = new KeyMapping(
            "key.blockphone.accept", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.blockphone");
    public static final KeyMapping DECLINE = new KeyMapping(
            "key.blockphone.decline", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.blockphone");

    public static final KeyMapping SWITCH_CAMERA = new KeyMapping(
            "key.blockphone.switch_camera", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.blockphone");

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(OPEN_PHONE);
        KeyBindingHelper.registerKeyBinding(ACCEPT);
        KeyBindingHelper.registerKeyBinding(DECLINE);
        KeyBindingHelper.registerKeyBinding(SWITCH_CAMERA);
        PhoneAppsImpl.setup();
        ModelLoadingPlugin.register(ctx -> ctx.addModels(PhoneItemRenderer.BODY_MODEL.id(), PhoneItemRenderer.ICON_MODEL.id(),
                PhoneItemRenderer.ICON_TINT_MODEL.id(), TripodRenderer.HEAD_MODEL.id(), TripodRenderer.LEG_MODEL.id(), TripodRenderer.BASE_MODEL.id()));
        ColorProviderRegistry.ITEM.register((stack, index) -> index == 1 ? dev.blockphone.PhoneColor.tint(stack) : -1, Blockphone.PHONE.get());
        BlockEntityRendererRegistry.register(Tripods.TRIPOD_BE.get(), TripodRenderer::new);
        BuiltinItemRendererRegistry.INSTANCE.register(Blockphone.PHONE.get(), new PhoneItemRenderer()::renderByItem);
        BuiltinItemRendererRegistry.INSTANCE.register(Tripods.TRIPOD_ITEM.get(), new TripodRenderer.ItemRenderer()::renderByItem);
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> TotemClient.onTooltip(stack, lines));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.CHAT.register((message, signed, sender, bound, time) -> {
            if (signed != null && bound.chatType().is(ChatType.MSG_COMMAND_INCOMING))
                PhoneNotifications.message(bound.name().getString(), signed.decoratedContent().getString());
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> login());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> logout());
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> PhoneStorageImpl.flush());
        HudRenderCallback.EVENT.register((g, delta) -> {
            dev.blockphone.client.radar.LocatorBar.render(g, delta);
            TripodClient.renderHud(g, delta);
            CallBanner.render(g, delta);
        });
    }


    private static void tick() {
        PhoneEvents.onClientTick();
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        PhoneScreen.tickParked();
        PhoneStorageImpl.tick();
        while (OPEN_PHONE.consumeClick()) {
            if (CameraMode.isActive()) {
                CameraMode.exit();
                ClientHooks.openUnlocked();
                continue;
            }
            if (player != null && mc.screen == null
                    && PhoneAppsImpl.hasPhone(player)) {
                ClientHooks.openPhone();
            }
        }
        while (ACCEPT.consumeClick()) {
            if (mc.screen == null) ClientCall.accept();
        }
        while (DECLINE.consumeClick()) {
            if (mc.screen == null) ClientCall.declineOrHangUp();
        }
        while (SWITCH_CAMERA.consumeClick()) {
            if (mc.screen == null && (ClientCall.state().isLive() || CameraMode.isActive())) SelfieCamera.toggle();
        }
    }

    private static void login() {
        PhoneEvents.onLogin();
        ClientCall.reset();
        Messages.load();
        PhoneStorageImpl.enterWorld();
        PhoneNotifications.sync();
    }

    private static void logout() {
        PhoneEvents.onLogout();
        ClientCall.reset();
        AvatarCache.clear();
        VideoCache.clear();
        SelfieCamera.clear();
        CameraMode.reset();
        Photos.clear();
        PhoneScreen.dropParked();
        HandScreens.clear();
        Messages.unload();
        PhoneAppsImpl.clearSession();
        dev.blockphone.client.feed.FeedClient.clear();
        PlayerHeads.clear();
        TripodClient.reset();
    }

}
