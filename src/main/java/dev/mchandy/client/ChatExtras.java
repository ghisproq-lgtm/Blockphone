package dev.mchandy.client;

import dev.mchandy.api.client.PhoneUi;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.UUID;

/**
 * Zusaetze im Chat der Nachrichten-App: "i"-Knopf oben rechts mit einem kleinen Menue zum
 * Blockieren/Freigeben, Hinweis "Blockiert" und der "+"-Knopf neben dem Textfeld (Foto schicken).
 * Gezeichnet und angeklickt wird ueber PhoneScreen, die Logik steckt hier.
 */
final class ChatExtras {
    private boolean menuOpen;

    boolean isMenuOpen() {
        return menuOpen;
    }

    void closeMenu() {
        menuOpen = false;
    }

    // ------------------------------------------------------------ Kopfzeile

    /** "i"-Knopf (Info) oben rechts im Chat. */
    static void drawInfoButton(GuiGraphics g, int cx, int cy, boolean hover) {
        PhoneUi.circle(g, cx, cy, 5, hover ? 0xFF64B5FF : PhoneUi.BLUE);
        g.fill(cx - 1, cy - 3, cx + 1, cy - 1, PhoneUi.WHITE);
        g.fill(cx - 1, cy, cx + 1, cy + 4, PhoneUi.WHITE);
    }

    static boolean infoHit(double mx, double my, int cx, int cy) {
        return PhoneUi.inCircle(mx, my, cx, cy, 7);
    }

    /** Graue Zeile unter der Kopfzeile, wenn man den Spieler blockiert hat. */
    static void drawBlockedBand(GuiGraphics g, Font font, UUID who, int x0, int y, int x1) {
        if (!PrivacyClient.isBlocked(who)) return;
        g.fill(x0, y, x1, y + 11, 0xF0F2F2F7);
        String s = PhoneUi.fit(I18n.get("chat.mchandy.blocked_band"), x1 - x0 - 6);
        g.drawString(font, s, (x0 + x1 - font.width(s)) / 2, y + 2, PhoneUi.TEXT_GREY, false);
    }

    // ------------------------------------------------------------ "+"-Knopf

    static void drawPlusButton(GuiGraphics g, int cx, int cy, boolean hover) {
        PhoneUi.circle(g, cx, cy, 7, hover ? 0xFFC7C7CC : 0xFFE5E5EA);
        g.fill(cx - 4, cy - 1, cx + 4, cy + 1, 0xFF3C3C43);
        g.fill(cx - 1, cy - 4, cx + 1, cy + 4, 0xFF3C3C43);
    }

    static boolean plusHit(double mx, double my, int cx, int cy) {
        return PhoneUi.inCircle(mx, my, cx, cy, 8);
    }

    // ------------------------------------------------------------ Menue (Blockieren / Freigeben)

    private int cardTop(int y1) {
        return y1 - 84;
    }

    void openMenu() {
        menuOpen = true;
    }

    /** Menue unten im Bildschirm ueber dem Chat (x0..x1 Breite, y1 = Unterkante). */
    void renderMenu(GuiGraphics g, Font font, UUID who, String name, int x0, int y0, int x1, int y1, int mouseX, int mouseY) {
        if (!menuOpen) return;
        g.fill(x0, y0, x1, y1, 0x80000000);
        int cx0 = x0 + 6, cx1 = x1 - 6, top = cardTop(y1);
        PhoneUi.roundedRect(g, cx0, top, cx1, top + 52, 6, 0xFFF9F9F9);
        String title = PhoneUi.fit(name, cx1 - cx0 - 8);
        g.drawString(font, title, (cx0 + cx1 - font.width(title)) / 2, top + 4, PhoneUi.TEXT, false);
        boolean blocked = PrivacyClient.isBlocked(who);
        List<FormattedCharSequence> lines = font.split(Component.translatable(
                blocked ? "chat.mchandy.unblock_hint" : "chat.mchandy.block_hint"), cx1 - cx0 - 10);
        int ty = top + 14;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawString(font, lines.get(i), (cx0 + cx1 - font.width(lines.get(i))) / 2, ty, PhoneUi.TEXT_GREY, false);
            ty += 9;
        }
        g.fill(cx0, top + 35, cx1, top + 36, PhoneUi.SEPARATOR);
        String action = I18n.get(blocked ? "chat.mchandy.unblock" : "chat.mchandy.block");
        boolean hoverAction = PhoneUi.inside(mouseX, mouseY, cx0, top + 36, cx1 - cx0, 16);
        g.drawString(font, action, (cx0 + cx1 - font.width(action)) / 2, top + 40,
                blocked ? (hoverAction ? 0xFF64B5FF : PhoneUi.BLUE) : (hoverAction ? 0xFFFF6961 : PhoneUi.RED), false);

        int cTop = top + 56;
        boolean hoverCancel = PhoneUi.inside(mouseX, mouseY, cx0, cTop, cx1 - cx0, 20);
        PhoneUi.roundedRect(g, cx0, cTop, cx1, cTop + 20, 6, hoverCancel ? PhoneUi.HOVER : PhoneUi.WHITE);
        String cancel = I18n.get("screen.mchandy.cancel");
        g.drawString(font, cancel, (cx0 + cx1 - font.width(cancel)) / 2, cTop + 6, PhoneUi.BLUE, false);
    }

    /** Klick, solange das Menue offen ist (nimmt jeden Klick). */
    boolean clickMenu(UUID who, String name, double mouseX, double mouseY, int x0, int x1, int y1) {
        if (!menuOpen) return false;
        int cx0 = x0 + 6, cx1 = x1 - 6, top = cardTop(y1);
        if (PhoneUi.inside(mouseX, mouseY, cx0, top + 36, cx1 - cx0, 16)) {
            PrivacyClient.setBlocked(who, name, !PrivacyClient.isBlocked(who));
            menuOpen = false;
        } else if (!PhoneUi.inside(mouseX, mouseY, cx0, top, cx1 - cx0, 52)) {
            menuOpen = false; // daneben oder "Abbrechen"
        }
        return true;
    }
}
