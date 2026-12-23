package dev.blockphone.client;

import dev.blockphone.api.client.PhoneUi;
import dev.blockphone.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Position relativ zur freien Flaeche, damit das Bild bei anderer GUI-Skalierung sichtbar bleibt. */
final class MiniCall {
    private static final int W = 62, H = 94;
    private int x, y;
    private double dx, dy;
    private boolean pressed, moved;
    private int call;

    static boolean enabled() { return PhoneSettings.getBool("mini_call", false); }

    boolean render(GuiGraphics g) {
        if (!enabled() || ClientCall.state() != CallState.ACTIVE) return false;
        var view = PhoneView.forSelf();
        if (view == null) return false;
        if (!pressed) {
            x = Math.round((g.guiWidth() - W) * Mth.clamp(PhoneSettings.getInt("mini_x", 975), 0, 1000) / 1000f);
            y = Math.round((g.guiHeight() - H) * Mth.clamp(PhoneSettings.getInt("mini_y", 40), 0, 1000) / 1000f);
        }
        var font = Minecraft.getInstance().font;
        var peer = view.main();
        var tex = peer == null || peer.cameraOff() ? null : PhoneItemRenderer.peerVideo(peer);
        g.pose().pushPose();
//? if >=26.4 {
/*        g.nextStratum();
*///?} else {
        g.pose().translate(0, 0, 350);
//?}
        g.fill(x, y, x + W, y + H, 0xFF16181C);
        if (tex != null) {
            dev.blockphone.client.PhoneTextures.blit(g, tex.id(), x + 1, y + 1, W - 2, H - 2, 0f, tex.flipped() ? 1f : 0f, 1, tex.flipped() ? -1 : 1, 1, 1);
        }
        g.fill(x, y + H - 24, x + W, y + H, 0xDF16181C);
        g.drawString(font, PhoneUi.fit(ClientCall.title(), W - 6), x + 3, y + H - 21, 0xFFFFFFFF, false);
        g.drawString(font, view.timer(), x + 3, y + H - 10, 0xFF59E791, false);
        if (ClientCall.isMuted()) g.fill(x + W - 9, y + H - 9, x + W - 4, y + H - 4, 0xFFFF5555);
        g.pose().popPose();
        return true;
    }

    boolean press(double mx, double my) {
        if (!enabled() || ClientCall.state() != CallState.ACTIVE || mx < x || my < y || mx >= x + W || my >= y + H) return false;
        dx = mx - x;
        dy = my - y;
        pressed = true;
        moved = false;
        call = ClientCall.callId();
        return true;
    }

    boolean drag(double mx, double my, int width, int height) {
        if (!pressed) return false;
        if (!moved && Math.abs(mx - dx - x) + Math.abs(my - dy - y) < 3) return true;
        moved = true;
        x = Mth.clamp((int) (mx - dx), 0, Math.max(0, width - W));
        y = Mth.clamp((int) (my - dy), 0, Math.max(0, height - H));
        return true;
    }

    boolean release(int width, int height) {
        if (!pressed) return false;
        pressed = false;
        if (call != ClientCall.callId()) return true;
        if (moved) {
            PhoneSettings.setInt("mini_x", Math.round(x * 1000f / Math.max(1, width - W)));
            PhoneSettings.setInt("mini_y", Math.round(y * 1000f / Math.max(1, height - H)));
        } else ClientCall.minimize(false);
        return true;
    }

    void cancel() { pressed = false; }
}
