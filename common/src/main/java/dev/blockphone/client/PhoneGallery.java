package dev.blockphone.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import java.util.UUID;
import java.util.List;

import static dev.blockphone.client.PhoneScreen.*;

/** Galerie, Vollbild und Versand aus der Galerie oder dem Chat. */
final class PhoneGallery {
    private final PhoneScreen screen;

    PhoneGallery(PhoneScreen screen) {
        this.screen = screen;
    }

    private Page photoReturn = Page.GALLERY;
    private java.io.File photo;
    private int galleryScroll;
    private UUID pickFor;
    private String pickForName = "";

    void showGallery() {
        galleryScroll = 0;
        screen.go(Page.GALLERY);
        pickFor = null;
    }

    /** "+" im Chat: Galerie zum Aussuchen oeffnen, das gewaehlte Foto geht direkt in diesen Chat. */
    void pickPhotoFor(UUID id, String name) {
        galleryScroll = 0;
        screen.go(Page.GALLERY);
        pickFor = id;
        pickForName = name;
    }

    /** Foto aus der Galerie in den Chat schicken (nach "+"). Auch fuer das Testfenster. */
    void sendPickedPhoto(java.io.File f) {
        UUID to = pickFor;
        String name = pickForName;
        if (to == null) return;
        Messages.sendPhoto(to, name, f);
        screen.openChat(to, name);
    }

    void cancelPick() { pickFor = null; }

    void openPhoto(java.io.File file, Page from) {
        photo = file;
        photoReturn = from;
        screen.go(Page.PHOTO);
    }

    void release() {
        photo = null;
        Photos.releaseFull();
    }

    void scroll(double scrollY) {
        galleryScroll = Math.max(0, galleryScroll - (int) (scrollY * 20));
    }

    private static final int GAP = 2, COLS = 3;

    private int cellW() { return (screen.sx1() - screen.sx0() - GAP * (COLS + 1)) / COLS; }
    private int cellH() { return cellW() * 16 / 9; }
    private int gridTop() { return screen.listY() - 4; }

    void renderGallery(GuiGraphics g, int mouseX, int mouseY) {
        var font = screen.fontForPage();
        if (pickFor != null) {
            g.drawString(font, Component.translatable("screen.blockphone.cancel"), screen.sx0() + 6, screen.sy0() + 18, 0xFF007AFF, false);
            g.drawString(font, Component.translatable("chat.blockphone.pick_photo"), screen.sx0() + 6, screen.sy0() + 32, COLOR_TEXT_DARK, false);
        } else {
            g.drawString(font, Component.translatable("screen.blockphone.back"), screen.sx0() + 6, screen.sy0() + 18, 0xFF007AFF, false);
            String folder = I18n.get("screen.blockphone.open_folder");
            g.drawString(font, folder, screen.sx1() - 6 - font.width(folder), screen.sy0() + 18, 0xFF007AFF, false);
            g.drawString(font, Component.translatable("screen.blockphone.photos"), screen.sx0() + 6, screen.sy0() + 32, COLOR_TEXT_DARK, false);
        }
        List<java.io.File> files = Photos.list();
        if (files.isEmpty()) {
            List<FormattedCharSequence> lines = font.split(Component.translatable("screen.blockphone.no_photos"), screen.sx1() - screen.sx0() - 12);
            int y = screen.listY() + 10;
            for (FormattedCharSequence l : lines) {
                g.drawString(font, l, screen.sx0() + 6, y, COLOR_TEXT_GREY, false);
                y += 10;
            }
            return;
        }
        int cw = cellW(), ch = cellH();
        int rows = (files.size() + COLS - 1) / COLS;
        int maxScroll = Math.max(0, rows * (ch + GAP) + GAP - (screen.sy1() - gridTop() - 8));
        galleryScroll = Math.min(galleryScroll, maxScroll);
        screen.scissor(g, screen.sx0(), gridTop(), screen.sx1(), screen.sy1() - 8);
        for (int i = 0; i < files.size(); i++) {
            int x = screen.sx0() + GAP + (i % COLS) * (cw + GAP);
            int y = gridTop() + GAP + (i / COLS) * (ch + GAP) - galleryScroll;
            if (y + ch < gridTop() || y > screen.sy1()) continue;
            Photos.Image t = Photos.thumb(files.get(i));
            if (t == null) {
                g.fill(x, y, x + cw, y + ch, 0xFFE5E5EA);
            } else {
                blitFit(g, t, x, y, cw, ch, true);
            }
            if (inside(mouseX, mouseY, x, y, cw, ch)) g.fill(x, y, x + cw, y + ch, 0x30FFFFFF);
        }
        g.disableScissor();
        String count = I18n.get("screen.blockphone.photo_count", files.size());
        g.drawString(font, count, screen.sx1() - 6 - font.width(count), screen.sy0() + 32, COLOR_TEXT_GREY, false);
    }

    private java.io.File galleryHit(double mouseX, double mouseY) {
        if (mouseY < gridTop() || mouseY > screen.sy1() - 8) return null;
        List<java.io.File> files = Photos.list();
        int cw = cellW(), ch = cellH();
        for (int i = 0; i < files.size(); i++) {
            int x = screen.sx0() + GAP + (i % COLS) * (cw + GAP);
            int y = gridTop() + GAP + (i / COLS) * (ch + GAP) - galleryScroll;
            if (inside(mouseX, mouseY, x, y, cw, ch)) return files.get(i);
        }
        return null;
    }

    void renderPhoto(GuiGraphics g, int mouseX, int mouseY) {
        var font = screen.fontForPage();
        if (photo == null || !photo.exists()) { closePhoto(); return; }
        int top = screen.sy0() + 30, bottom = screen.sy1() - 26;
        Photos.Image img = Photos.full(photo);
        if (img == null) img = Photos.thumb(photo);
        if (img != null) blitFit(g, img, screen.sx0(), top, screen.sx1() - screen.sx0(), bottom - top, false);
        g.drawString(font, "< " + I18n.get("screen.blockphone.photos"), screen.sx0() + 4, screen.sy0() + 18, 0xFF0A84FF, false);
        Long shot = Photos.gameTime(photo);
        String date = shot == null ? "" : dev.blockphone.api.client.GameClock.dayAndTime(shot);
        g.drawString(font, date, screen.sx1() - 6 - font.width(date), screen.sy0() + 18, COLOR_WHITE, false);
        boolean hoverDel = inside(mouseX, mouseY, screen.sx0() + 4, screen.sy1() - 22, 50, 14);
        g.drawString(font, I18n.get("screen.blockphone.delete"), screen.sx0() + 6, screen.sy1() - 19, hoverDel ? 0xFFFF6961 : COLOR_RED, false);
        String send = I18n.get("screen.blockphone.send");
        boolean hoverSend = inside(mouseX, mouseY, screen.sx1() - 10 - font.width(send), screen.sy1() - 22, font.width(send) + 8, 14);
        g.drawString(font, send, screen.sx1() - 6 - font.width(send), screen.sy1() - 19, hoverSend ? 0xFF64B5FF : 0xFF0A84FF, false);
    }

    /** Empfaenger fuer ein Foto waehlen. */
    void renderPick(GuiGraphics g, int mouseX, int mouseY) {
        var font = screen.fontForPage();
        g.drawString(font, Component.translatable("screen.blockphone.cancel"), screen.sx0() + 6, screen.sy0() + 18, 0xFF007AFF, false);
        g.drawString(font, Component.translatable("screen.blockphone.send_to"), screen.sx0() + 6, screen.sy0() + 32, COLOR_TEXT_DARK, false);
        List<PhoneContacts.Row> rows = PhoneContacts.messageRows();
        int y = screen.listY();
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("screen.blockphone.nobody_online"), screen.sx0() + 6, y, COLOR_TEXT_GREY, false);
            return;
        }
        int w = screen.sx1() - screen.sx0();
        for (PhoneContacts.Row r : rows) {
            if (y > screen.sy1() - 30) break;
            boolean hover = inside(mouseX, mouseY, screen.sx0(), y - 2, w, ROW_H);
            g.fill(screen.sx0(), y - 2, screen.sx1(), y + 16, hover ? 0xFFE5E5EA : COLOR_WHITE);
            PlayerFaceRenderer.draw(g, PlayerHeads.skin(r.id()), screen.sx0() + 4, y, 12);
            g.drawString(font, font.plainSubstrByWidth(r.name(), w - 30), screen.sx0() + 20, y + 2, COLOR_TEXT_DARK, false);
            g.fill(screen.sx0() + 20, y + 15, screen.sx1(), y + 16, 0xFFD1D1D6);
            y += ROW_H;
        }
    }

    private void closePhoto() {
        release();
        screen.go(photoReturn);
    }

    boolean clickGallery(double mouseX, double mouseY) {
        var font = screen.fontForPage();
        if (pickFor != null) {
            if (inside(mouseX, mouseY, screen.sx0(), screen.sy0() + 14, 60, 14)) { screen.openChat(pickFor, pickForName); return true; }
            java.io.File hit = galleryHit(mouseX, mouseY);
            if (hit != null) sendPickedPhoto(hit);
            return true;
        }
        if (inside(mouseX, mouseY, screen.sx0(), screen.sy0() + 14, 60, 14)) { screen.go(Page.HOME); return true; }
        String folder = I18n.get("screen.blockphone.open_folder");
        if (inside(mouseX, mouseY, screen.sx1() - 8 - font.width(folder), screen.sy0() + 14, font.width(folder) + 8, 14)) {
            Photos.dir().mkdirs();
//? if >=26.4 {
/*            com.mojang.blaze3d.Blaze3D.openPath(Photos.dir().toPath());
*///?} else {
            net.minecraft.Util.getPlatform().openFile(Photos.dir());
//?}
            return true;
        }
        java.io.File hit = galleryHit(mouseX, mouseY);
        if (hit != null) { openPhoto(hit, Page.GALLERY); return true; }
        return false;
    }

    boolean clickPhoto(double mouseX, double mouseY) {
        var font = screen.fontForPage();
        if (inside(mouseX, mouseY, screen.sx0(), screen.sy0() + 14, 60, 14)) { closePhoto(); return true; }
        if (photo != null && inside(mouseX, mouseY, screen.sx0() + 4, screen.sy1() - 22, 50, 14)) {
            Photos.delete(photo);
            closePhoto();
            return true;
        }
        String send = I18n.get("screen.blockphone.send");
        if (photo != null && inside(mouseX, mouseY, screen.sx1() - 10 - font.width(send), screen.sy1() - 22, font.width(send) + 8, 14)) {
            screen.go(Page.PICK);
            return true;
        }
        return false;
    }

    boolean clickPick(double mouseX, double mouseY) {
        if (inside(mouseX, mouseY, screen.sx0(), screen.sy0() + 14, 60, 14)) { screen.go(Page.PHOTO); return true; }
        int y = screen.listY();
        for (PhoneContacts.Row r : PhoneContacts.messageRows()) {
            if (y > screen.sy1() - 30) break;
            if (inside(mouseX, mouseY, screen.sx0(), y - 2, screen.sx1() - screen.sx0(), ROW_H)) {
                java.io.File f = photo;
                release();
                if (Messages.sendPhoto(r.id(), r.name(), f)) screen.openChat(r.id(), r.name());
                else screen.go(Page.GALLERY);
                return true;
            }
            y += ROW_H;
        }
        return false;
    }
}
