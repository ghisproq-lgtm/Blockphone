package dev.blockphone.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.blockphone.Blockphone;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.Minecraft;
//? if <26.4 {
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
//?}
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
//? if >=26.4 {
/*import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
*///?} else {
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
//?}
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.lwjgl.glfw.GLFW;

/** Client-Setup: Tasten, 3D-Renderer, Kamerabilder, Anruf-Banner (Klingelton: PhoneTones). */
public final class BlockphoneClient {
//? if >=26.4 {
/*    private static final KeyMapping.Category PHONE_CATEGORY = KeyMapping.Category.register(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "phone"));
    public static final KeyMapping OPEN_PHONE = new KeyMapping(
            "key.blockphone.open_phone", GLFW.GLFW_KEY_P, PHONE_CATEGORY);
    public static final KeyMapping ACCEPT = new KeyMapping(
            "key.blockphone.accept", GLFW.GLFW_KEY_Y, PHONE_CATEGORY);
    public static final KeyMapping DECLINE = new KeyMapping(
            "key.blockphone.decline", GLFW.GLFW_KEY_N, PHONE_CATEGORY);

    public static final KeyMapping SWITCH_CAMERA = new KeyMapping(
            "key.blockphone.switch_camera", GLFW.GLFW_KEY_C, PHONE_CATEGORY);
    public static final KeyMapping AIM_CAMERA = new KeyMapping(
            "key.blockphone.aim_camera", InputConstants.KEY_LALT, PHONE_CATEGORY);
*///?} else {
    public static final KeyMapping OPEN_PHONE = new KeyMapping(
            "key.blockphone.open_phone", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.blockphone");
    public static final KeyMapping ACCEPT = new KeyMapping(
            "key.blockphone.accept", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.blockphone");
    public static final KeyMapping DECLINE = new KeyMapping(
            "key.blockphone.decline", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.blockphone");

    public static final KeyMapping SWITCH_CAMERA = new KeyMapping(
            "key.blockphone.switch_camera", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.blockphone");
    public static final KeyMapping AIM_CAMERA = new KeyMapping(
            "key.blockphone.aim_camera", InputConstants.Type.KEYSYM, InputConstants.KEY_LALT, "key.categories.blockphone");
//?}

    private BlockphoneClient() {}

    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class ModEvents {
        /** Apps fuers Handy: eingebaute und die von Zusatzmods (RegisterPhoneAppsEvent). */
        @SubscribeEvent
        public static void clientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
            event.enqueueWork(PhoneAppsImpl::setup);
        }

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN_PHONE);
            event.register(ACCEPT);
            event.register(DECLINE);
            event.register(SWITCH_CAMERA);
            event.register(AIM_CAMERA);
        }

//? if >=26.4 {
/*        @SubscribeEvent
        public static void registerModels(net.neoforged.neoforge.registries.RegisterEvent event) {
            var id = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "phone");
            event.register(net.minecraft.client.core.registries.ClientRegistries.ITEM_MODEL_TYPE, id,
                    () -> PhoneItemRenderer.Unbaked.MAP_CODEC);
        }
*///?} else {
        /** Das 3D-Modell und das flache Inventar-Symbol zusaetzlich laden. */
        @SubscribeEvent
        public static void registerModels(ModelEvent.RegisterAdditional event) {
            event.register(PhoneItemRenderer.BODY_MODEL);
            event.register(PhoneItemRenderer.ICON_MODEL);
            event.register(PhoneItemRenderer.ICON_TINT_MODEL);
        }

        /** Gehaeusefarbe im Inventar: Ebene 1 (der Rahmen) bekommt die Farbe, der Rest bleibt. */
        @SubscribeEvent
        public static void registerItemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
            event.register((stack, tintIndex) -> tintIndex == 1 ? dev.blockphone.PhoneColor.tint(stack) : -1,
                    Blockphone.PHONE.get());
        }
//?}

//? if >=26.4 {
/*        @SubscribeEvent
        public static void registerItemExtensions(RegisterClientExtensionsEvent event) {
            event.registerItem(new IClientItemExtensions() {
                @Override
                public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                    return ArmPoses.isFilming(entity) ? ArmPoseEnum.SELFIE.getValue() : null;
                }

                @Override
                public boolean applyCustomHandTransform(PoseStack pose, net.minecraft.client.renderer.state.level.PlayerRenderState state,
                                                        HumanoidArm arm, ItemStack stack, float partialTick, float equip, float swing) {
                    LocalPlayer player = Minecraft.getInstance().player;
                    if (player == null || !ArmPoses.isFilming(player)) return false;
                    pose.translate(arm == HumanoidArm.RIGHT ? 0.50f : -0.50f, -0.46f, -0.72f);
                    return true;
                }
            }, Blockphone.PHONE.get());
        }
*///?} else {
        /** Eigener Renderer fuer das Handy (3D in der Hand mit lebendem Bildschirm). */
        @SubscribeEvent
        public static void registerItemExtensions(RegisterClientExtensionsEvent event) {
            event.registerItem(new IClientItemExtensions() {
                private PhoneItemRenderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) renderer = new PhoneItemRenderer();
                    return renderer;
                }

                /** Beim Filmen: Arm mit dem Handy ausgestreckt (fuer alle sichtbar). */
                @Override
                public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                    return ArmPoses.isFilming(entity) ? ArmPoseEnum.SELFIE.getValue() : null;
                }

                /** Ich-Ansicht beim Filmen: Handy weiter weg, auf Armlaenge. */
                @Override
                public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm,
                                                       ItemStack stack, float partialTick, float equip, float swing) {
                    if (!ArmPoses.isFilming(player)) return false;
                    int side = arm == HumanoidArm.RIGHT ? 1 : -1;
                    // Wie ein normales Item an der Seite (Vanilla: 0.56, -0.52, -0.72), nur etwas
                    // hoeher, damit der Bildschirm im Anruf gut sichtbar bleibt.
                    pose.translate(side * 0.50f, -0.46f, -0.72f);
                    return true;
                }
            }, Blockphone.PHONE.get());
        }
//?}

//? if >=26.4 {
/*        @SubscribeEvent
        public static void registerHud(RegisterHudLayersEvent event) {
            event.registerAboveAll(CameraMode.LAYER, g -> CameraMode.renderOverlay(g, g.deltaTracker()));
            event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "call_banner"),
                    g -> CallBanner.render(g, g.deltaTracker()));
        }
*///?} else {
        @SubscribeEvent
        public static void registerHud(RegisterGuiLayersEvent event) {
            event.registerAboveAll(CameraMode.LAYER, CameraMode::renderOverlay);
            event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "call_banner"),
                    CallBanner::render);
        }
//?}
    }

    @EventBusSubscriber(modid = Blockphone.MOD_ID, value = Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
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

        /** Im eigenen Kamerabild kein Namensschild ueber dem Kopf. */
//? if >=26.4 {
/*        @SubscribeEvent
        public static void onNameTag(net.neoforged.neoforge.client.event.RenderNameTagEvent.CanRender event) {
            if (SelfieCamera.hideOwnPhone() && event.getEntity() == Minecraft.getInstance().player) {
                event.setCanRender(net.minecraft.util.TriState.FALSE);
            }
        }
*///?} else {
        @SubscribeEvent
        public static void onNameTag(net.neoforged.neoforge.client.event.RenderNameTagEvent event) {
            if (SelfieCamera.hideOwnPhone() && event.getEntity() == Minecraft.getInstance().player) {
                event.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
            }
        }
//?}

        /** Weitwinkel nur fuer den Kamera-Durchgang. */
//? if >=26.4 {
/*        @SubscribeEvent
        public static void onFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) {
            if (SelfieCamera.isRendering()) event.setFOV((float) SelfieCamera.fov());
            else if (CameraMode.isRendering()) event.setFOV((float) CameraMode.fov());
        }
*///?} else {
        @SubscribeEvent
        public static void onFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) {
            if (SelfieCamera.isRendering()) event.setFOV(SelfieCamera.fov());
            else if (CameraMode.isRendering()) event.setFOV(CameraMode.fov());
        }
//?}

//? if <26.4 {
        @SubscribeEvent
        public static void onFrame(RenderFrameEvent.Pre event) {
            SelfieCamera.onFrame(event.getPartialTick());
            AvatarCache.renderAll();
            HandScreens.update(net.minecraft.client.Minecraft.getInstance()); // Bildschirme der Handys in der Hand
            CameraMode.beginFrame(event.getPartialTick()); // zuletzt: das Hauptbild aus Sicht der Handy-Kamera
        }
//?}

        /** Arm-Skalierung zwischen Spielern zuruecksetzen. */
//? if >=26.4 {
/*        @SubscribeEvent
        public static void onRenderPlayerPre(RenderPlayerEvent.Pre<?> event) {
            ArmPoses.rememberForCamera(event.getRenderer().getModel());
            ArmPoses.resetStretch(event.getRenderer().getModel());
        }

        @SubscribeEvent
        public static void onRenderPlayerPost(RenderPlayerEvent.Post<?> event) {
            ArmPoses.clearFilmingPose();
            ArmPoses.resetStretch(event.getRenderer().getModel());
        }
*///?} else {
        @SubscribeEvent
        public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
            ArmPoses.rememberForCamera(event.getRenderer().getModel());
            ArmPoses.resetStretch(event.getRenderer().getModel());
            PhoneItemRenderer.pushHolder(event.getEntity());
        }

        @SubscribeEvent
        public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
            PhoneItemRenderer.popHolder();
            ArmPoses.clearFilmingPose();
            ArmPoses.resetStretch(event.getRenderer().getModel());
        }
//?}

        /** 26.4 stellt die Modelle erst beim Zeichnen: Selfie-Arme vor der eigenen Hand zuruecknehmen (auch wenn andere Mods abbrechen). */
        @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
        public static void onRenderHand(net.neoforged.neoforge.client.event.RenderHandEvent event) {
            ArmPoses.clearFilmingPose();
        }

        @SubscribeEvent
        public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
            PhoneEvents.onLogin();
            ClientCall.reset();
            Messages.load();
            PhoneStorageImpl.enterWorld();
            PhoneNotifications.sync();
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            PhoneEvents.onLogout();
        }

        @SubscribeEvent
        public static void onShutdown(net.neoforged.neoforge.event.GameShuttingDownEvent event) {
//? if >=26.4 {
            /*PhoneRenderTargets.closeCamera();
            *///?}
            PhoneStorageImpl.flush();
        }

        /** Private Nachrichten (/msg) erscheinen als Mitteilung auf dem Handy. */
        @SubscribeEvent
        public static void onChat(ClientChatReceivedEvent.Player event) {
            ChatType.Bound bound = event.getBoundChatType();
            if (bound != null && bound.chatType().is(ChatType.MSG_COMMAND_INCOMING)) {
                PhoneNotifications.message(bound.name().getString(),
                        event.getPlayerChatMessage().decoratedContent().getString());
            }
        }

//? if >=26.4 {
/*        @SubscribeEvent
        public static void onFrameEnd(RenderFrameEvent.Post event) {
            if (SelfieCamera.isRendering()) return;
            HandScreens.flushMirror();
            CameraMode.endFrame(event.getPartialTick());
            SelfieCamera.onFrameEnd(); // @dev-line
        }
*///?} else {
        @SubscribeEvent
        public static void onFrameEnd(RenderFrameEvent.Post event) {
            CameraMode.endFrame(event.getPartialTick());
            SelfieCamera.onFrameEnd(); // @dev-line
        }
//?}

        // ------------------------------------------------------------ Foto-Modus

        /** Im Foto-Modus nur die eigene Kamera-Oberflaeche (und Anruf-Banner), keine Hotbar, kein Fadenkreuz. */
//? if >=26.4 {
/*        @SubscribeEvent
        public static void onGuiLayer(net.neoforged.neoforge.client.event.RenderHudLayerEvent.Pre event) {
            if (CameraMode.isActive() && !event.getName().getNamespace().equals(Blockphone.MOD_ID)) {
                event.setCanceled(true);
            }
        }
*///?} else {
        @SubscribeEvent
        public static void onGuiLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
            if (CameraMode.isActive() && !event.getName().getNamespace().equals(Blockphone.MOD_ID)) {
                event.setCanceled(true);
            }
        }
//?}

        /** Linksklick = Foto, Rechtsklick = Selbstausloeser; nichts abbauen oder benutzen. */
        @SubscribeEvent
        public static void onInteract(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
            if (!CameraMode.isActive()) return;
            event.setCanceled(true);
            event.setSwingHand(false);
            if (event.isAttack()) CameraMode.shutter();
            else if (event.isUseItem()) CameraMode.cycleTimer();
        }

        @SubscribeEvent
        public static void onScroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event) {
            if (!CameraMode.isActive() || Minecraft.getInstance().screen != null) return;
            CameraMode.zoomBy(event.getScrollDeltaY());
            event.setCanceled(true);
        }

        /** Esc beendet den Foto-Modus statt das Pausenmenue zu oeffnen. */
        @SubscribeEvent
        public static void onScreenOpen(net.neoforged.neoforge.client.event.ScreenEvent.Opening event) {
            if (CameraMode.isActive() && event.getNewScreen() instanceof net.minecraft.client.gui.screens.PauseScreen) {
                event.setCanceled(true);
                CameraMode.exit();
            }
        }

        @SubscribeEvent
        public static void tooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) {
            TotemClient.onTooltip(e.getItemStack(), e.getToolTip());
        }

    }
}
