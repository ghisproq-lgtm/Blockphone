package dev.mchandy.client;

import dev.mchandy.MCHandy;
import dev.mchandy.api.client.PhoneApp;
import dev.mchandy.api.client.PhoneAppScreen;
import dev.mchandy.api.client.PhoneIcon;
import dev.mchandy.api.client.PhoneUi;
import dev.mchandy.api.client.RegisterPhoneAppsEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Einstellungen-App: zeigt alle Eintraege aus {@link PhoneSettings} (Schalter und Unterseiten).
 * Eingebaut: "Nicht stoeren" und "Blockierte Kontakte".
 */
public final class SettingsApp extends PhoneAppScreen {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "settings");

    private static final int ROW_H = 22;
    private static final int SIDE = 6;

    @EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
    public static final class Register {
        private Register() {}

        @SubscribeEvent
        public static void apps(RegisterPhoneAppsEvent event) {
            PhoneSettings.addToggle("dnd", 0,
                    () -> Component.translatable("settings.mchandy.dnd"),
                    () -> Component.translatable("settings.mchandy.dnd_hint"),
                    PrivacyClient::dnd, PrivacyClient::setDnd);
            PhoneSettings.addToggle("sharp_screen", 20,
                    () -> Component.translatable("settings.mchandy.sharp"),
                    () -> Component.translatable("settings.mchandy.sharp_hint"),
                    PhoneHd::enabled, PhoneHd::setEnabled);
            PhoneSettings.addPage("blocked", 10,
                    () -> Component.translatable("settings.mchandy.blocked"),
                    () -> String.valueOf(PrivacyClient.blocked().size()),
                    BlockedPage::new);
            event.register(PhoneApp.builder(ID)
                    .name(Component.translatable("settings.mchandy.title"))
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

    /** Fuer das Testfenster: direkt die Unterseite mit dieser ID oeffnen. */
    void openPage(String id) {
        for (PhoneSettings.Entry e : PhoneSettings.entries()) {
            if (e.id().equals(id) && e.page() != null) page = e.page().get();
        }
    }

    // ------------------------------------------------------------ Zeichnen

    private int listTop() {
        return y + 4 - scroll;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (page != null) {
            page.render(g, x, y, width, height, mouseX, mouseY);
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

    // ------------------------------------------------------------ Unterseite: Blockierte Kontakte

    /** Liste der blockierten Spieler, "Freigeben" rechts. */
    static final class BlockedPage extends PhoneSettings.Page {
        private int scroll;

        @Override
        public Component title() {
            return Component.translatable("settings.mchandy.blocked");
        }

        private String unblock() {
            return I18n.get("settings.mchandy.unblock");
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
            var font = PhoneUi.font();
            List<Map.Entry<UUID, String>> list = PrivacyClient.blocked();
            int x0 = x + SIDE, x1 = x + w - SIDE;
            if (list.isEmpty()) {
                PhoneUi.text(g, Component.translatable("settings.mchandy.blocked_none"), x0 + 2, y + 6, x1 - x0 - 4, PhoneUi.TEXT_GREY);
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
            PhoneUi.text(g, Component.translatable("settings.mchandy.blocked_hint"), x0 + 2, textY, x1 - x0 - 4, PhoneUi.TEXT_GREY);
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
