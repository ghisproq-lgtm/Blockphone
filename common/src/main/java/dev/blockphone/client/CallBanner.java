package dev.blockphone.client;

import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** Kleines Banner oben im Bild (wie bei iOS), solange ein Anruf laeuft oder klingelt. */
public final class CallBanner {
    private CallBanner() {}
    private static final MiniCall MINI = new MiniCall();

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;
        CallState s = ClientCall.state();
        if (s == CallState.NONE) return;
        if (mc.screen instanceof PhoneScreen) return; // dort gibt es die grosse Ansicht

        if (s == CallState.ACTIVE && MINI.render(g)) return;
        Font font = mc.font;
        String name = ClientCall.title();
        String accept = BlockphoneClient.ACCEPT.getTranslatedKeyMessage().getString();
        String decline = BlockphoneClient.DECLINE.getTranslatedKeyMessage().getString();
        String line1;
        String line2;
        int accent;
        switch (s) {
            case RINGING_IN -> {
                line1 = (ClientCall.isGroup() ? I18n.get("phone.blockphone.group_short") + ": " : I18n.get("phone.blockphone.call_short") + ": ") + name;
                line2 = "[" + accept + "] " + I18n.get("phone.blockphone.accept")
                        + "   [" + decline + "] " + I18n.get("phone.blockphone.decline");
                accent = 0xFF34C759;
            }
            case RINGING_OUT -> {
                line1 = I18n.get("phone.blockphone.calling") + " " + name;
                line2 = "[" + decline + "] " + I18n.get("phone.blockphone.hang_up");
                accent = 0xFF34C759;
            }
            case ACTIVE -> {
                long sec = Math.max(0, (System.currentTimeMillis() - ClientCall.startMs()) / 1000);
                line1 = name + "  " + String.format("%d:%02d", sec / 60, sec % 60)
                        + (ClientCall.isMuted() ? "  " + I18n.get("phone.blockphone.muted") : "");
                String notice = ClientCall.notice();
                line2 = notice != null ? notice : "[" + decline + "] " + I18n.get("phone.blockphone.hang_up");
                accent = 0xFF34C759;
            }
            default -> {
                line1 = name;
                line2 = I18n.get(switch (s) {
                    case BUSY -> "phone.blockphone.state_busy";
                    case DECLINED -> "phone.blockphone.state_declined";
                    case MISSED -> "phone.blockphone.state_missed";
                    case UNAVAILABLE -> "phone.blockphone.state_unavailable";
                    default -> "phone.blockphone.state_ended";
                });
                accent = 0xFFFF3B30;
            }
        }

        int w = Math.max(font.width(line1), font.width(line2)) + 30;
        int x = (g.guiWidth() - w) / 2;
        int y = 6;
        g.fill(x + 2, y, x + w - 2, y + 26, 0xE61C1C1E);
        g.fill(x, y + 2, x + w, y + 24, 0xE61C1C1E);
        g.fill(x + 6, y + 8, x + 16, y + 18, accent);
        g.fill(x + 8, y + 11, x + 14, y + 15, 0xFFFFFFFF);
        g.drawString(font, line1, x + 22, y + 4, 0xFFFFFFFF, false);
        g.drawString(font, line2, x + 22, y + 15, 0xFFAEAEB2, false);
    }
}
