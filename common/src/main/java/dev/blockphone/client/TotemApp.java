package dev.blockphone.client;

import dev.blockphone.Blockphone;
import dev.blockphone.PhoneTotem;
import dev.blockphone.api.client.PhoneApp;
import dev.blockphone.api.client.PhoneAppScreen;
import dev.blockphone.api.client.PhoneApps;
import dev.blockphone.api.client.PhoneIcon;
import dev.blockphone.api.client.PhoneUi;
import dev.blockphone.net.TotemPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import dev.blockphone.net.PacketDistributor;

import java.util.List;

/**
 * Totem-App: zeigt, ob ein Totem der Unsterblichkeit im Handy steckt, und setzt eins ein oder nimmt es heraus.
 * Die App schickt nur den Wunsch, der Server prueft und aendert das Handy-Item (siehe TotemManager).
 * Angezeigt wird immer der echte Stand aus dem Inventar.
 */
public class TotemApp extends PhoneAppScreen {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "totem");
    static final int COLOR = 0xFF0F7B6C;
    private static final int GOLD = 0xFFF2C230;
    private static final int EMERALD = 0xFF3FE08A;

    /** Eigenes flaches Symbol: goldene Figur mit gruenen Augen. */
    private static final String[] ICON = {
            "..............",
            "..............",
            ".....####.....",
            ".....#EE#.....",
            ".....####.....",
            "...########...",
            "..##.####.##..",
            "..#..####..#..",
            ".....####.....",
            ".....#..#.....",
            ".....#..#.....",
            "....##..##....",
            "..............",
            "..............",
    };

    // @dev
    /** Fuer den Testlauf: die gerade offene App. */
    static TotemApp open;
    // @end-dev

    /** Nach einem Klick kurz sperren, bis der Server geantwortet hat (Inventar kommt zurueck). */
    private int waitTicks;
    private boolean waitFor;

    // Knopf (in render berechnet, in mouseClicked benutzt)
    private int bx, by, bw, bh;
    private boolean buttonActive;

    /** Meldet die App an (einmal beim Start, aus BuiltinApps). */
    static void register() {
        PhoneApps.register(PhoneApp.builder(ID)
                .name(Component.translatable("app.blockphone.totem"))
                .icon(PhoneIcon.pixelArt(COLOR, ICON, c -> switch (c) {
                    case '#' -> GOLD;
                    case 'E' -> EMERALD;
                    default -> 0;
                }))
                .color(COLOR)
                .screen(TotemApp::new)
                .order(50)
                .build());
    }

    @Override
    protected void init() {
        // @dev
        open = this;
        // @end-dev
    }

    @Override
    public void removed() {
        // @dev
        if (open == this) open = null;
        // @end-dev
    }

    @Override
    public int backgroundColor() {
        return PhoneUi.LIST_BG;
    }

    @Override
    public void tick() {
        if (waitTicks > 0) {
            waitTicks--;
            // Server hat geantwortet: sofort wieder frei
            if (minecraft.player != null && PhoneTotem.hasTotem(PhoneTotem.targetPhone(minecraft.player)) == waitFor) waitTicks = 0;
        }
    }

    // ------------------------------------------------------------ Zustand

    private static boolean serverSupports() {
        var c = net.minecraft.client.Minecraft.getInstance().getConnection();
        return c != null && PacketDistributor.canSendToServer(TotemPayloads.Use.TYPE);
    }

    /** Wunsch an den Server: Totem einsetzen (true) oder herausnehmen (false). */
    static boolean send(boolean insert) {
        if (!serverSupports()) return false;
        PacketDistributor.sendToServer(new TotemPayloads.Use(insert));
        return true;
    }

    private void press(boolean insert) {
        if (!send(insert)) return;
        waitTicks = 20;
        waitFor = insert;
//? if >=26.4 {
/*        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
*///?} else {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
//?}
    }

    // @dev
    /** Fuer den Testlauf: Knopf druecken wie mit der Maus. */
    boolean debugPress() {
        if (!buttonActive) return false;
        mouseClicked(bx + 1, by + 1, 0);
        return true;
    }
    // @end-dev

    // ------------------------------------------------------------ Zeichnen

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        LocalPlayer player = minecraft.player;
        if (player == null) return;
        ItemStack phone = PhoneTotem.targetPhone(player);
        boolean enabled = PhoneTotem.enabledOnClient();
        boolean inside = PhoneTotem.hasTotem(phone);
        boolean offhand = !phone.isEmpty() && phone == player.getItemInHand(InteractionHand.OFF_HAND);

        int cx = x + width / 2;
        int cardX0 = x + 8, cardX1 = right() - 8;
        int top = y + 10;

        // Karte mit Fach (wie ein Minecraft-Inventarplatz) und Status
        int cardH = 112;
        PhoneUi.roundedRect(g, cardX0, top, cardX1, top + cardH, 8, PhoneUi.WHITE);
        int slot = 40;
        int sx = cx - slot / 2, sy = top + 10;
        slot(g, sx, sy, slot);
        if (inside) {
            ItemStack shown = PhoneTotem.totem(phone);
            float s = PhoneUi.snapScale(2f);
            g.pose().pushPose();
//? if >=26.4 {
/*            g.pose().translate(PhoneUi.snap(sx + (slot - 16 * s) / 2f), PhoneUi.snap(sy + (slot - 16 * s) / 2f));
*///?} else {
            g.pose().translate(PhoneUi.snap(sx + (slot - 16 * s) / 2f), PhoneUi.snap(sy + (slot - 16 * s) / 2f), 0);
//?}
//? if >=26.4 {
/*            g.pose().scale(s, s);
*///?} else {
            g.pose().scale(s, s, 1f);
//?}
            g.renderItem(shown, 0, 0);
            g.pose().popPose();
        }

        Component title;
        Component status;
        int statusColor;
        if (phone.isEmpty()) {
            title = Component.translatable("screen.blockphone.totem.no_phone");
            status = Component.empty();
            statusColor = PhoneUi.TEXT_GREY;
        } else {
            title = Component.translatable(inside ? "screen.blockphone.totem.inside" : "screen.blockphone.totem.empty");
            if (!enabled) {
                status = Component.translatable("screen.blockphone.totem.disabled");
                statusColor = PhoneUi.RED;
            } else if (!inside) {
                status = Component.empty();
                statusColor = PhoneUi.TEXT_GREY;
            } else if (offhand) {
                status = Component.translatable("screen.blockphone.totem.active");
                statusColor = 0xFF1E9E48; // gruen, auf Weiss gut lesbar
            } else {
                status = Component.translatable("screen.blockphone.totem.inactive");
                statusColor = 0xFFD27A00; // orange, auf Weiss gut lesbar
            }
        }
        int ty = sy + slot + 8;
        centered(g, title, cx, ty, cardX1 - cardX0 - 12, PhoneUi.TEXT);
        centered(g, status, cx, ty + 14, cardX1 - cardX0 - 12, statusColor);

        // Knopf
        bx = cardX0;
        bw = cardX1 - cardX0;
        bh = 20;
        by = top + cardH + 10;
        String label;
        int color;
        if (phone.isEmpty() || !enabled && !inside) {
            buttonActive = false;
            label = null;
            color = 0;
        } else if (inside) {
            buttonActive = waitTicks == 0;
            label = Component.translatable("screen.blockphone.totem.remove").getString();
            color = PhoneUi.RED;
        } else if (PhoneTotem.findTotemSlot(player) >= 0) {
            buttonActive = waitTicks == 0;
            label = Component.translatable("screen.blockphone.totem.insert").getString();
            color = PhoneUi.BLUE;
        } else {
            buttonActive = false;
            label = Component.translatable("screen.blockphone.totem.none_in_inventory").getString();
            color = PhoneUi.SEPARATOR;
        }
        int textY = by;
        if (label != null) {
            if (!buttonActive && color != PhoneUi.SEPARATOR) color = PhoneUi.GREY;
            PhoneUi.button(g, bx, by, bw, bh, PhoneUi.fit(label, bw - 8), color,
                    buttonActive && inside(mouseX, mouseY, bx, by, bw, bh));
            textY = by + bh + 10;
        }

        // Erklaerung
        PhoneUi.text(g, Component.translatable("screen.blockphone.totem.hint"), cardX0 + 4, textY, bw - 8, PhoneUi.TEXT_GREY);
    }

    /** Fach im Stil eines Minecraft-Inventarplatzes: oben/links dunkel, unten/rechts hell. */
    private static void slot(GuiGraphics g, int x, int y, int size) {
        g.fill(x, y, x + size, y + size, 0xFF8B8B8B);
        g.fill(x, y, x + size - 2, y + 2, 0xFF373737);
        g.fill(x, y, x + 2, y + size - 2, 0xFF373737);
        g.fill(x + 2, y + size - 2, x + size, y + size, 0xFFFFFFFF);
        g.fill(x + size - 2, y + 2, x + size, y + size, 0xFFFFFFFF);
    }

    /** Text mittig, bei Bedarf umgebrochen. */
    private void centered(GuiGraphics g, Component text, int cx, int y, int maxWidth, int color) {
        List<FormattedCharSequence> lines = font.split(text, Math.max(10, maxWidth));
        int ly = y;
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, cx - font.width(l) / 2, ly, color, false);
            ly += 10;
        }
    }

    // ------------------------------------------------------------ Eingaben

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || !buttonActive || !inside(mouseX, mouseY, bx, by, bw, bh)) return false;
        LocalPlayer player = minecraft.player;
        if (player == null) return false;
        press(!PhoneTotem.hasTotem(PhoneTotem.targetPhone(player)));
        return true;
    }
}
