package dev.blockphone.client;

import dev.blockphone.api.client.GameClock;
import dev.blockphone.api.client.PhoneUi;
import dev.blockphone.net.Payloads.Note;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

import java.util.List;
import java.util.Locale;

/**
 * Sperrbildschirm mit Uhr und Mitteilungen und der Rand jeder Seite (Statuszeile, Insel,
 * Strich unten). Wird fuer das Handy im Menue und fuer das 3D-Handy in der Hand benutzt, damit
 * beide immer gleich aussehen. Einheit = Handy-Pixel.
 */
final class LockScreen {
    private LockScreen() {}

    private static final int WHITE = 0xFFFFFFFF;
    private static final int TOP = 0xFF3A6EA5;
    private static final int BOTTOM = 0xFF9B5DE5;
    private static final int GREY = 0xFF6E6E73;

    private static final int CLOCK_Y = 26, CLOCK_SCALE = 4, DATE_Y = 64;
    private static final int CARDS_Y = 88, CARD_H = 44, CARD_STEP = 48, CARD_INSET = 6;

    static void draw(GuiGraphics g, List<Note> notes, int x0, int y0, int x1, int y1, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        int cx = (x0 + x1) / 2;
        g.fillGradient(x0, y0, x1, y1, TOP, BOTTOM);

        String time = GameClock.hhmm();
        g.pose().pushPose();
//? if >=26.4 {
/*        g.pose().translate(cx, y0 + CLOCK_Y);
*///?} else {
        g.pose().translate(cx, y0 + CLOCK_Y, 0);
//?}
//? if >=26.4 {
/*        g.pose().scale(CLOCK_SCALE, CLOCK_SCALE);
*///?} else {
        g.pose().scale(CLOCK_SCALE, CLOCK_SCALE, 1f);
//?}
//? if >=26.4 {
/*        g.pose().translate(-font.width(time) / 2f, 0);
*///?} else {
        g.pose().translate(-font.width(time) / 2f, 0, 0);
//?}
        g.drawString(font, time, 0, 0, WHITE, false);
        g.pose().popPose();
        centered(g, font, GameClock.dayLabel(GameClock.now()), cx, y0 + DATE_Y, 0xE6FFFFFF);

        if (notes.isEmpty()) {
            centered(g, font, I18n.get("phone.blockphone.no_notifications"), cx, y0 + CARDS_Y + 18, 0xCCFFFFFF);
        }
        int hover = cardAt(notes.size(), x0, y0, x1, mouseX, mouseY);
        for (int i = 0; i < notes.size(); i++) {
            card(g, font, notes.get(i), x0 + CARD_INSET, y0 + CARDS_Y + i * CARD_STEP, x1 - CARD_INSET, i == hover);
        }
    }

    /** Welche Mitteilung liegt unter der Maus? -1 = keine. */
    static int cardAt(int count, int x0, int y0, int x1, double mouseX, double mouseY) {
        if (mouseX < x0 + CARD_INSET || mouseX >= x1 - CARD_INSET) return -1;
        for (int i = 0; i < count; i++) {
            int y = y0 + CARDS_Y + i * CARD_STEP;
            if (mouseY >= y && mouseY < y + CARD_H) return i;
        }
        return -1;
    }

    private static void card(GuiGraphics g, Font font, Note n, int x0, int y, int x1, boolean hover) {
        boolean call = n.type() == Note.CALL;
        boolean fromApp = n.type() == Note.APP;
        PhoneUi.roundedRect(g, x0, y, x1, y + CARD_H, 7, hover ? 0xF5FFFFFF : 0xE6F2F2F7);
        int color = fromApp ? (n.color() | 0xFF000000) : call ? 0xFF34C759 : 0xFF0A84FF;
        PhoneUi.roundedRect(g, x0 + 5, y + 4, x0 + 15, y + 14, PhoneUi.innerRadius(7, 4), color);
        g.fill(x0 + 8, y + 7, x0 + 12, y + 11, WHITE);

        String time = n.time();
        int timeX = x1 - 5 - font.width(time);
        g.drawString(font, time, timeX, y + 5, GREY, false);
        String app = fromApp ? n.app().toUpperCase(locale())
                : I18n.get(call ? "phone.blockphone.app_facetime" : "phone.blockphone.app_messages");
        g.drawString(font, PhoneUi.fit(app, timeX - 3 - (x0 + 19)), x0 + 19, y + 5, GREY, false);

        int textW = x1 - x0 - 10;
        String title = fromApp && n.title().isEmpty() ? I18n.get("phone.blockphone.new_notification") : n.title();
        g.drawString(font, PhoneUi.fit(title, textW), x0 + 5, y + 18, 0xFF000000, false);
        String body = call && n.text().isEmpty() ? I18n.get("phone.blockphone.missed_call") : n.text();
        g.drawString(font, PhoneUi.fit(body, textW), x0 + 5, y + 30, 0xFF3A3A3C, false);
    }

    /** Rand ueber jeder Seite: Uhr, Akku, Insel, Strich. own = eigenes Handy (Mond bei "Nicht stoeren"). */
    static void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int color, boolean own) {
        g.drawString(Minecraft.getInstance().font, GameClock.hhmm(), x0 + 8, y0 + 4, color, false);
        int bx = x1 - 20;
        g.fill(bx, y0 + 5, bx + 12, y0 + 11, color);
        g.fill(bx + 12, y0 + 7, bx + 13, y0 + 9, color);
        if (own) PrivacyClient.drawStatusIcons(g, bx - 11, y0 + 4, color);

        int cx = (x0 + x1) / 2;
        PhoneUi.roundedRect(g, cx - 18, y0 + 3, cx + 18, y0 + 11, 3, 0xFF000000);
        g.fill(cx - 22, y1 - 6, cx + 22, y1 - 4, color);
    }

    private static void centered(GuiGraphics g, Font font, String text, int cx, int y, int color) {
        g.drawString(font, text, cx - font.width(text) / 2, y, color, false);
    }

    private static Locale locale() {
        String lang = Minecraft.getInstance().options.languageCode;
        return lang != null && lang.startsWith("de") ? Locale.GERMAN : Locale.ENGLISH;
    }
}
