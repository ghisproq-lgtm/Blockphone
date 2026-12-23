package dev.blockphone.client;

import dev.blockphone.Blockphone;
import dev.blockphone.api.client.PhoneApp;
import dev.blockphone.api.client.PhoneAppScreen;
import dev.blockphone.api.client.PhoneIcon;
import dev.blockphone.api.client.PhoneUi;
import dev.blockphone.api.client.RegisterPhoneAppsEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Einstellungen-App: zeigt alle Eintraege aus {@link PhoneSettings} (Schalter und Unterseiten).
 * Eingebaut: "Nicht stoeren", "Toene", "Blockierte Kontakte" und "Scharfer Bildschirm".
 */
public final class SettingsApp extends PhoneAppScreen {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "settings");

    private static final int ROW_H = 22;
    private static final int SIDE = 6;

    public static final class Register {
        private Register() {}

        public static void apps(RegisterPhoneAppsEvent event) {
            PhoneSettings.addToggle("dnd", 0,
                    () -> Component.translatable("settings.blockphone.dnd"),
                    () -> Component.translatable("settings.blockphone.dnd_hint"),
                    PrivacyClient::dnd, PrivacyClient::setDnd);
            PhoneSettings.addToggle("mini_call", 15,
                    () -> Component.translatable("settings.blockphone.mini_call"),
                    () -> Component.translatable("settings.blockphone.mini_call_hint"),
                    MiniCall::enabled, value -> PhoneSettings.setBool("mini_call", value));
            PhoneSettings.addToggle("sharp_screen", 20,
                    () -> Component.translatable("settings.blockphone.sharp"),
                    () -> Component.translatable("settings.blockphone.sharp_hint"),
                    PhoneHd::enabled, PhoneHd::setEnabled);
            PhoneSettings.addPage("sounds", 5,
                    () -> Component.translatable("settings.blockphone.sounds"),
                    () -> PhoneTones.ringtone().name().getString(),
                    SoundsPage::new);
            PhoneSettings.addPage("blocked", 10,
                    () -> Component.translatable("settings.blockphone.blocked"),
                    () -> String.valueOf(PrivacyClient.blocked().size()),
                    BlockedPage::new);
            event.register(PhoneApp.builder(ID)
                    .name(Component.translatable("settings.blockphone.title"))
                    .icon(PhoneIcon.pixelArt(PhoneUi.GREY, ICON_PIXELS, c -> c == '#' ? 0xFF3A3A3C : 0))
                    .color(PhoneUi.GREY)
                    .screen(SettingsApp::new)
                    .order(1000)
                    .build());
        }
    }

    private PhoneSettings.Page page;
    private int scroll;
    /** Hoehe der ganzen Liste (vom letzten Zeichnen). */
    private int contentHeight;

    @Override
    public int backgroundColor() {
        return PhoneUi.LIST_BG;
    }

    @Override
    public Component title() {
        return page != null ? page.title() : super.title();
    }

    @Override
    public boolean back() {
        if (page == null) return false;
        page = null;
        scroll = 0;
        return true;
    }

    // @dev
    /** Fuer das Testfenster: beim naechsten Oeffnen der App gleich diese Unterseite zeigen. */
    static String debugOpenPage;

    public SettingsApp() {
        if (debugOpenPage != null) {
            openPage(debugOpenPage);
            debugOpenPage = null;
        }
    }

    /** Fuer das Testfenster: die offene Unterseite (oder null). */
    PhoneSettings.Page page() {
        return page;
    }

    /** Fuer das Testfenster: direkt die Unterseite mit dieser ID oeffnen. */
    void openPage(String id) {
        for (PhoneSettings.Entry e : PhoneSettings.entries()) {
            if (e.id().equals(id) && e.page() != null) page = e.page().get();
        }
    }
    // @end-dev

    // ------------------------------------------------------------ Zeichnen

    private int listTop() {
        return y + 4 - scroll;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (page != null) {
            enableScissor(g, x, y, right(), bottom());
            page.render(g, x, y, width, height, mouseX, mouseY);
            disableScissor(g);
            return;
        }
        enableScissor(g, x, y, right(), bottom());
        int ry = listTop();
        for (PhoneSettings.Entry e : PhoneSettings.entries()) {
            ry = drawEntry(g, e, ry, mouseX, mouseY);
        }
        disableScissor(g);
        contentHeight = ry - listTop();
    }

    /** Zeichnet einen Eintrag ab ry und gibt die naechste freie Hoehe zurueck. */
    private int drawEntry(GuiGraphics g, PhoneSettings.Entry e, int ry, int mouseX, int mouseY) {
        int x0 = x + SIDE, x1 = right() - SIDE;
        boolean hover = inside(mouseX, mouseY, x0, ry, x1 - x0, ROW_H) && mouseY >= y;
        PhoneUi.roundedRect(g, x0, ry, x1, ry + ROW_H, 5, hover && !e.isToggle() ? PhoneUi.HOVER : PhoneUi.WHITE);
        String label = PhoneUi.fit(e.label().get().getString(), x1 - x0 - 40);
        g.drawString(font, label, x0 + 6, ry + 7, PhoneUi.TEXT, false);
        if (e.isToggle()) {
            PhoneUi.toggle(g, x1 - 26, ry + 5, e.get().getAsBoolean());
        } else {
            String value = e.value() != null ? e.value().get() : "";
            String arrow = ">";
            g.drawString(font, arrow, x1 - 6 - font.width(arrow), ry + 7, PhoneUi.TEXT_GREY, false);
            if (value != null && !value.isEmpty()) {
                g.drawString(font, value, x1 - 10 - font.width(arrow) - font.width(value), ry + 7, PhoneUi.TEXT_GREY, false);
            }
        }
        ry += ROW_H + 2;
        if (e.hint() != null) {
            List<FormattedCharSequence> lines = font.split(e.hint().get(), x1 - x0 - 8);
            for (FormattedCharSequence l : lines) {
                g.drawString(font, l, x0 + 4, ry, PhoneUi.TEXT_GREY, false);
                ry += 9;
            }
            ry += 2;
        }
        return ry + 6;
    }

    // ------------------------------------------------------------ Eingaben

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || mouseY < y) return false;
        if (page != null) return page.click(mouseX, mouseY, x, y, width, height);
        int x0 = x + SIDE, x1 = right() - SIDE;
        int ry = listTop();
        for (PhoneSettings.Entry e : PhoneSettings.entries()) {
            if (inside(mouseX, mouseY, x0, ry, x1 - x0, ROW_H)) {
                if (e.isToggle()) e.set().accept(!e.get().getAsBoolean());
                else if (e.page() != null) {
                    page = e.page().get();
                    scroll = 0;
                }
                return true;
            }
            ry += ROW_H + 2;
            if (e.hint() != null) ry += font.split(e.hint().get(), x1 - x0 - 8).size() * 9 + 2;
            ry += 6;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && page != null) return page.drag(mouseX, mouseY, x, y, width, height);
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && page != null) return page.release(mouseX, mouseY, x, y, width, height);
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (page != null) return page.scroll(scrollY);
        scroll = Math.max(0, Math.min(scroll - (int) (scrollY * 12), contentHeight + 4 - height));
        return true;
    }

    // ------------------------------------------------------------ Symbol

    private static final String[] ICON_PIXELS = {
            "..............",
            "......##......",
            "..##..##..##..",
            "..###.##.###..",
            "...########...",
            "...###..###...",
            ".####....####.",
            ".####....####.",
            "...###..###...",
            "...########...",
            "..###.##.###..",
            "..##..##..##..",
            "......##......",
            "..............",
    };

    // ------------------------------------------------------------ Unterseite: Toene

    /**
     * Lautstaerke (Schieberegler), Klingelton und Nachrichtenton. Antippen waehlt und spielt die Melodie
     * einmal vor. Gespeichert nur auf diesem PC.
     */
    static final class SoundsPage extends PhoneSettings.Page {
        private static final int ITEM_H = 16;
        private static final int SLIDER_H = 22;
        private static final int RADIUS = 5;

        /** Klickflaeche vom letzten Zeichnen. */
        private record Hit(String id, int x, int y, int w, int h, Runnable action) {}

        private final List<Hit> hits = new java.util.ArrayList<>();
        private int scroll;
        private int contentHeight;
        private int visibleHeight;
        /** Schieberegler: Bahn vom letzten Zeichnen, Stufe waehrend des Ziehens (-1 = zieht nicht). */
        private int trackX0, trackX1, sliderY;
        private int dragLevel = -1;

        @Override
        public Component title() {
            return Component.translatable("settings.blockphone.sounds");
        }

        // @dev
        /** Fuer das Testfenster: Melodie antippen wie mit der Maus (erste mit dieser ID). */
        boolean debugTap(String toneId) {
            for (Hit hit : hits) {
                if (hit.id().equals(toneId)) {
                    hit.action().run();
                    return true;
                }
            }
            return false;
        }

        /** Fuer das Testfenster. */
        void scrollTo(int px) {
            scroll = Math.max(0, Math.min(px, contentHeight - visibleHeight));
        }
        // @end-dev

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
            var font = PhoneUi.font();
            hits.clear();
            visibleHeight = h;
            int x0 = x + SIDE, x1 = x + w - SIDE;
            int top = y + 4 - scroll;
            int ry = top;

            // Lautstaerke
            ry = header(g, Component.translatable("settings.blockphone.volume"), x0, ry);
            PhoneUi.roundedRect(g, x0, ry, x1, ry + SLIDER_H, RADIUS, PhoneUi.WHITE);
            int level = dragLevel >= 0 ? dragLevel : PhoneTones.volume();
            PhoneUi.pixelGrid(g, x0 + 6, ry + 8, 1, SPEAKER_QUIET, c -> c == '#' ? PhoneUi.TEXT_GREY : 0);
            PhoneUi.pixelGrid(g, x1 - 16, ry + 8, 1, SPEAKER_LOUD, c -> c == '#' ? PhoneUi.TEXT_GREY : 0);
            trackX0 = x0 + 18;
            trackX1 = x1 - 22;
            sliderY = ry;
            int mid = ry + SLIDER_H / 2;
            int knob = trackX0 + (trackX1 - trackX0) * level / PhoneTones.VOLUME_MAX;
            g.fill(trackX0, mid - 1, knob, mid + 1, PhoneUi.BLUE);
            g.fill(knob, mid - 1, trackX1, mid + 1, PhoneUi.SEPARATOR);
            PhoneUi.circle(g, knob, mid, 5, PhoneUi.SEPARATOR);
            PhoneUi.circle(g, knob, mid, 4, PhoneUi.WHITE);
            ry += SLIDER_H;
            ry = footer(g, Component.translatable("settings.blockphone.volume_hint"), x0, x1, ry);

            // Klingelton
            ry = header(g, Component.translatable("settings.blockphone.ringtone"), x0, ry);
            ry = toneList(g, PhoneTones.RINGTONES, PhoneTones.ringtone(), x0, x1, ry, y, h, mouseX, mouseY, t -> {
                PhoneTones.setRingtone(t);
                PhoneTones.preview(t, PhoneTones.volume());
            });
            ry = footer(g, Component.translatable("settings.blockphone.ringtone_hint"), x0, x1, ry);

            // Nachrichtenton
            ry = header(g, Component.translatable("settings.blockphone.message_tone"), x0, ry);
            ry = toneList(g, PhoneTones.MESSAGE_TONES, PhoneTones.messageTone(), x0, x1, ry, y, h, mouseX, mouseY, t -> {
                PhoneTones.setMessageTone(t);
                PhoneTones.preview(t, PhoneTones.volume());
            });
            ry = footer(g, Component.translatable("settings.blockphone.message_tone_hint"), x0, x1, ry);
            contentHeight = ry - top;
        }

        /** Graue Ueberschrift ueber einer Gruppe. */
        private static int header(GuiGraphics g, Component text, int x0, int ry) {
            g.drawString(PhoneUi.font(), text.getString().toUpperCase(java.util.Locale.ROOT), x0 + 4, ry + 2, PhoneUi.TEXT_GREY, false);
            return ry + 12;
        }

        /** Graue Erklaerung unter einer Gruppe. */
        private static int footer(GuiGraphics g, Component text, int x0, int x1, int ry) {
            return ry + 3 + PhoneUi.text(g, text, x0 + 4, ry + 3, x1 - x0 - 8, PhoneUi.TEXT_GREY) + 6;
        }

        private int toneList(GuiGraphics g, List<PhoneTones.Tone> tones, PhoneTones.Tone chosen, int x0, int x1, int ry,
                             int clipY, int clipH, int mouseX, int mouseY, java.util.function.Consumer<PhoneTones.Tone> pick) {
            var font = PhoneUi.font();
            for (int i = 0; i < tones.size(); i++) {
                PhoneTones.Tone t = tones.get(i);
                boolean first = i == 0, last = i == tones.size() - 1;
                boolean hover = inside(mouseX, mouseY, x0, ry, x1 - x0, ITEM_H) && mouseY >= clipY && mouseY < clipY + clipH;
                rowBackground(g, x0, ry, x1, ry + ITEM_H, first, last, hover ? PhoneUi.HOVER : PhoneUi.WHITE);
                if (!last) g.fill(x0 + 6, ry + ITEM_H - 1, x1, ry + ITEM_H, PhoneUi.SEPARATOR);
                g.drawString(font, PhoneUi.fit(t.name().getString(), x1 - x0 - 24), x0 + 6, ry + 4, PhoneUi.TEXT, false);
                if (t == chosen) PhoneUi.pixelGrid(g, x1 - 14, ry + 5, 1, CHECK, c -> c == '#' ? PhoneUi.BLUE : 0);
                hits.add(new Hit(t.id(), x0, ry, x1 - x0, ITEM_H, () -> pick.accept(t)));
                ry += ITEM_H;
            }
            return ry;
        }

        /** Zeile in einer Gruppe: oben bzw. unten runde Ecken, sonst gerade. */
        private static void rowBackground(GuiGraphics g, int x0, int y0, int x1, int y1, boolean first, boolean last, int color) {
            if (first || last) PhoneUi.roundedRect(g, x0, y0, x1, y1, RADIUS, color);
            if (first && last) return;
            if (first) g.fill(x0, y1 - RADIUS, x1, y1, color);
            else if (last) g.fill(x0, y0, x1, y0 + RADIUS, color);
            else g.fill(x0, y0, x1, y1, color);
        }

        private int levelAt(double mouseX) {
            double f = (mouseX - trackX0) / Math.max(1, trackX1 - trackX0);
            return (int) Math.round(Math.max(0, Math.min(1, f)) * PhoneTones.VOLUME_MAX);
        }

        @Override
        public boolean click(double mouseX, double mouseY, int x, int y, int w, int h) {
            if (mouseY < y || mouseY >= y + h) return false;
            if (inside(mouseX, mouseY, trackX0 - 8, sliderY, trackX1 - trackX0 + 16, SLIDER_H)) {
                dragLevel = levelAt(mouseX);
                return true;
            }
            for (Hit hit : hits) {
                if (inside(mouseX, mouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().run();
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean drag(double mouseX, double mouseY, int x, int y, int w, int h) {
            if (dragLevel < 0) return false;
            dragLevel = levelAt(mouseX);
            return true;
        }

        @Override
        public boolean release(double mouseX, double mouseY, int x, int y, int w, int h) {
            if (dragLevel < 0) return false;
            PhoneTones.setVolume(dragLevel);
            PhoneTones.preview(PhoneTones.messageTone(), dragLevel);
            dragLevel = -1;
            return true;
        }

        @Override
        public boolean scroll(double scrollY) {
            scroll = Math.max(0, Math.min(scroll - (int) (scrollY * 12), contentHeight + 4 - visibleHeight));
            return true;
        }

        private static boolean inside(double mx, double my, int x, int y, int w, int h) {
            return PhoneUi.inside(mx, my, x, y, w, h);
        }

        private static final String[] CHECK = {
                "......##",
                ".....##.",
                "##..##..",
                ".####...",
                "..##....",
        };

        private static final String[] SPEAKER_QUIET = {
                "...#",
                "..##",
                "####",
                "####",
                "..##",
                "...#",
        };

        private static final String[] SPEAKER_LOUD = {
                "...#...#..",
                "..##.#..#.",
                "####..#.#.",
                "####..#.#.",
                "..##.#..#.",
                "...#...#..",
        };
    }

    // ------------------------------------------------------------ Unterseite: Blockierte Kontakte

    /** Liste der blockierten Spieler, "Freigeben" rechts. */
    static final class BlockedPage extends PhoneSettings.Page {
        private int scroll;

        @Override
        public Component title() {
            return Component.translatable("settings.blockphone.blocked");
        }

        private String unblock() {
            return I18n.get("settings.blockphone.unblock");
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
            var font = PhoneUi.font();
            List<Map.Entry<UUID, String>> list = PrivacyClient.blocked();
            int x0 = x + SIDE, x1 = x + w - SIDE;
            if (list.isEmpty()) {
                PhoneUi.text(g, Component.translatable("settings.blockphone.blocked_none"), x0 + 2, y + 6, x1 - x0 - 4, PhoneUi.TEXT_GREY);
                return;
            }
            int ry = y + 4 - scroll;
            for (Map.Entry<UUID, String> e : list) {
                if (ry > y + h) break;
                PhoneUi.roundedRect(g, x0, ry, x1, ry + ROW_H, 5, PhoneUi.WHITE);
                String u = unblock();
                g.drawString(font, PhoneUi.fit(e.getValue(), x1 - x0 - font.width(u) - 16), x0 + 6, ry + 7, PhoneUi.TEXT, false);
                boolean hover = inside(mouseX, mouseY, x1 - font.width(u) - 10, ry, font.width(u) + 10, ROW_H);
                g.drawString(font, u, x1 - 6 - font.width(u), ry + 7, hover ? 0xFF64B5FF : PhoneUi.BLUE, false);
                ry += ROW_H + 3;
            }
            int textY = ry + 4;
            PhoneUi.text(g, Component.translatable("settings.blockphone.blocked_hint"), x0 + 2, textY, x1 - x0 - 4, PhoneUi.TEXT_GREY);
        }

        @Override
        public boolean click(double mouseX, double mouseY, int x, int y, int w, int h) {
            var font = PhoneUi.font();
            int x0 = x + SIDE, x1 = x + w - SIDE;
            int ry = y + 4 - scroll;
            String u = unblock();
            for (Map.Entry<UUID, String> e : PrivacyClient.blocked()) {
                if (inside(mouseX, mouseY, x1 - font.width(u) - 10, ry, font.width(u) + 10, ROW_H)) {
                    PrivacyClient.setBlocked(e.getKey(), e.getValue(), false);
                    return true;
                }
                ry += ROW_H + 3;
            }
            return false;
        }

        @Override
        public boolean scroll(double scrollY) {
            scroll = Math.max(0, Math.min(scroll - (int) (scrollY * 12), Math.max(0, PrivacyClient.blocked().size() * (ROW_H + 3) - 60)));
            return true;
        }

        private static boolean inside(double mx, double my, int x, int y, int w, int h) {
            return PhoneUi.inside(mx, my, x, y, w, h);
        }
    }
}
