package dev.blockphone.client;

import dev.blockphone.net.PrivacyPayloads.BlockList;
import dev.blockphone.net.PrivacyPayloads.Blocked;
import dev.blockphone.net.PrivacyPayloads.MissedCall;
import dev.blockphone.net.PrivacyPayloads.SetBlocked;
import dev.blockphone.net.PrivacyPayloads.SetDnd;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import dev.blockphone.net.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "Nicht stoeren" und blockierte Spieler auf dem Client. Entschieden wird auf dem Server
 * (siehe PrivacyManager), hier wird nur gemeldet, angezeigt und leise gemacht.
 */
public final class PrivacyClient {
    private PrivacyClient() {}

    private static final String DND_KEY = "dnd";
    private static final Map<UUID, String> BLOCKED = new LinkedHashMap<>();

    // ------------------------------------------------------------ Nicht stoeren

    /** true, wenn "Nicht stoeren" an ist: kein Klingeln, kein Ton, keine Banner. */
    public static boolean dnd() {
        return PhoneSettings.getBool(DND_KEY, false);
    }

    public static void setDnd(boolean on) {
        PhoneSettings.setBool(DND_KEY, on);
        send(new SetDnd(on));
    }

    // ------------------------------------------------------------ Blockieren

    public static boolean isBlocked(UUID id) {
        return id != null && BLOCKED.containsKey(id);
    }

    /** Blockierte Spieler mit Namen, in der Reihenfolge des Blockierens. */
    public static List<Map.Entry<UUID, String>> blocked() {
        return new ArrayList<>(BLOCKED.entrySet());
    }

    /** true, wenn der Server Blockieren kennt (neuere Handy-Version). */
    public static boolean available() {
        var conn = Minecraft.getInstance().getConnection();
        return conn != null && PacketDistributor.canSendToServer(SetBlocked.TYPE);
    }

    public static boolean setBlocked(UUID id, String name, boolean block) {
        if (id == null || !available()) {
            Minecraft mc = Minecraft.getInstance();
            SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    Component.translatable("settings.blockphone.block_unavailable"), Component.empty());
            return false;
        }
        if (block && !isBlocked(id) && BLOCKED.size() >= dev.blockphone.net.PrivacyPayloads.MAX_BLOCKED) {
            SystemToast.addOrUpdate(Minecraft.getInstance().getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    Component.translatable("settings.blockphone.block_full"), Component.empty());
            return false;
        }
        // Nur die vom Server bestaetigte Liste anzeigen.
        send(new SetBlocked(id, name, block));
        return true;
    }

    // ------------------------------------------------------------ vom Server

    public static void onBlockList(BlockList msg) {
        BLOCKED.clear();
        for (Blocked b : msg.list()) BLOCKED.put(b.id(), b.name());
    }

    /** Anruf waehrend "Nicht stoeren": nur still in die Mitteilungen. */
    public static void onMissedCall(MissedCall msg) {
        PhoneNotifications.missedCall(msg.name());
    }

    public static void onLogin() {
        BLOCKED.clear();
        if (dnd()) send(new SetDnd(true));
    }

    public static void onLogout() {
        BLOCKED.clear();
    }

    private static void send(CustomPacketPayload payload) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn != null && PacketDistributor.canSendToServer(payload.type())) PacketDistributor.sendToServer(payload);
    }

    // ------------------------------------------------------------ Anzeige

    private static final String[] MOON = {
            "..###..",
            ".###...",
            "###....",
            "###....",
            "###....",
            ".###...",
            "..###..",
    };

    /** Mond-Symbol (7 x 7 Pixel) fuer die Statusleiste, wenn "Nicht stoeren" an ist. */
    public static void drawStatusIcons(GuiGraphics g, int x, int y, int color) {
        if (!dnd()) return;
        for (int r = 0; r < MOON.length; r++) {
            String row = MOON[r];
            for (int c = 0; c < row.length(); c++) {
                if (row.charAt(c) == '#') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
            }
        }
    }
}
