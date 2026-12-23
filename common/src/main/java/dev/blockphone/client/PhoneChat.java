package dev.blockphone.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.EditBox;
import dev.blockphone.api.client.PhoneUi;
import net.minecraft.util.FormattedCharSequence;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

import static dev.blockphone.client.PhoneScreen.*;

/** Nachrichtenliste, Unterhaltung und Eingaben im Chat. */
final class PhoneChat {
    private final PhoneScreen screen;

    PhoneChat(PhoneScreen screen) {
        this.screen = screen;
    }

    private record PhotoHit(int x, int y, int w, int h, java.io.File file) {}
    private final List<PhotoHit> photoHits = new ArrayList<>();
    private static final int COLOR_BLUE = 0xFF0A84FF;
    private static final int COLOR_BUBBLE_OTHER = 0xFFE5E5EA;
    private static final java.util.Map<UUID, String> DRAFTS = new java.util.HashMap<>();
    private UUID chatWith;

    static void clearDrafts() { DRAFTS.clear(); }

    String draft() { return DRAFTS.getOrDefault(chatWith, ""); }

    void remember(String text) {
        if (chatWith == null) return;
        if (text.isEmpty()) DRAFTS.remove(chatWith);
        else DRAFTS.put(chatWith, text);
    }

    private String chatName = "";
    private int scroll;
    private final ChatExtras chatExtras = new ChatExtras();

    void open(UUID id, String name) {
        chatWith = id;
        chatName = name;
        scroll = 0;
        chatExtras.closeMenu();
        Messages.markRead(id);
        photoHits.clear();
    }

    UUID partner() { return chatWith; }
    void openMenu() { chatExtras.openMenu(); }

    void back() {
        if (chatExtras.isMenuOpen()) chatExtras.closeMenu();
        else screen.go(Page.MESSAGES);
    }

    void scroll(double scrollY) {
        scroll = Math.max(0, scroll + (int) (scrollY * 12));
    }

    void renderOverlay(GuiGraphics g, int mouseX, int mouseY) {
        var font = screen.fontForPage();
        ChatExtras.drawBlockedBand(g, font, chatWith, screen.sx0(), chatTop(), screen.sx1());
        chatExtras.renderMenu(g, font, chatWith, chatName, screen.sx0(), screen.sy0(), screen.sx1(), screen.sy1() - 8, mouseX, mouseY);
    }

    private static final int MSG_ROW_H = 24;

    void renderMessageList(GuiGraphics g, int mouseX, int mouseY) {
        var font = screen.fontForPage();
        g.drawString(font, Component.translatable("screen.blockphone.back"), screen.sx0() + 6, screen.sy0() + 18, 0xFF007AFF, false);
        g.drawString(font, Component.translatable("screen.blockphone.messages"), screen.sx0() + 6, screen.sy0() + 32, COLOR_TEXT_DARK, false);
        List<PhoneContacts.Row> rows = PhoneContacts.messageRows();
        int y = screen.listY();
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("screen.blockphone.no_chats"), screen.sx0() + 6, y, COLOR_TEXT_GREY, false);
            return;
        }
        int w = screen.sx1() - screen.sx0();
        for (PhoneContacts.Row r : rows) {
            if (y > screen.sy1() - 30) break;
            boolean hover = inside(mouseX, mouseY, screen.sx0(), y - 2, w, MSG_ROW_H);
            g.fill(screen.sx0(), y - 2, screen.sx1(), y + MSG_ROW_H - 2, hover ? 0xFFE5E5EA : COLOR_WHITE);
            PlayerFaceRenderer.draw(g, PlayerHeads.skin(r.id()), screen.sx0() + 4, y + 2, 14);
            boolean unread = r.chat() != null && r.chat().unread > 0;
            g.drawString(font, font.plainSubstrByWidth(r.name(), w - 60), screen.sx0() + 22, y + 1, COLOR_TEXT_DARK, false);
            String preview;
            if (r.chat() != null && !r.chat().msgs.isEmpty()) {
                Messages.Msg last = r.chat().msgs.get(r.chat().msgs.size() - 1);
                preview = (last.mine ? I18n.get("screen.blockphone.you") + " " : "") + last.text;
                String time = stamp(last);
                g.drawString(font, time, screen.sx1() - 4 - font.width(time), y + 1, COLOR_TEXT_GREY, false);
            } else {
                preview = I18n.get("screen.blockphone.new_chat");
            }
            g.drawString(font, font.plainSubstrByWidth(preview, w - 34), screen.sx0() + 22, y + 11, COLOR_TEXT_GREY, false);
            if (unread) circle(g, screen.sx1() - 8, y + 14, 3, COLOR_BLUE);
            g.fill(screen.sx0() + 22, y + MSG_ROW_H - 3, screen.sx1(), y + MSG_ROW_H - 2, 0xFFD1D1D6);
            y += MSG_ROW_H;
        }
    }

    /** Kurze Minecraft-Uhrzeit einer Nachricht (heute "HH:MM", sonst "Tag N"). */
    static String stamp(Messages.Msg m) {
        return dev.blockphone.api.client.GameClock.shortStamp(m.gameTime());
    }

    private int chatTop() { return screen.sy0() + 32; }
    private int chatBottom() { return screen.sy1() - 26; }

    void renderChat(GuiGraphics g, int mouseX, int mouseY) {
        var font = screen.fontForPage();
        Messages.markRead(chatWith);
        g.fill(screen.sx0(), screen.sy0(), screen.sx1(), chatTop(), 0xFFF9F9F9);
        g.drawString(font, "< " + I18n.get("screen.blockphone.messages"), screen.sx0() + 4, screen.sy0() + 18, 0xFF007AFF, false);
        String title = font.plainSubstrByWidth(chatName, 52);
        g.drawString(font, title, screen.sx1() - 18 - font.width(title), screen.sy0() + 18, COLOR_TEXT_DARK, false);
        ChatExtras.drawInfoButton(g, screen.sx1() - 9, screen.sy0() + 22, ChatExtras.infoHit(mouseX, mouseY, screen.sx1() - 9, screen.sy0() + 22));
        g.fill(screen.sx0(), chatTop() - 1, screen.sx1(), chatTop(), 0xFFD1D1D6);

        // Senden-Knopf
        int bx = screen.sx1() - 12, by = screen.sy1() - 15;
        boolean hover = inCircle(mouseX, mouseY, bx, by, 7);
        circle(g, bx, by, 7, hover ? 0xFF3395FF : COLOR_BLUE);
        g.fill(bx - 1, by - 4, bx + 1, by + 4, COLOR_WHITE);
        g.fill(bx - 3, by - 2, bx + 3, by - 1, COLOR_WHITE);
        ChatExtras.drawPlusButton(g, screen.sx0() + 11, by, ChatExtras.plusHit(mouseX, mouseY, screen.sx0() + 11, by));

        Messages.Chat chat = Messages.chat(chatWith);
        if (chat == null || chat.msgs.isEmpty()) {
            String hi = I18n.get("screen.blockphone.say_hi");
            g.drawString(font, hi, screen.cx() - font.width(hi) / 2, (chatTop() + chatBottom()) / 2, COLOR_TEXT_GREY, false);
            return;
        }
        int maxW = (screen.sx1() - screen.sx0()) * 7 / 10;
        photoHits.clear();
        // von unten nach oben aufbauen
        screen.scissor(g, screen.sx0(), chatTop(), screen.sx1(), chatBottom());
        int y = chatBottom() - 4 + scroll;
        long nextTime = Long.MAX_VALUE;
        for (int i = chat.msgs.size() - 1; i >= 0 && y > chatTop() - 200; i--) {
            Messages.Msg m = chat.msgs.get(i);
            if (m.photo != null) {
                // Foto als Bild in der Unterhaltung (antippen = gross ansehen)
                int bw = 48, bh = 85;
                y -= bh;
                int x0 = m.mine ? screen.sx1() - 5 - bw : screen.sx0() + 5;
                java.io.File f = m.photoFile();
                int bubble = m.mine ? COLOR_BLUE : COLOR_BUBBLE_OTHER;
                roundedRect(g, x0 - 2, y - 2, x0 + bw + 2, y + bh + 2, 6, bubble);
                Photos.Image t = f.exists() ? Photos.thumb(f) : null;
                if (t != null) blitFit(g, t, x0, y, bw, bh, true);
                else g.fill(x0, y, x0 + bw, y + bh, 0xFFC7C7CC);
                PhoneUi.cornerMask(g, x0, y, x0 + bw, y + bh, PhoneUi.innerRadius(6, 2), bubble); // Foto-Ecken konzentrisch
                if (y + bh > chatTop() && y < chatBottom() && f.exists()) photoHits.add(new PhotoHit(x0, y, bw, bh, f));
                y -= 2;
            } else {
                List<FormattedCharSequence> lines = font.split(Component.literal(m.text), maxW - 8);
                int bw = 0;
                for (FormattedCharSequence l : lines) bw = Math.max(bw, font.width(l));
                bw += 8;
                int bh = lines.size() * 9 + 5;
                y -= bh;
                int x0 = m.mine ? screen.sx1() - 5 - bw : screen.sx0() + 5;
                roundedRect(g, x0, y, x0 + bw, y + bh, 4, m.mine ? COLOR_BLUE : COLOR_BUBBLE_OTHER);
                int ty = y + 3;
                for (FormattedCharSequence l : lines) {
                    g.drawString(font, l, x0 + 4, ty, m.mine ? COLOR_WHITE : COLOR_TEXT_DARK, false);
                    ty += 9;
                }
            }
            y -= 3;
            // Uhrzeit ueber einer Gruppe (mehr als 5 Minuten Abstand zur vorigen Nachricht)
            boolean first = i == 0 || m.time - chat.msgs.get(i - 1).time > 5 * 60_000;
            if (first) {
                y -= 10;
                String t = dev.blockphone.api.client.GameClock.dayAndTime(m.gameTime());
                g.drawString(font, t, screen.cx() - font.width(t) / 2, y, COLOR_TEXT_GREY, false);
                y -= 2;
            }
        }
        g.disableScissor();
        // nicht ueber den Anfang hinaus scrollen
        if (y > chatTop() + 4 && scroll > 0) scroll = Math.max(0, scroll - (y - chatTop() - 4));
    }

    void sendDraft(EditBox input) {
        String text = input.getValue();
        if (chatWith != null && Messages.send(chatWith, chatName, text)) {
            input.setValue("");
            scroll = 0;
        }
    }

    boolean clickList(double mouseX, double mouseY) {
        if (inside(mouseX, mouseY, screen.sx0(), screen.sy0() + 14, 60, 14)) { screen.go(Page.HOME); return true; }
        int y = screen.listY();
        for (PhoneContacts.Row r : PhoneContacts.messageRows()) {
            if (y > screen.sy1() - 30) break;
            if (inside(mouseX, mouseY, screen.sx0(), y - 2, screen.sx1() - screen.sx0(), MSG_ROW_H)) {
                screen.openChat(r.id(), r.name());
                return true;
            }
            y += MSG_ROW_H;
        }
        return false;
    }

    boolean clickChat(double mouseX, double mouseY, EditBox input) {
        if (chatExtras.clickMenu(chatWith, chatName, mouseX, mouseY, screen.sx0(), screen.sx1(), screen.sy1() - 8)) return true;
        if (ChatExtras.infoHit(mouseX, mouseY, screen.sx1() - 9, screen.sy0() + 22)) { chatExtras.openMenu(); return true; }
        if (ChatExtras.plusHit(mouseX, mouseY, screen.sx0() + 11, screen.sy1() - 15)) { screen.pickPhotoFor(chatWith, chatName); return true; }
        if (inside(mouseX, mouseY, screen.sx0(), screen.sy0() + 14, 70, 14)) { screen.go(Page.MESSAGES); return true; }
        for (PhotoHit h : photoHits) {
            if (inside(mouseX, mouseY, h.x(), h.y(), h.w(), h.h())) {
                screen.openPhoto(h.file(), Page.CHAT);
                return true;
            }
        }
        if (inCircle(mouseX, mouseY, screen.sx1() - 12, screen.sy1() - 15, 8)) { sendDraft(input); return true; }
        return false;
    }
}
