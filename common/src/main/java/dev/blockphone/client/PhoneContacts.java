package dev.blockphone.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import java.util.UUID;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static dev.blockphone.client.PhoneScreen.*;

/** Anrufliste und gemeinsame Empfaengerauswahl fuer Nachrichten und Fotos. */
final class PhoneContacts {
    private final PhoneScreen screen;

    PhoneContacts(PhoneScreen screen) {
        this.screen = screen;
    }

    private static List<PlayerInfo> onlinePlayers() {
        Minecraft mc = Minecraft.getInstance();
        List<PlayerInfo> list = new ArrayList<>();
        if (mc.getConnection() == null || mc.player == null) return list;
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            if (!info.getProfile().getId().equals(mc.player.getUUID())) list.add(info);
        }
        list.sort(Comparator.comparing(i -> i.getProfile().getName().toLowerCase()));
        return list;
    }

    record Row(UUID id, String name, Messages.Chat chat, PlayerInfo info) {}

    /** Unterhaltungen (neueste zuerst), dann alle anderen Spieler, die online sind. */
    static List<Row> messageRows() {
        List<Row> rows = new ArrayList<>();
        List<PlayerInfo> online = onlinePlayers();
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (Map.Entry<UUID, Messages.Chat> e : Messages.list()) {
            PlayerInfo info = online.stream().filter(i -> i.getProfile().getId().equals(e.getKey())).findFirst().orElse(null);
            rows.add(new Row(e.getKey(), e.getValue().name, e.getValue(), info));
            seen.add(e.getKey());
        }
        for (PlayerInfo info : online) {
            if (seen.add(info.getProfile().getId())) rows.add(new Row(info.getProfile().getId(), info.getProfile().getName(), null, info));
        }
        return rows;
    }

    void renderContacts(GuiGraphics g, int mouseX, int mouseY) {
        var font = screen.fontForPage();
        g.drawString(font, Component.translatable("screen.blockphone.back"), screen.sx0() + 6, screen.sy0() + 18, 0xFF007AFF, false);
        g.drawString(font, Component.translatable("screen.blockphone.contacts"), screen.sx0() + 6, screen.sy0() + 32, COLOR_TEXT_DARK, false);

        List<PlayerInfo> players = onlinePlayers();
        int y = screen.listY();
        if (players.isEmpty()) {
            g.drawString(font, Component.translatable("screen.blockphone.nobody_online"), screen.sx0() + 6, y, COLOR_TEXT_GREY, false);
            return;
        }
        for (PlayerInfo info : players) {
            if (y > screen.sy1() - 24) break;
            boolean hover = inside(mouseX, mouseY, screen.sx0(), y - 2, screen.sx1() - screen.sx0(), ROW_H);
            g.fill(screen.sx0(), y - 2, screen.sx1(), y + 16, hover ? 0xFFE5E5EA : COLOR_WHITE);
            PlayerFaceRenderer.draw(g, info.getSkin(), screen.sx0() + 4, y, 12);
            g.drawString(font, info.getProfile().getName(), screen.sx0() + 20, y + 2, COLOR_TEXT_DARK, false);
            // Kamera-Symbol rechts
            int ix = screen.sx1() - 16;
            g.fill(ix, y + 3, ix + 7, y + 10, COLOR_FACETIME);
            g.fill(ix + 7, y + 4, ix + 10, y + 9, COLOR_FACETIME);
            g.fill(screen.sx0() + 20, y + 15, screen.sx1(), y + 16, 0xFFD1D1D6);
            y += ROW_H;
        }
        g.drawString(font, Component.translatable("screen.blockphone.tap_to_call"), screen.sx0() + 6, screen.sy1() - 20, COLOR_TEXT_GREY, false);
    }

    boolean click(double mouseX, double mouseY) {
        if (inside(mouseX, mouseY, screen.sx0(), screen.sy0() + 14, 60, 14)) {
            screen.go(Page.HOME);
            return true;
        }
        List<PlayerInfo> players = onlinePlayers();
        int y = screen.listY();
        for (PlayerInfo info : players) {
            if (y > screen.sy1() - 24) break;
            if (inside(mouseX, mouseY, screen.sx0(), y - 2, screen.sx1() - screen.sx0(), ROW_H)) {
                ClientCall.call(info.getProfile().getId());
                return true;
            }
            y += ROW_H;
        }
        return false;
    }
}
