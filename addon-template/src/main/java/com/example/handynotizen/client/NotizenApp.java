package com.example.handynotizen.client;

import com.example.handynotizen.HandyNotizen;
import dev.mchandy.api.client.PhoneAppScreen;
import dev.mchandy.api.client.PhoneStorage;
import dev.mchandy.api.client.PhoneUi;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Die Notizen-App: Liste mit Notizen, unten ein Textfeld.
 * Enter oder "+" fuegt eine Notiz hinzu, das rote x loescht sie.
 * Gespeichert wird mit PhoneStorage (Datei config/mchandy/apps/handynotizen/notizen.json).
 * Wo neue Notizen landen, stellt man in der Einstellungen-App um (siehe NotizenClient.NEUE_OBEN).
 */
public class NotizenApp extends PhoneAppScreen {
    private static final int ROW_H = 18;
    private static final PhoneStorage STORAGE = PhoneStorage.global(HandyNotizen.APP_ID);

    private final List<String> notes = new ArrayList<>(STORAGE.getStrings("notizen"));

    private EditBox input;
    private int scroll;

    /** Wird beim Oeffnen und nach jeder Aenderung der Fenstergroesse aufgerufen. */
    @Override
    protected void init() {
        String typed = input != null ? input.getValue() : "";
        input = addWidget(new EditBox(font, x + 9, bottom() - 15, width - 38, 10,
                Component.translatable("app.handynotizen.hint")));
        input.setBordered(false);
        input.setTextColor(PhoneUi.TEXT);
        input.setMaxLength(80);
        input.setHint(Component.translatable("app.handynotizen.hint"));
        input.setValue(typed);
        setFocused(input);
    }

    @Override
    public Component title() {
        return Component.translatable("app.handynotizen.title", notes.size());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int listBottom = bottom() - 22;
        if (notes.isEmpty()) {
            PhoneUi.text(g, Component.translatable("app.handynotizen.empty"), x + 8, y + 6, width - 16, PhoneUi.TEXT_GREY);
        }
        // Liste nur oberhalb des Textfelds zeichnen
        enableScissor(g, x, y, right(), listBottom);
        int rowY = y - scroll;
        for (String note : notes) {
            boolean hover = mouseY < listBottom && inside(mouseX, mouseY, x, rowY, width, ROW_H);
            PhoneUi.row(g, x, rowY, right(), ROW_H, hover);
            g.drawString(font, PhoneUi.fit(note, width - 24), x + 6, rowY + 5, PhoneUi.TEXT, false);
            if (hover) g.drawString(font, "x", right() - 10, rowY + 5, PhoneUi.RED, false);
            rowY += ROW_H;
        }
        disableScissor(g);

        // Eingabefeld (das Textfeld selbst zeichnet das Handy) und gelber Plus-Knopf
        PhoneUi.roundedRect(g, x + 4, bottom() - 19, right() - 24, bottom() - 3, 6, PhoneUi.HOVER);
        boolean hoverAdd = PhoneUi.inCircle(mouseX, mouseY, right() - 12, bottom() - 11, 8);
        PhoneUi.circle(g, right() - 12, bottom() - 11, 7, hoverAdd ? PhoneUi.brighter(PhoneUi.YELLOW) : PhoneUi.YELLOW);
        g.fill(right() - 15, bottom() - 12, right() - 9, bottom() - 10, PhoneUi.WHITE);
        g.fill(right() - 13, bottom() - 14, right() - 11, bottom() - 8, PhoneUi.WHITE);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (PhoneUi.inCircle(mouseX, mouseY, right() - 12, bottom() - 11, 8)) {
            add();
            return true;
        }
        if (mouseY < bottom() - 22 && mouseX > right() - 16) {
            int i = (int) Math.floor((mouseY - y + scroll) / ROW_H);
            if (i >= 0 && i < notes.size()) {
                notes.remove(i);
                save();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            add();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        scroll = Mth.clamp(scroll - (int) (scrollY * 12), 0, maxScroll());
        return true;
    }

    private int maxScroll() {
        return Math.max(0, notes.size() * ROW_H - (height - 24));
    }

    private void add() {
        String text = input.getValue().trim();
        if (text.isEmpty()) return;
        boolean top = NotizenClient.NEUE_OBEN.get();
        notes.add(top ? 0 : notes.size(), text);
        input.setValue("");
        scroll = top ? 0 : maxScroll();
        save();
    }

    private void save() {
        STORAGE.set("notizen", notes);
    }
}
