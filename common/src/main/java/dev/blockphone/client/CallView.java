package dev.blockphone.client;

import dev.blockphone.api.client.PhoneUi;
import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Die grosse Anrufansicht auf dem Handy-Bildschirm (auch fuer Gruppenanrufe):
 * Kamerabilder, Name und Dauer, unten eine Leiste mit Knoepfen
 * (Mikrofon, Kamera, Kamera wechseln, Weitwinkel, Person hinzufuegen, Auflegen).
 */
final class CallView {

    private static final int WHITE = 0xFFFFFFFF;
    private static final int RED = 0xFFFF3B30;
    private static final int GREEN = 0xFF34C759;
    private static final int GREY_TEXT = 0xFFD1D1D6;
    private static final int BTN_R = 9;
    private static final int ROW_H = 20;

    private enum Btn { MIC, CAMERA, FLIP, WIDE, ADD, SPEAKER, HANG_UP, DECLINE, ACCEPT }

    private int x0, y0, x1, y1;
    private boolean sheet;
    private int sheetScroll;
    private Btn hovered;

    /** Liste "Person hinzufuegen" schliessen (Esc). true, wenn sie offen war. */
    boolean closeSheet() {
        boolean was = sheet;
        sheet = false;
        return was;
    }

    private int cx() { return (x0 + x1) / 2; }
    private int panelTop() { return y1 - 46; }
    private int buttonY() { return y1 - 30; }

    // ------------------------------------------------------------ Zeichnen

    void render(GuiGraphics g, int sx0, int sy0, int sx1, int sy1, int mouseX, int mouseY) {
        x0 = sx0; y0 = sy0; x1 = sx1; y1 = sy1;
        CallState s = ClientCall.state();
        if (s != CallState.ACTIVE) sheet = false;
        hovered = null;
        PhoneView v = PhoneView.forSelf();
        g.fillGradient(x0, y0, x1, y1, 0xFF3A3A3C, 0xFF0B0B0C);
        if (v == null) return;

        switch (s) {
            case RINGING_IN -> renderIncoming(g, v, mouseX, mouseY);
            case RINGING_OUT -> renderOutgoing(g, v, mouseX, mouseY);
            case ACTIVE -> {
                if (v.group()) renderGroup(g, v);
                else renderSingle(g, v);
                renderNotice(g);
                renderControls(g, mouseX, mouseY, true);
                if (sheet) renderSheet(g, mouseX, mouseY);
            }
            default -> renderFinal(g, v);
        }
        if (hovered != null && !sheet) {
            g.renderTooltip(font(), Component.literal(tooltip(hovered)), mouseX, mouseY);
        }
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    private void renderIncoming(GuiGraphics g, PhoneView v, int mouseX, int mouseY) {
        Tex self = PhoneItemRenderer.selfVideo(v);
        if (self != null) blit(g, self, x0, y0, x1 - x0, y1 - y0, 0, 0, 1, 1);
        g.fill(x0, y0, x1, y1, 0xB0000000);
        Font font = font();

        // Gesicht(er) der Einladenden
        int cy = y0 + 58;
        List<PhoneView.Peer> shown = v.peers().stream().filter(p -> !p.ringing()).limit(3).toList();
        if (shown.isEmpty()) shown = v.peers().stream().limit(1).toList();
        int size = shown.size() == 1 ? 40 : 28;
        int step = size - 8;
        int total = size + step * (shown.size() - 1);
        int fx = cx() - total / 2;
        for (int i = shown.size() - 1; i >= 0; i--) {
            int x = fx + i * step;
            g.fill(x - 1, cy - size / 2 - 1, x + size + 1, cy + size / 2 + 1, WHITE);
            face(g, shown.get(i).id(), shown.get(i).name(), x, cy - size / 2, size);
        }

        int ty = cy + size / 2 + 10;
        drawCentered(g, PhoneUi.fit(v.title(), x1 - x0 - 12), ty, WHITE);
        String kind = v.group() ? I18n.get("phone.blockphone.group_facetime", v.peers().size() + 1)
                : I18n.get("phone.blockphone.facetime_video");
        drawCentered(g, PhoneUi.fit(kind, x1 - x0 - 12), ty + 12, 0xFFAEAEB2);
        if ((System.currentTimeMillis() / 600) % 2 == 0) {
            drawCentered(g, I18n.get("phone.blockphone.incoming"), ty + 24, 0xFFAEAEB2);
        }

        int by = y1 - 44;
        bigButton(g, Btn.DECLINE, cx() - 32, by, RED, I18n.get("phone.blockphone.decline"), mouseX, mouseY);
        bigButton(g, Btn.ACCEPT, cx() + 32, by, GREEN, I18n.get("phone.blockphone.accept"), mouseX, mouseY);
        String keys = "[" + BlockphoneClient.ACCEPT.getTranslatedKeyMessage().getString() + "] "
                + I18n.get("phone.blockphone.accept") + "   [" + BlockphoneClient.DECLINE.getTranslatedKeyMessage().getString()
                + "] " + I18n.get("phone.blockphone.decline");
        g.pose().pushPose();
//? if >=26.4 {
/*        g.pose().translate(cx(), y1 - 16);
*///?} else {
        g.pose().translate(cx(), y1 - 16, 0);
//?}
        float sc = PhoneHd.snapScale(0.6f); // scharf: Schrift-Pixel ganze Bildpunkte
        g.pose().scale(sc, sc, 1f);
        g.drawCenteredString(font, keys, 0, 0, 0xFF8E8E93);
        g.pose().popPose();
    }

    private void renderOutgoing(GuiGraphics g, PhoneView v, int mouseX, int mouseY) {
        Tex self = ClientCall.isCameraOff() ? null : PhoneItemRenderer.selfVideo(v);
        if (self != null) blit(g, self, x0, y0, x1 - x0, y1 - y0, 0, 0, 1, 1);
        else cameraOffTile(g, v.holder(), v.holderName(), x0, y0, x1, y1, false);
        g.fillGradient(x0, y0, x1, y0 + 60, 0xD0000000, 0x00000000);
        drawCentered(g, PhoneUi.fit(v.title(), x1 - x0 - 12), y0 + 18, WHITE);
        String dots = ".".repeat((int) (System.currentTimeMillis() / 400 % 4));
        drawCentered(g, I18n.get("phone.blockphone.calling") + dots, y0 + 30, GREY_TEXT);
        renderNotice(g);
        renderControls(g, mouseX, mouseY, false);
    }

    /** Gespraech zu zweit: Bild des anderen gross, eigenes klein oben rechts. */
    private void renderSingle(GuiGraphics g, PhoneView v) {
        PhoneView.Peer p = v.main();
        if (p == null) return;
        int w = x1 - x0, h = y1 - y0;
        Tex video = p.cameraOff() ? null : PhoneItemRenderer.peerVideo(p);
        if (video != null) blit(g, video, x0, y0, w, h, 0, 0, 1, 1);
        else cameraOffTile(g, p.id(), p.name(), x0, y0, x1, y1, false);
        if (!p.cameraOff() && VideoCache.get(p.id()) == null) {
            g.fill(x0, y0 + h / 2 - 9, x1, y0 + h / 2 + 9, 0x90000000);
            drawCentered(g, I18n.get("phone.blockphone.connecting"), y0 + h / 2 - 4, WHITE);
        }
        g.fillGradient(x0, y0, x1, y0 + 56, 0xC0000000, 0x00000000);
        Font font = font();
        g.drawString(font, PhoneUi.fit(p.name(), w - 56), x0 + 8, y0 + 16, WHITE, false);
        String sub = v.timer();
        if (p.muted()) sub += "  " + I18n.get("phone.blockphone.muted");
        g.drawString(font, sub, x0 + 8, y0 + 27, GREY_TEXT, false);
        if (VideoCache.isBackCamera(p.id())) {
            g.drawString(font, I18n.get("phone.blockphone.back_camera"), x0 + 8, y0 + 38, 0xFFFFD60A, false);
        }

        // eigenes Bild
        int pw = 36, ph = 64, px = x1 - pw - 6, py = y0 + 16;
        selfTile(g, v, px, py, px + pw, py + ph, true);
    }

    /** Gruppenanruf: Kacheln fuer alle, das eigene Bild zuletzt. */
    private void renderGroup(GuiGraphics g, PhoneView v) {
        Font font = font();
        String head = PhoneUi.fit(v.title(), x1 - x0 - 44);
        g.drawString(font, head, x0 + 6, y0 + 14, WHITE, false);
        String t = v.timer();
        g.drawString(font, t, x1 - 6 - font.width(t), y0 + 14, GREY_TEXT, false);

        int top = y0 + 25, bottom = panelTop() - 3, gap = 2;
        int n = v.peers().size() + 1;
        int rows = (n + 1) / 2;
        int th = (bottom - top - gap * (rows - 1)) / rows;
        int i = 0;
        for (int r = 0; r < rows; r++) {
            boolean full = n % 2 == 1 && r == 0;
            int cols = full ? 1 : 2;
            int tw = full ? (x1 - x0 - 4) : (x1 - x0 - 4 - gap) / 2;
            for (int c = 0; c < cols && i < n; c++, i++) {
                int tx = x0 + 2 + c * (tw + gap), ty = top + r * (th + gap);
                if (i < v.peers().size()) peerTile(g, v.peers().get(i), tx, ty, tx + tw, ty + th);
                else selfTile(g, v, tx, ty, tx + tw, ty + th, false);
            }
        }
    }

    private void peerTile(GuiGraphics g, PhoneView.Peer p, int tx0, int ty0, int tx1, int ty1) {
        g.fill(tx0, ty0, tx1, ty1, 0xFF2C2C2E);
        if (p.ringing()) {
            cameraOffTile(g, p.id(), p.name(), tx0, ty0, tx1, ty1, true);
            if ((System.currentTimeMillis() / 600) % 2 == 0) {
                small(g, I18n.get("phone.blockphone.ringing"), (tx0 + tx1) / 2, ty1 - 18, GREY_TEXT, true);
            }
        } else {
            Tex video = p.cameraOff() ? null : PhoneItemRenderer.peerVideo(p);
            if (video != null) tile(g, video, tx0, ty0, tx1, ty1);
            else cameraOffTile(g, p.id(), p.name(), tx0, ty0, tx1, ty1, true);
        }
        nameBar(g, p.name(), p.muted(), tx0, ty0, tx1, ty1);
    }

    private void selfTile(GuiGraphics g, PhoneView v, int tx0, int ty0, int tx1, int ty1, boolean border) {
        if (border) g.fill(tx0 - 1, ty0 - 1, tx1 + 1, ty1 + 1, WHITE);
        Tex self = ClientCall.isCameraOff() ? null : PhoneItemRenderer.selfVideo(v);
        if (self != null) tile(g, self, tx0, ty0, tx1, ty1);
        else cameraOffTile(g, v.holder(), v.holderName(), tx0, ty0, tx1, ty1, true);
        if (!border) nameBar(g, I18n.get("phone.blockphone.you"), ClientCall.isMuted(), tx0, ty0, tx1, ty1);
        else if (ClientCall.isMuted()) mutedBadge(g, tx1 - 6, ty0 + 6);
        if (SelfieCamera.isWide()) small(g, ".5x", tx0 + 3, ty0 + 3, 0xFFFFD60A, false);
    }

    private void nameBar(GuiGraphics g, String name, boolean muted, int tx0, int ty0, int tx1, int ty1) {
        g.fill(tx0, ty1 - 9, tx1, ty1, 0x90000000);
        small(g, PhoneUi.fit(name, (int) ((tx1 - tx0 - 14) / 0.7f)), tx0 + 3, ty1 - 7, WHITE, false);
        if (muted) mutedBadge(g, tx1 - 6, ty1 - 5);
    }

    private static void mutedBadge(GuiGraphics g, int cx, int cy) {
        PhoneUi.circle(g, cx, cy, 4, RED);
        micIcon(g, cx, cy, WHITE, true, 0.8f);
    }

    /** Dunkle Flaeche mit dem Gesicht des Spielers (Kamera aus oder noch kein Bild). */
    private static void cameraOffTile(GuiGraphics g, UUID id, String name, int tx0, int ty0, int tx1, int ty1, boolean fill) {
        if (fill) g.fill(tx0, ty0, tx1, ty1, 0xFF2C2C2E);
        else g.fillGradient(tx0, ty0, tx1, ty1, 0xFF3A3A3C, 0xFF1C1C1E);
        int size = Math.max(12, Math.min(40, Math.min(tx1 - tx0, ty1 - ty0) / 3));
        face(g, id, name, (tx0 + tx1) / 2 - size / 2, (ty0 + ty1) / 2 - size / 2 - 4, size);
    }

    /** Spielergesicht aus dem Skin, sonst ein Kreis mit dem Anfangsbuchstaben. */
    private static void face(GuiGraphics g, UUID id, String name, int x, int y, int size) {
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null || id == null ? null : mc.getConnection().getPlayerInfo(id);
        if (info != null) {
            PlayerFaceRenderer.draw(g, info.getSkin(), x, y, size);
            return;
        }
        PhoneUi.circle(g, x + size / 2, y + size / 2, size / 2, 0xFF8E8E93);
        String initial = name == null || name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        g.drawCenteredString(mc.font, initial, x + size / 2, y + size / 2 - 4, WHITE);
    }

    private void renderNotice(GuiGraphics g) {
        String notice = ClientCall.notice();
        if (notice == null) return;
        Font font = font();
        String text = PhoneUi.fit(notice, x1 - x0 - 16);
        int w = font.width(text) + 10;
        int ny = panelTop() - 16;
        PhoneUi.roundedRect(g, cx() - w / 2, ny, cx() + w / 2, ny + 12, 5, 0xD0000000);
        g.drawCenteredString(font, text, cx(), ny + 2, WHITE);
    }

    private void renderFinal(GuiGraphics g, PhoneView v) {
        PhoneView.Peer p = v.main();
        int size = 40, fy = y0 + 50;
        face(g, p != null ? p.id() : null, v.title(), cx() - size / 2, fy, size);
        drawCentered(g, PhoneUi.fit(v.title(), x1 - x0 - 12), fy + size + 10, WHITE);
        String key = switch (v.state()) {
            case BUSY -> "phone.blockphone.state_busy";
            case DECLINED -> "phone.blockphone.state_declined";
            case MISSED -> "phone.blockphone.state_missed";
            case UNAVAILABLE -> "phone.blockphone.state_unavailable";
            default -> "phone.blockphone.state_ended";
        };
        drawCentered(g, I18n.get(key), fy + size + 22, 0xFFFF6961);
    }

    // ------------------------------------------------------------ Knoepfe

    private void renderControls(GuiGraphics g, int mouseX, int mouseY, boolean active) {
        PhoneUi.roundedRect(g, x0 + 5, panelTop(), x1 - 5, y1 - 12, 8, 0xB01C1C1E);
        int by = buttonY();
        int step = 18;
        int bx = cx() - step * 3;
        boolean muted = ClientCall.isMuted(), camOff = ClientCall.isCameraOff();
        controlButton(g, Btn.MIC, bx, by, muted, true, mouseX, mouseY);
        micIcon(g, bx, by, muted ? 0xFF1C1C1E : WHITE, muted, 1f);
        controlButton(g, Btn.CAMERA, bx + step, by, camOff, true, mouseX, mouseY);
        cameraIcon(g, bx + step, by, camOff ? 0xFF1C1C1E : WHITE, camOff);
        controlButton(g, Btn.FLIP, bx + step * 2, by, false, !camOff, mouseX, mouseY);
        flipIcon(g, bx + step * 2, by, camOff ? 0x80FFFFFF : WHITE);
        boolean wide = SelfieCamera.isWide();
        controlButton(g, Btn.WIDE, bx + step * 3, by, wide, !camOff, mouseX, mouseY);
        String z = wide ? ".5x" : "1x";
        small(g, z, bx + step * 3, by - 2, wide ? 0xFF1C1C1E : (camOff ? 0x80FFFFFF : WHITE), true);
        boolean canAdd = active && ClientCall.canInvite();
        controlButton(g, Btn.ADD, bx + step * 4, by, sheet, canAdd, mouseX, mouseY);
        addIcon(g, bx + step * 4, by, sheet ? 0xFF1C1C1E : (canAdd ? WHITE : 0x80FFFFFF));
        int speakerX = bx + step * 5;
        boolean speaker = ClientCall.speakerEnabled();
        boolean canUseSpeaker = ClientCall.canUseSpeaker();
        controlButton(g, Btn.SPEAKER, speakerX, by, speaker, canUseSpeaker, mouseX, mouseY);
        speakerIcon(g, speakerX, by, speaker ? 0xFF1C1C1E : canUseSpeaker ? WHITE : 0x80FFFFFF);
        boolean hover = PhoneUi.inCircle(mouseX, mouseY, bx + step * 6, by, BTN_R);
        if (hover) hovered = Btn.HANG_UP;
        PhoneUi.circle(g, bx + step * 6, by, BTN_R + (hover ? 1 : 0), RED);
        g.fill(bx + step * 6 - 5, by - 1, bx + step * 6 + 5, by + 2, WHITE);
    }

    private void controlButton(GuiGraphics g, Btn b, int x, int y, boolean on, boolean enabled, int mouseX, int mouseY) {
        boolean hover = enabled && PhoneUi.inCircle(mouseX, mouseY, x, y, BTN_R);
        if (PhoneUi.inCircle(mouseX, mouseY, x, y, BTN_R)) hovered = b;
        int color = on ? WHITE : (hover ? 0x80FFFFFF : 0x50FFFFFF);
        PhoneUi.circle(g, x, y, BTN_R + (hover ? 1 : 0), color);
    }

    private void bigButton(GuiGraphics g, Btn b, int x, int y, int color, String label, int mouseX, int mouseY) {
        int r = 13;
        boolean hover = PhoneUi.inCircle(mouseX, mouseY, x, y, r);
        if (hover) hovered = b;
        PhoneUi.circle(g, x, y, r + (hover ? 1 : 0), color);
        if (b == Btn.ACCEPT) {
            cameraIcon(g, x, y, WHITE, false);
        } else {
            g.fill(x - 6, y - 1, x + 6, y + 2, WHITE);
        }
        g.drawCenteredString(font(), label, x, y + r + 4, WHITE);
    }

    private String tooltip(Btn b) {
        String hang = " [" + BlockphoneClient.DECLINE.getTranslatedKeyMessage().getString() + "]";
        String flip = " [" + BlockphoneClient.SWITCH_CAMERA.getTranslatedKeyMessage().getString() + "]";
        return switch (b) {
            case MIC -> I18n.get(ClientCall.isMuted() ? "call.blockphone.unmute" : "call.blockphone.mute");
            case CAMERA -> I18n.get(ClientCall.isCameraOff() ? "call.blockphone.camera_on" : "call.blockphone.camera_off");
            case FLIP -> I18n.get(SelfieCamera.isBackCamera() ? "phone.blockphone.front_camera" : "phone.blockphone.back_camera") + flip;
            case WIDE -> I18n.get(SelfieCamera.isWide() ? "call.blockphone.normal" : "call.blockphone.wide");
            case ADD -> I18n.get(ClientCall.canInvite() ? "call.blockphone.add" : "call.blockphone.add_full");
            case SPEAKER -> I18n.get(!ClientCall.canUseSpeaker() ? "call.blockphone.speaker_unavailable"
                    : ClientCall.speakerEnabled() ? "call.blockphone.speaker_off" : "call.blockphone.speaker_on");
            case HANG_UP -> I18n.get("phone.blockphone.hang_up") + hang;
            case DECLINE -> I18n.get("phone.blockphone.decline") + hang;
            case ACCEPT -> I18n.get("phone.blockphone.accept") + " [" + BlockphoneClient.ACCEPT.getTranslatedKeyMessage().getString() + "]";
        };
    }

    // ------------------------------------------------------------ kleine Bildzeichen

    private static void speakerIcon(GuiGraphics g, int x, int y, int color) {
        g.fill(x - 6, y - 2, x - 2, y + 3, color);
        g.fill(x - 3, y - 4, x, y + 5, color);
        g.fill(x + 1, y - 2, x + 2, y + 3, color);
        g.fill(x + 3, y - 4, x + 4, y + 5, color);
    }

    private static void micIcon(GuiGraphics g, int x, int y, int color, boolean slash, float s) {
        if (s < 1f) {
            g.fill(x - 1, y - 2, x + 1, y + 1, color);
            g.fill(x - 1, y + 1, x + 1, y + 2, color);
            return;
        }
        g.fill(x - 2, y - 5, x + 2, y + 2, color);
        g.fill(x - 1, y - 6, x + 1, y - 5, color);
        g.fill(x - 4, y - 1, x - 3, y + 2, color);
        g.fill(x + 3, y - 1, x + 4, y + 2, color);
        g.fill(x - 3, y + 2, x + 3, y + 3, color);
        g.fill(x, y + 3, x + 1, y + 5, color);
        g.fill(x - 2, y + 5, x + 3, y + 6, color);
        if (slash) diagonal(g, x, y, RED);
    }

    private static void cameraIcon(GuiGraphics g, int x, int y, int color, boolean slash) {
        g.fill(x - 5, y - 3, x + 2, y + 4, color);
        g.fill(x + 2, y - 1, x + 3, y + 2, color);
        g.fill(x + 3, y - 2, x + 4, y + 3, color);
        g.fill(x + 4, y - 3, x + 5, y + 4, color);
        if (slash) diagonal(g, x, y, RED);
    }

    private static void flipIcon(GuiGraphics g, int x, int y, int color) {
        // zwei Pfeile im Kreis
        g.fill(x - 4, y - 4, x + 3, y - 3, color);
        g.fill(x - 5, y - 3, x - 4, y + 1, color);
        g.fill(x + 1, y - 6, x + 2, y - 1, color);
        g.fill(x + 2, y - 5, x + 3, y - 2, color);
        g.fill(x - 3, y + 3, x + 4, y + 4, color);
        g.fill(x + 4, y - 1, x + 5, y + 3, color);
        g.fill(x - 2, y + 1, x - 1, y + 6, color);
        g.fill(x - 3, y + 2, x - 2, y + 5, color);
    }

    private static void addIcon(GuiGraphics g, int x, int y, int color) {
        // Person mit Plus
        g.fill(x - 4, y - 5, x, y - 1, color);
        g.fill(x - 6, y, x + 2, y + 5, color);
        g.fill(x + 3, y - 3, x + 4, y + 2, color);
        g.fill(x + 1, y - 1, x + 6, y, color);
    }

    private static void diagonal(GuiGraphics g, int x, int y, int color) {
        for (int i = -6; i <= 5; i++) g.fill(x + i, y + i, x + i + 2, y + i + 1, color);
    }

    // ------------------------------------------------------------ Person hinzufuegen

    private int sheetTop() { return y0 + 70; }
    private int listTop() { return sheetTop() + 22; }
    private int listBottom() { return panelTop() - 4; }

    private List<PlayerInfo> candidates() {
        Minecraft mc = Minecraft.getInstance();
        List<PlayerInfo> list = new ArrayList<>();
        if (mc.getConnection() == null || mc.player == null) return list;
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            UUID id = info.getProfile().getId();
            if (!id.equals(mc.player.getUUID()) && !ClientCall.isMember(id)) list.add(info);
        }
        list.sort(Comparator.comparing(i -> i.getProfile().getName().toLowerCase(Locale.ROOT)));
        return list;
    }

    private void renderSheet(GuiGraphics g, int mouseX, int mouseY) {
        Font font = font();
        PhoneUi.roundedRect(g, x0 + 2, sheetTop(), x1 - 2, panelTop() - 2, 8, 0xFFF2F2F7);
        g.drawString(font, I18n.get("call.blockphone.add_title"), x0 + 10, sheetTop() + 7, 0xFF000000, false);
        String done = I18n.get("call.blockphone.done");
        int dw = font.width(done);
        boolean hoverDone = PhoneUi.inside(mouseX, mouseY, x1 - 10 - dw, sheetTop() + 4, dw + 4, 14);
        g.drawString(font, done, x1 - 8 - dw, sheetTop() + 7, hoverDone ? 0xFF0060DF : 0xFF0A84FF, false);
        g.fill(x0 + 2, listTop() - 2, x1 - 2, listTop() - 1, 0xFFD1D1D6);

        List<PlayerInfo> list = candidates();
        int max = Math.max(0, list.size() * ROW_H - (listBottom() - listTop()));
        sheetScroll = Math.max(0, Math.min(sheetScroll, max));
        if (list.isEmpty()) {
            drawCentered(g, I18n.get("call.blockphone.nobody"), listTop() + 10, 0xFF8E8E93);
            return;
        }
        float sc = (float) scale.getAsDouble();
        g.enableScissor((int) Math.floor(x0 * sc), (int) Math.floor(listTop() * sc), (int) Math.ceil(x1 * sc), (int) Math.ceil(listBottom() * sc));
        int y = listTop() - sheetScroll;
        for (PlayerInfo info : list) {
            if (y + ROW_H > listTop() && y < listBottom()) {
                boolean hover = PhoneUi.inside(mouseX, mouseY, x0 + 2, y, x1 - x0 - 4, ROW_H) && mouseY >= listTop() && mouseY < listBottom();
                if (hover) g.fill(x0 + 2, y, x1 - 2, y + ROW_H, 0xFFE5E5EA);
                PlayerFaceRenderer.draw(g, info.getSkin(), x0 + 8, y + 3, 14);
                g.drawString(font, PhoneUi.fit(info.getProfile().getName(), x1 - x0 - 48), x0 + 27, y + 6, 0xFF000000, false);
                PhoneUi.circle(g, x1 - 14, y + ROW_H / 2, 6, GREEN);
                g.fill(x1 - 17, y + ROW_H / 2 - 1, x1 - 11, y + ROW_H / 2 + 1, WHITE);
                g.fill(x1 - 15, y + ROW_H / 2 - 3, x1 - 13, y + ROW_H / 2 + 3, WHITE);
            }
            y += ROW_H;
        }
        g.disableScissor();
    }

    /** Verkleinerung des Handys (die Schere kennt sie nicht). */
    java.util.function.DoubleSupplier scale = () -> 1.0;

    // ------------------------------------------------------------ Eingaben

    boolean click(double mx, double my, int button) {
        if (button != 0) return true;
        CallState s = ClientCall.state();
        if (s == CallState.RINGING_IN) {
            if (PhoneUi.inCircle(mx, my, cx() - 32, y1 - 44, 14)) { ClientCall.declineOrHangUp(); return true; }
            if (PhoneUi.inCircle(mx, my, cx() + 32, y1 - 44, 14)) { ClientCall.accept(); return true; }
            return true;
        }
        if (s != CallState.RINGING_OUT && s != CallState.ACTIVE) return true;

        if (sheet && my >= sheetTop() && my < panelTop() - 2) {
            Font font = font();
            int dw = font.width(I18n.get("call.blockphone.done"));
            if (PhoneUi.inside(mx, my, x1 - 10 - dw, sheetTop() + 4, dw + 4, 14)) { sheet = false; return true; }
            if (my >= listTop() && my < listBottom()) {
                int index = (int) ((my - listTop() + sheetScroll) / ROW_H);
                List<PlayerInfo> list = candidates();
                if (index >= 0 && index < list.size()) {
                    ClientCall.call(list.get(index).getProfile().getId());
                    sheet = false;
                }
            }
            return true;
        }

        int by = buttonY(), step = 18, bx = cx() - step * 3;
        boolean camOff = ClientCall.isCameraOff();
        if (PhoneUi.inCircle(mx, my, bx, by, BTN_R)) { ClientCall.setMuted(!ClientCall.isMuted()); return true; }
        if (PhoneUi.inCircle(mx, my, bx + step, by, BTN_R)) { ClientCall.setCameraOff(!camOff); return true; }
        if (PhoneUi.inCircle(mx, my, bx + step * 2, by, BTN_R)) { if (!camOff) SelfieCamera.toggle(); return true; }
        if (PhoneUi.inCircle(mx, my, bx + step * 3, by, BTN_R)) { if (!camOff) SelfieCamera.toggleWide(); return true; }
        if (PhoneUi.inCircle(mx, my, bx + step * 4, by, BTN_R)) {
            if (s == CallState.ACTIVE && ClientCall.canInvite()) {
                sheet = !sheet;
                sheetScroll = 0;
            }
            return true;
        }
        if (PhoneUi.inCircle(mx, my, bx + step * 5, by, BTN_R)) { ClientCall.toggleSpeaker(); return true; }
        if (PhoneUi.inCircle(mx, my, bx + step * 6, by, BTN_R + 1)) { ClientCall.declineOrHangUp(); return true; }
        if (sheet) sheet = false; // Klick daneben schliesst die Liste
        return true;
    }

    boolean scroll(double scrollY) {
        if (!sheet) return false;
        sheetScroll = Math.max(0, sheetScroll - (int) (scrollY * 12));
        return true;
    }

    /** Fuer Tests: Liste "Person hinzufuegen" oeffnen. */
    void openSheet() {
        if (ClientCall.canInvite()) sheet = true;
    }

    // ------------------------------------------------------------ Hilfen

    private void drawCentered(GuiGraphics g, String text, int y, int color) {
        g.drawCenteredString(font(), text, cx(), y, color);
    }

    private static void small(GuiGraphics g, String text, int x, int y, int color, boolean centered) {
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
//? if >=26.4 {
/*        g.pose().translate(x, y);
*///?} else {
        g.pose().translate(x, y, 0);
//?}
        float sc = PhoneHd.snapScale(0.7f); // scharf: Schrift-Pixel ganze Bildpunkte
        g.pose().scale(sc, sc, 1f);
        if (centered) g.drawString(font, text, -font.width(text) / 2, 0, color, false);
        else g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Kamerabild in eine Kachel, passend zugeschnitten (Bilder sind hochkant 1:2, Kopf im oberen Drittel). */
    private static void tile(GuiGraphics g, Tex tex, int tx0, int ty0, int tx1, int ty1) {
        float aspect = (tx1 - tx0) / (float) (ty1 - ty0);
        float u0 = 0, u1 = 1, v0 = 0, v1 = 1;
        if (aspect > 0.5f) {
            float vh = 0.5f / aspect;
            v0 = Math.max(0, Math.min(1 - vh, 0.42f - vh / 2));
            v1 = v0 + vh;
        } else {
            float uw = aspect / 0.5f;
            u0 = 0.5f - uw / 2;
            u1 = u0 + uw;
        }
        blit(g, tex, tx0, ty0, tx1 - tx0, ty1 - ty0, u0, v0, u1, v1);
    }

    /** Ausschnitt (u/v von 0 bis 1, oben links = 0,0) eines Bildes zeichnen. Render-Ziele stehen kopf. */
    static void blit(GuiGraphics g, Tex tex, int x, int y, int w, int h, float u0, float v0, float u1, float v1) {
        int scale = 10000;
        int uw = Math.round((u1 - u0) * scale), vh = Math.round((v1 - v0) * scale);
        if (tex.flipped()) dev.blockphone.client.PhoneTextures.blit(g, tex.id(), x, y, w, h, u0 * scale, (1 - v0) * scale, uw, -vh, scale, scale);
        else dev.blockphone.client.PhoneTextures.blit(g, tex.id(), x, y, w, h, u0 * scale, v0 * scale, uw, vh, scale, scale);
    }
}
