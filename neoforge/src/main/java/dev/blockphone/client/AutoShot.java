package dev.blockphone.client;

import dev.blockphone.Blockphone;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Nur fuer das Testfenster (gradlew runClientTest, -Dblockphone.autoshot=true):
 * Welt laden, Handy in die Hand, Testbilder speichern, Spiel beenden.
 */
public final class AutoShot {
    private AutoShot() {}

    private static final boolean ENABLED = Boolean.getBoolean("blockphone.autoshot");
    private static int ticks;

    private static final String ROLE = System.getProperty("blockphone.autoshot.role", "");
    private static int activeTicks;
    private static boolean photoSent, done;

    private static boolean sized;

    /** Fenstergroesse fuer die Testbilder, z. B. -Dblockphone.autoshot.size=1920x1080 (ueber JAVA_TOOL_OPTIONS). */
    public static void resizeOnce(Minecraft mc) {
        if (sized) return;
        sized = true;
        String size = System.getProperty("blockphone.autoshot.size", "");
        String[] wh = size.split("x");
        if (wh.length != 2) return;
        try {
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
        } catch (NumberFormatException ignored) {
        }
    }

    static void tick(Minecraft mc) {
        if (ENABLED) resizeOnce(mc);
        if (!ENABLED || mc.player == null || mc.level == null) return;
        if (ROLE.equals("caller")) { caller(mc); return; }
        if (ROLE.equals("callee")) { callee(mc); return; }
        if (ROLE.equals("apps")) { apps(mc); return; }
        if (ROLE.equals("group_host")) { groupHost(mc); return; }
        if (ROLE.equals("group_member")) { groupMember(mc); return; }
        if (ROLE.equals("behavior")) { BehaviorTest.tick(mc); return; }
        if (ROLE.equals("privacy_a")) { PrivacyAutoTest.a(mc); return; }
        if (ROLE.equals("privacy_b")) { PrivacyAutoTest.b(mc); return; }
        if (ROLE.equals("hand")) { HandTest.tick(mc); return; }
        if (ROLE.equals("feed_a")) { dev.blockphone.client.feed.FeedTest.a(mc); return; }
        if (ROLE.equals("feed_b")) { dev.blockphone.client.feed.FeedTest.b(mc); return; }
        ticks++;
        if (ticks == 60 && mc.getSingleplayerServer() != null) {
            var uuid = mc.player.getUUID();
            String hand = System.getProperty("blockphone.autoshot.hand", "main");
            mc.getSingleplayerServer().execute(() -> {
                ServerPlayer sp = mc.getSingleplayerServer().getPlayerList().getPlayer(uuid);
                if (sp == null) return;
                sp.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                sp.setItemInHand(hand.equals("off") ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                        new ItemStack(Blockphone.PHONE.get()));
                sp.connection.teleport(sp.getX(), sp.getY(), sp.getZ(), sp.getYRot(), 0f);
            });
        }
        if (ticks == 150) grab(mc, "fp_main_idle");
        if (ticks == 160) SelfieCamera.requestShots();
        // Nachrichten-App testen (ausgedachter Absender, nur lokal)
        java.util.UUID fake = java.util.UUID.fromString("00000000-0000-0000-0000-00000000beef");
        if (ticks == 300) {
            long now = System.currentTimeMillis();
            Messages.onIncoming(new dev.blockphone.net.Payloads.IncomingMessage(fake, "Tester2", "yo bist du da?", now - 60_000));
            Messages.onIncoming(new dev.blockphone.net.Payloads.IncomingMessage(fake, "Tester2",
                    "komm mal zum Haus, ich hab was gebaut. Bring Holz mit wenn du hast", now));
            mc.setScreen(PhoneScreen.unlocked());
        }
        if (ticks == 340) grab(mc, "msg_home");
        if (ticks == 350 && mc.screen instanceof PhoneScreen ps) ps.debugShow("messages", null, null, null);
        if (ticks == 380) grab(mc, "msg_list");
        if (ticks == 390 && mc.screen instanceof PhoneScreen ps) ps.debugShow("send", fake, "Tester2", "bin unterwegs, 2 min");
        if (ticks == 400 && mc.screen instanceof PhoneScreen ps) ps.debugShow("chat", fake, "Tester2", "Holz hab ich");
        if (ticks == 430) grab(mc, "msg_chat");
        if (ticks == 450) {
            mc.setScreen(null);
            var uuid = mc.player.getUUID();
            mc.getSingleplayerServer().execute(() -> {
                ServerPlayer sp = mc.getSingleplayerServer().getPlayerList().getPlayer(uuid);
                if (sp == null) return;
                sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Blockphone.PHONE.get()));
            });
        }
        if (ticks == 500) grab(mc, "fp_off_idle");
        if (ticks == 505) ArmPoses.debugUntil = System.currentTimeMillis() + 3000;
        if (ticks == 540) grab(mc, "fp_off_call");
        // Kamera-App: Foto-Modus, Selfie und Rueckkamera, dann Galerie
        if (ticks == 560) CameraMode.enter();
        if (ticks == 590) grab(mc, "cam_selfie");
        if (ticks == 592) CameraMode.shutter();
        if (ticks == 600) grab(mc, "cam_after_shot");
        if (ticks == 610) { SelfieCamera.toggle(); CameraMode.zoomBy(4); }
        if (ticks == 640) grab(mc, "cam_back");
        if (ticks == 645) CameraMode.shutter();
        if (ticks == 670) {
            CameraMode.exit();
            SelfieCamera.toggle();
            mc.setScreen(PhoneScreen.unlocked());
        }
        if (ticks == 690) grab(mc, "phone_home");
        if (ticks == 695 && mc.screen instanceof PhoneScreen ps) ps.debugShow("gallery", null, null, null);
        if (ticks == 730) grab(mc, "gallery");
        if (ticks == 735 && mc.screen instanceof PhoneScreen ps) ps.debugShow("photo", null, null, null);
        if (ticks == 770) grab(mc, "photo_view");
        // Foto verschicken (an einen ausgedachten Spieler: der Server setzt die Teile zusammen und
        // hebt es auf) und ein Foto "empfangen"
        if (ticks == 775 && !Photos.list().isEmpty()) {
            java.io.File f = Photos.list().get(0);
            Messages.sendPhoto(fake, "Tester2", f);
            byte[] jpeg = Messages.encodePhoto(Photos.list().get(Photos.list().size() - 1));
            if (jpeg != null) {
                Messages.onIncomingPhoto(new dev.blockphone.net.Payloads.IncomingPhoto(fake, "Tester2", jpeg, System.currentTimeMillis()));
            }
        }
        if (ticks == 800 && mc.screen instanceof PhoneScreen ps) ps.debugShow("chat", fake, "Tester2", "");
        if (ticks == 840) grab(mc, "chat_photo");
        if (ticks == 860) mc.stop();
    }

    static void grab(Minecraft mc, String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "handyshot-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    // ------------------------------------------------------------ Zwei-Fenster-Test im LAN

    private static java.util.UUID other(Minecraft mc) {
        if (mc.getConnection() == null) return null;
        for (var info : mc.getConnection().getOnlinePlayers()) {
            if (!info.getProfile().getId().equals(mc.player.getUUID())) return info.getProfile().getId();
        }
        return null;
    }

    /** Fenster 1: Welt im LAN oeffnen, dem zweiten Spieler ein Handy geben, ihn anrufen, Foto schicken. */
    private static void caller(Minecraft mc) {
        ticks++;
        var server = mc.getSingleplayerServer();
        if (ticks == 60 && server != null) {
            var uuid = mc.player.getUUID();
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
                if (sp != null) sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blockphone.PHONE.get()));
            });
            server.setUsesAuthentication(false); // Testnamen haben kein Konto
            server.publishServer(net.minecraft.world.level.GameType.CREATIVE, true, 25599);
        }
        java.util.UUID other = other(mc);
        if (ticks > 80 && other != null && ticks % 20 == 0 && ClientCall.state() == dev.blockphone.net.Payloads.CallState.NONE && activeTicks == 0) {
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(other);
                if (sp != null && !sp.getMainHandItem().is(Blockphone.PHONE.get())) {
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blockphone.PHONE.get()));
                }
            });
            ClientCall.call(other);
        }
        if (ClientCall.state() == dev.blockphone.net.Payloads.CallState.ACTIVE) {
            activeTicks++;
            if (activeTicks == 85) grab(mc, "lan_call_hand"); // Menue zu: Handy in der Hand
            if (activeTicks == 90) mc.setScreen(PhoneScreen.unlocked());
            if (activeTicks == 160) grab(mc, "lan_call_caller");
            if (activeTicks == 170 && !photoSent && other != null && !Photos.list().isEmpty()) {
                photoSent = Messages.sendPhoto(other, "Tester4", Photos.list().get(0));
            }
        }
        if (activeTicks >= 400 || ticks > 6000) mc.stop();
    }

    /** Fenster 2: Anruf annehmen, Bild vom Anrufer speichern, auf das Foto warten. */
    private static void callee(Minecraft mc) {
        ticks++;
        if (ClientCall.state() == dev.blockphone.net.Payloads.CallState.RINGING_IN) ClientCall.accept();
        if (ClientCall.state() == dev.blockphone.net.Payloads.CallState.ACTIVE) {
            activeTicks++;
            if (activeTicks == 20) mc.setScreen(PhoneScreen.unlocked());
            if (activeTicks == 150) grab(mc, "lan_call_callee");
        }
        java.util.UUID other = other(mc);
        if (!done && other != null) {
            Messages.Chat chat = Messages.chat(other);
            if (chat != null && chat.msgs.stream().anyMatch(m -> m.photo != null && !m.mine)) {
                done = true;
                ticks = 100_000;
                if (ClientCall.state().isLive()) ClientCall.declineOrHangUp();
                PhoneScreen ps = PhoneScreen.unlocked();
                mc.setScreen(ps);
                ps.debugShow("chat", other, chat.name, "");
            }
        }
        if (done && ticks == 100_060) grab(mc, "lan_photo_callee");
        if (ticks == 100_080 || (!done && ticks > 3000)) mc.stop();
    }

    // ------------------------------------------------------------ Drei-Fenster-Test: Gruppenanruf

    private static java.util.List<java.util.UUID> others(Minecraft mc) {
        java.util.List<java.util.UUID> list = new java.util.ArrayList<>();
        if (mc.getConnection() == null) return list;
        for (var info : mc.getConnection().getOnlinePlayers()) {
            if (!info.getProfile().getId().equals(mc.player.getUUID())) list.add(info.getProfile().getId());
        }
        list.sort(java.util.Comparator.comparing(java.util.UUID::toString));
        return list;
    }

    private static boolean started, invited;
    private static int groupTicks, afterTicks;

    /** Fenster 1: Welt im LAN oeffnen, beide anderen anrufen (der zweite wird dazugeholt), Knoepfe testen, auflegen. */
    private static void groupHost(Minecraft mc) {
        ticks++;
        var server = mc.getSingleplayerServer();
        var state = ClientCall.state();
        if (ticks == 60 && server != null) {
            server.setUsesAuthentication(false); // Testnamen haben kein Konto
            server.publishServer(net.minecraft.world.level.GameType.CREATIVE, true, 25599);
        }
        java.util.List<java.util.UUID> others = others(mc);
        if (ticks > 60 && ticks % 20 == 0 && server != null) {
            java.util.List<java.util.UUID> everyone = new java.util.ArrayList<>(others);
            everyone.add(mc.player.getUUID());
            server.execute(() -> {
                for (java.util.UUID id : everyone) {
                    ServerPlayer sp = server.getPlayerList().getPlayer(id);
                    if (sp != null && !sp.getMainHandItem().is(Blockphone.PHONE.get())) {
                        sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blockphone.PHONE.get()));
                    }
                }
            });
        }
        if (!started && others.size() >= 2 && ticks > 200 && state == dev.blockphone.net.Payloads.CallState.NONE) {
            started = true;
            ClientCall.call(others.get(0));
        }
        if (started && !invited && state == dev.blockphone.net.Payloads.CallState.ACTIVE) {
            invited = true;
            mc.setScreen(PhoneScreen.unlocked());
            ClientCall.call(others.get(1));
        }
        if (invited && ClientCall.members().size() == 2 && groupTicks == 5) grab(mc, "group_host_ringing");
        if (invited && ClientCall.joined().size() == 2) {
            groupTicks++;
            if (groupTicks == 160) grab(mc, "group_host");
            if (groupTicks == 170) { ClientCall.setMuted(true); SelfieCamera.toggleWide(); }
            if (groupTicks == 240) grab(mc, "group_host_muted_wide");
            if (groupTicks == 250 && mc.screen instanceof PhoneScreen ps) ps.openAddPerson();
            if (groupTicks == 270) grab(mc, "group_host_add");
            if (groupTicks == 280) ClientCall.declineOrHangUp();
        } else if (invited && groupTicks < 160 && ClientCall.members().size() == 2) {
            groupTicks = Math.min(groupTicks + 1, 6);
        }
        if (groupTicks >= 280) afterTicks++;
        if (afterTicks == 60) grab(mc, "group_host_ended");
        if (afterTicks >= 500 || ticks > 9000) mc.stop();
    }

    private static boolean wasGroup;
    private static int memberActive;

    /** Fenster 2 und 3: annehmen, Bilder speichern, nach dem Auflegen des Gastgebers weiter zu zweit. */
    private static void groupMember(Minecraft mc) {
        ticks++;
        String me = mc.player.getGameProfile().getName().toLowerCase(java.util.Locale.ROOT);
        var state = ClientCall.state();
        if (state == dev.blockphone.net.Payloads.CallState.RINGING_IN) {
            memberActive = 0;
            if (ticks % 40 == 0) grab(mc, "group_" + me + "_incoming");
            if (ticks % 40 == 30) ClientCall.accept();
        }
        if (state == dev.blockphone.net.Payloads.CallState.ACTIVE) {
            memberActive++;
            if (memberActive == 10 && !(mc.screen instanceof PhoneScreen)) mc.setScreen(PhoneScreen.unlocked());
            int joined = ClientCall.joined().size();
            if (joined == 2) {
                groupTicks++;
                if (groupTicks == 150) grab(mc, "group_" + me);
                wasGroup = true;
            }
            if (wasGroup && joined == 1) {
                afterTicks++;
                if (afterTicks == 80) grab(mc, "group_" + me + "_after");
            }
        }
        if (afterTicks >= 80 && ticks % 20 == 0 && afterTicks < 1000) {
            afterTicks = 1000;
            done = true;
        }
        if (done) {
            groupTicks = -100_000;
            if (++activeTicks == 40) mc.stop();
        }
        if (ticks > 9000) mc.stop();
    }

    // ------------------------------------------------------------ Apps von Zusatzmods

    /** Startbildschirm, jede App eines Zusatzmods, dann eine Mitteilung per Befehl (blockphone.autoshot.command). */
    private static void fakeCall(dev.blockphone.net.Payloads.CallState state) {
        java.util.UUID id = java.util.UUID.nameUUIDFromBytes("OfflinePlayer:Tester2".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        ClientCall.onState(new dev.blockphone.net.Payloads.CallStateMsg(1, state, id, "Tester2", 5000,
                java.util.List.of(new dev.blockphone.net.Payloads.Member(id, "Tester2", false, false, false))));
    }

    private static void apps(Minecraft mc) {
        ticks++;
        var server = mc.getSingleplayerServer();
        if (ticks == 40 && server != null) {
            var uuid = mc.player.getUUID();
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
                if (sp != null) sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blockphone.PHONE.get()));
            });
        }
        if (ticks == 60) mc.setScreen(PhoneScreen.unlocked());
        if (ticks == 80) grab(mc, "apps_home");
        java.util.List<dev.blockphone.api.client.PhoneApp> addOns = dev.blockphone.api.client.PhoneApps.all().stream()
                .filter(a -> Boolean.getBoolean("blockphone.autoshot.allapps") // auch eigene Apps (Karte, Radar, ...)
                        || !a.id().getNamespace().equals(Blockphone.MOD_ID))
                .filter(a -> !a.id().getNamespace().equals("apitest")).toList(); // kommt erst waehrend ApiTest dazu
        for (int i = 0; i < addOns.size(); i++) {
            var id = addOns.get(i).id();
            int t0 = 100 + i * 60;
            if (ticks == t0) dev.blockphone.api.client.PhoneApps.open(id);
            if (ticks == t0 + 25) grab(mc, "app_" + id.getNamespace() + "_" + id.getPath());
        }
        // Toene-Seite der Einstellungen und Config-Knopf in der Mod-Liste
        int toneStart = 100 + addOns.size() * 60;
        if (ticks >= toneStart && ticks < toneStart + ToneTest.TICKS) ToneTest.tick(mc, ticks - toneStart);
        int end = toneStart + ToneTest.TICKS;
        String command = System.getProperty("blockphone.autoshot.command", "");
        if (ticks == end) {
            mc.setScreen(null);
            if (!command.isEmpty()) mc.player.connection.sendCommand(command);
        }
        if (ticks == end + 15) grab(mc, "apps_toast");
        if (ticks == end + 20) mc.setScreen(PhoneScreen.unlocked());
        if (ticks == end + 45) grab(mc, "apps_badge");
        if (ticks == end + 50) mc.setScreen(null);
        if (ticks == end + 75) grab(mc, "apps_lockscreen");
        if (ticks == end + 80) mc.setScreen(new PhoneScreen()); // Sperrbildschirm im Menue, gleich wie in der Hand
        if (ticks == end + 100) grab(mc, "apps_lockscreen_menu");
        if (ticks == end + 102 && mc.screen instanceof PhoneScreen ps) {
            ps.debugShow("tap_note", null, null, null);
            com.mojang.logging.LogUtils.getLogger().info("SPERRTEST Klick auf Mitteilung oeffnet: {}", ps.openAppId());
            mc.setScreen(new PhoneScreen());
        }
        if (ticks == end + 105 && mc.screen instanceof PhoneScreen ps) ps.debugShow("tap_lock", null, null, null);
        if (ticks == end + 120) grab(mc, "apps_mirror");
        // Klick neben das Handy: die Seite bleibt auf dem Handy in der Hand, beim Oeffnen geht es dort weiter
        var maps = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "maps");
        var settings = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "settings");
        if (ticks == end + 125) dev.blockphone.api.client.PhoneApps.open(maps);
        if (ticks == end + 150 && mc.screen instanceof PhoneScreen ps) ps.mouseClicked(3, 3, 0);
        if (ticks == end + 175) grab(mc, "parked_maps");
        if (ticks == end + 180) ClientHooks.openPhone();
        if (ticks == end + 200) grab(mc, "parked_maps_resumed");
        if (ticks == end + 205) dev.blockphone.api.client.PhoneApps.open(settings);
        if (ticks == end + 215 && mc.screen instanceof PhoneScreen ps) ps.mouseClicked(3, 3, 0);
        if (ticks == end + 235) grab(mc, "parked_settings");
        if (ticks == end + 240) ClientHooks.openPhone();
        if (ticks == end + 245 && mc.screen != null) mc.screen.onClose(); // normal zu = wieder gesperrt
        if (ticks == end + 265) grab(mc, "parked_closed");
        // Nachgestellte Anrufe: Handy in der Hand und Menue muessen gleich aussehen
        if (ticks == end + 270) fakeCall(dev.blockphone.net.Payloads.CallState.RINGING_IN);
        if (ticks == end + 290) grab(mc, "call_in_hand");
        if (ticks == end + 292) ClientHooks.openPhone();
        if (ticks == end + 310) grab(mc, "call_in_menu");
        if (ticks == end + 312) { mc.setScreen(null); fakeCall(dev.blockphone.net.Payloads.CallState.ACTIVE); }
        if (ticks == end + 340) grab(mc, "call_active_hand");
        if (ticks == end + 342) ClientHooks.openPhone();
        if (ticks == end + 360) grab(mc, "call_active_menu");
        if (ticks == end + 365) { ClientCall.reset(); mc.setScreen(null); }
        // Chat -> Plus -> Galerie -> Abbrechen muss wieder beim selben Empfaenger landen.
        if (ticks == end + 370) mc.setScreen(PhoneScreen.unlocked());
        if (ticks >= end + 370 && ticks < end + 410 && mc.screen instanceof PhoneScreen ps) {
            var id = mc.player.getUUID();
            int step = ticks - end - 370;
            if (step == 0) ps.debugShow("chat", id, mc.player.getGameProfile().getName(), "");
            if (step == 10) grab(mc, "chat");
            if (step == 12) ps.debugShow("tap_plus", null, null, null);
            if (step == 22) grab(mc, "chat_picker");
            if (step == 25) {
                boolean leftChat = !ps.isReading(id);
                ps.debugShow("tap_cancel", null, null, null);
                if (!leftChat || !ps.isReading(id)) throw new AssertionError("Chat -> Galerie -> Chat");
                com.mojang.logging.LogUtils.getLogger().info("CHATTEST OK");
            }
        }
        if (ticks == end + 410) mc.setScreen(null);
        if (ticks >= end + 415) ApiTest.tick(mc, ticks - end - 415);
        if (ticks == end + 485) mc.stop();
    }
}
