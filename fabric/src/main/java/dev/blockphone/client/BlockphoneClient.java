package dev.blockphone.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.blockphone.Blockphone;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.ChatType;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
//? if >=26.4 {
/*import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
*///?} else {
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import dev.blockphone.tripod.Tripods;
//?}

/** Client-Setup: Tasten, 3D-Renderer, Kamerabilder, Anruf-Banner (Klingelton: PhoneTones). */
public final class BlockphoneClient implements ClientModInitializer {
    private static ClientPacketListener activeSession;
    /** Ticks seit dem Beitritt; die Kanaele des Servers koennen etwas spaeter kommen. */
    private static int versionTicks;
    //? if >=26.4 {
    /*private static final KeyMapping.Category PHONE_CATEGORY = KeyMapping.Category.register(Blockphone.id("phone"));
    *///?}
    public static final KeyMapping OPEN_PHONE = new KeyMapping(
            "key.blockphone.open_phone",
            //? if >=26.4 {
            /*InputConstants.KEY_P, PHONE_CATEGORY);
            *///?} else {
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.blockphone");
            //?}
    public static final KeyMapping ACCEPT = new KeyMapping(
            "key.blockphone.accept",
            //? if >=26.4 {
            /*InputConstants.KEY_Y, PHONE_CATEGORY);
            *///?} else {
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.blockphone");
            //?}
    public static final KeyMapping DECLINE = new KeyMapping(
            "key.blockphone.decline",
            //? if >=26.4 {
            /*InputConstants.KEY_N, PHONE_CATEGORY);
            *///?} else {
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.blockphone");
            //?}

    public static final KeyMapping SWITCH_CAMERA = new KeyMapping(
            "key.blockphone.switch_camera",
            //? if >=26.4 {
            /*InputConstants.KEY_C, PHONE_CATEGORY);
            *///?} else {
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.blockphone");
            //?}

    public static final KeyMapping AIM_CAMERA = new KeyMapping(
            "key.blockphone.aim_camera",
            //? if >=26.4 {
            /*InputConstants.KEY_LALT, PHONE_CATEGORY);
            *///?} else {
            InputConstants.Type.KEYSYM, InputConstants.KEY_LALT, "key.categories.blockphone");
            //?}

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(OPEN_PHONE);
        KeyBindingHelper.registerKeyBinding(ACCEPT);
        KeyBindingHelper.registerKeyBinding(DECLINE);
        KeyBindingHelper.registerKeyBinding(SWITCH_CAMERA);
        KeyBindingHelper.registerKeyBinding(AIM_CAMERA);
        PhoneAppsImpl.setup();
//? if >=26.4 {
/*        ClientPlatform.registerExtraModels(TripodRenderer.HEAD_ID, TripodRenderer.LEG_ID, TripodRenderer.BASE_ID);
        Registry.register(BuiltInClientRegistries.ITEM_MODEL_TYPE, Blockphone.id("phone"), PhoneItemRenderer.Unbaked.MAP_CODEC);
        Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, Blockphone.id("tripod"), TripodRenderer.UnbakedItem.MAP_CODEC);
        BlockEntityRendererProvider<?, ?> tripodRenderer =
                (BlockEntityRendererProvider<dev.blockphone.tripod.TripodBlockEntity, TripodRenderer.State>) TripodRenderer::new;
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
                ResourceKey.create(ClientRegistries.BLOCK_ENTITY_RENDERER, Blockphone.id("tripod")), tripodRenderer);
*///?} else {
        ModelLoadingPlugin.register(ctx -> ctx.addModels(PhoneItemRenderer.BODY_MODEL.id(), PhoneItemRenderer.ICON_MODEL.id(),
                PhoneItemRenderer.ICON_TINT_MODEL.id(), TripodRenderer.HEAD_MODEL.id(), TripodRenderer.LEG_MODEL.id(), TripodRenderer.BASE_MODEL.id()));
        ColorProviderRegistry.ITEM.register((stack, index) -> index == 1 ? dev.blockphone.PhoneColor.tint(stack) : -1, Blockphone.PHONE.get());
        BlockEntityRendererRegistry.register(Tripods.TRIPOD_BE.get(), TripodRenderer::new);
        BuiltinItemRendererRegistry.INSTANCE.register(Blockphone.PHONE.get(), new PhoneItemRenderer()::renderByItem);
        BuiltinItemRendererRegistry.INSTANCE.register(Tripods.TRIPOD_ITEM.get(), new TripodRenderer.ItemRenderer()::renderByItem);
//?}
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> TotemClient.onTooltip(stack, lines));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.CHAT.register((message, signed, sender, bound, time) -> {
            if (signed != null && bound.chatType().is(ChatType.MSG_COMMAND_INCOMING))
                PhoneNotifications.message(bound.name().getString(), signed.decoratedContent().getString());
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            closeSession();
            activeSession = handler;
            versionTicks = 0;
            login();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> {
            if (activeSession == handler) closeSession();
        }));
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
//? if >=26.4 {
            /*PhoneRenderTargets.closeCamera();
            *///?}
            closeSession();
            PhoneStorageImpl.flush();
        });
        // Alle Spieler sind gezeichnet, die Hand der Ich-Ansicht kommt danach
//? if >=26.4 {
/*        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.END_MAIN.register(context -> ArmPoses.clearFilmingPose());
*///?} else {
        WorldRenderEvents.END.register(context -> ArmPoses.clearFilmingPose());
//?}
//? if >=26.4 {
/*        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                Blockphone.id("phone_hud"), graphics -> {
                    var delta = graphics.deltaTracker();
                    if (CameraMode.isActive()) CameraMode.renderOverlay(graphics, delta);
                    dev.blockphone.client.radar.LocatorBar.render(graphics, delta);
                    TripodClient.renderHud(graphics, delta);
                    CallBanner.render(graphics, delta);
                });
*///?} else {
        HudRenderCallback.EVENT.register((g, delta) -> {
            dev.blockphone.client.radar.LocatorBar.render(g, delta);
            TripodClient.renderHud(g, delta);
            CallBanner.render(g, delta);
        });
//?}
    }


    private static void tick() {
        PhoneEvents.onClientTick();
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (activeSession != null && player != null && versionTicks < 200 && ++versionTicks % 20 == 0
                && dev.blockphone.net.PacketDistributor.serverHasOtherVersion()) {
            versionTicks = 200; // nur einmal pro Beitritt
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.blockphone.other_version"));
        }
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

    private static void closeSession() {
        if (activeSession == null) return;
        activeSession = null;
        PhoneEvents.onLogout();
    }

}
