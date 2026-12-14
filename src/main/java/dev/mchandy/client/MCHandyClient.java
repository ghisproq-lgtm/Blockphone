package dev.mchandy.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.mchandy.MCHandy;
import dev.mchandy.net.Payloads.CallState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.lwjgl.glfw.GLFW;

/** Client-Setup: Tasten, 3D-Renderer, Kamerabilder, Anruf-Banner, Klingelton. */
public final class MCHandyClient {
    public static final KeyMapping OPEN_PHONE = new KeyMapping(
            "key.mchandy.open_phone", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.mchandy");
    public static final KeyMapping ACCEPT = new KeyMapping(
            "key.mchandy.accept", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.mchandy");
    public static final KeyMapping DECLINE = new KeyMapping(
            "key.mchandy.decline", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.mchandy");

    public static final KeyMapping SWITCH_CAMERA = new KeyMapping(
            "key.mchandy.switch_camera", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.mchandy");

    private static int ringTicks;

    private MCHandyClient() {}

    @EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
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
        }

        /** Das 3D-Modell und das flache Inventar-Symbol zusaetzlich laden. */
        @SubscribeEvent
        public static void registerModels(ModelEvent.RegisterAdditional event) {
            event.register(PhoneItemRenderer.BODY_MODEL);
            event.register(PhoneItemRenderer.ICON_MODEL);
        }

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
            }, MCHandy.PHONE.get());
        }

        @SubscribeEvent
        public static void registerHud(RegisterGuiLayersEvent event) {
            event.registerAboveAll(CameraMode.LAYER, CameraMode::renderOverlay);
            event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "call_banner"),
                    CallBanner::render);
        }
    }

    @EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            Player player = mc.player;
            AutoShot.tick(mc);
            PhoneScreen.tickParked();
            PlayTest.tick(mc);
            PhoneStorageImpl.tick();
            while (OPEN_PHONE.consumeClick()) {
                if (CameraMode.isActive()) {
                    CameraMode.exit();
                    ClientHooks.openUnlocked();
                    continue;
                }
                if (player != null && mc.screen == null
                        && (player.getInventory().contains(MCHandy.PHONE.get().getDefaultInstance()) || TripodClient.hasPlacedPhone())) {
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
            playRingtone(mc);
        }

        private static void playRingtone(Minecraft mc) {
            CallState s = ClientCall.state();
            if (s == CallState.RINGING_IN) {
                // zwei kurze Glockentoene, dann Pause
                int t = ringTicks++ % 30;
                if (t == 0 || t == 4) {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, t == 0 ? 1.0f : 1.26f));
                }
            } else if (s == CallState.RINGING_OUT) {
                if (ringTicks++ % 40 == 0) {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 0.8f));
                }
            } else {
                ringTicks = 0;
            }
        }

        /** Im eigenen Kamerabild kein Namensschild ueber dem Kopf. */
        @SubscribeEvent
        public static void onNameTag(net.neoforged.neoforge.client.event.RenderNameTagEvent event) {
            if (SelfieCamera.hideOwnPhone() && event.getEntity() == Minecraft.getInstance().player) {
                event.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
            }
        }

        /** Weitwinkel nur fuer den Kamera-Durchgang. */
        @SubscribeEvent
        public static void onFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) {
            if (SelfieCamera.isRendering()) event.setFOV(SelfieCamera.fov());
            else if (CameraMode.isRendering()) event.setFOV(CameraMode.fov());
        }

        @SubscribeEvent
        public static void onFrame(RenderFrameEvent.Pre event) {
            SelfieCamera.onFrame(event.getPartialTick());
            AvatarCache.renderAll();
            HandScreens.update(net.minecraft.client.Minecraft.getInstance()); // Bildschirme der Handys in der Hand
            CameraMode.beginFrame(event.getPartialTick()); // zuletzt: das Hauptbild aus Sicht der Handy-Kamera
        }

        /** Merken, welcher Spieler gerade gezeichnet wird (fuer fremde Handy-Bildschirme). */
        @SubscribeEvent
        public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
            ArmPoses.resetStretch(event.getRenderer().getModel());
            PhoneItemRenderer.pushHolder(event.getEntity());
        }

        @SubscribeEvent
        public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
            PhoneItemRenderer.popHolder();
            ArmPoses.resetStretch(event.getRenderer().getModel());
        }

        @SubscribeEvent
        public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
            ClientCall.reset();
            Messages.load();
            PhoneStorageImpl.enterWorld();
            PhoneNotifications.sync();
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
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
            dev.mchandy.client.feed.FeedClient.clear();
            PlayerHeads.clear();
        }

        @SubscribeEvent
        public static void onShutdown(net.neoforged.neoforge.event.GameShuttingDownEvent event) {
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

        /** Testbefehl: /handytest [name] schickt eine Test-Nachricht, /handytest clear leert alles. */
        @SubscribeEvent
        public static void registerCommands(RegisterClientCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("handytest")
                    .executes(ctx -> handyTest("Steve"))
                    .then(Commands.literal("clear").executes(ctx -> {
                        PhoneNotifications.clear();
                        feedback("MC-Handy: Mitteilungen geleert");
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
                feedback("MC-Handy: Testbilder kommen gleich (screenshots/handyshot-*.png)");
                return 1;
            }));
        }

        @SubscribeEvent
        public static void onFrameEnd(RenderFrameEvent.Post event) {
            CameraMode.endFrame(event.getPartialTick());
            SelfieCamera.onFrameEnd();
        }

        // ------------------------------------------------------------ Foto-Modus

        /** Im Foto-Modus nur die eigene Kamera-Oberflaeche (und Anruf-Banner), keine Hotbar, kein Fadenkreuz. */
        @SubscribeEvent
        public static void onGuiLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
            if (CameraMode.isActive() && !event.getName().getNamespace().equals(MCHandy.MOD_ID)) {
                event.setCanceled(true);
            }
        }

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

        private static int handyTest(String name) {
            PhoneNotifications.message(name, "Hey, bist du online? Lass mal FaceTime machen!");
            feedback("MC-Handy: Test-Nachricht von " + name);
            return 1;
        }

        private static void feedback(String text) {
            Player player = Minecraft.getInstance().player;
            if (player != null) player.displayClientMessage(Component.literal(text), false);
        }
    }
}
