package dev.blockphone.api.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Farben und kleine Zeichen-Helfer im Stil des Handys, damit eigene Apps
 * genauso aussehen wie die eingebauten.
 */
public final class PhoneUi {
    public static final int WHITE = 0xFFFFFFFF;
    public static final int BLACK = 0xFF000000;
    public static final int BLUE = 0xFF0A84FF;
    public static final int GREEN = 0xFF34C759;
    public static final int RED = 0xFFFF3B30;
    public static final int ORANGE = 0xFFFF9500;
    public static final int YELLOW = 0xFFFFCC00;
    public static final int PURPLE = 0xFFAF52DE;
    public static final int PINK = 0xFFFF2D55;
    public static final int GREY = 0xFF8E8E93;

    /** Normaler Text auf hellem Grund. */
    public static final int TEXT = 0xFF000000;
    /** Grauer Nebentext. */
    public static final int TEXT_GREY = 0xFF8E8E93;
    /** Hintergrund von Listen (wie in Kontakte). */
    public static final int LIST_BG = 0xFFF2F2F7;
    /** Trennlinie zwischen Listenzeilen. */
    public static final int SEPARATOR = 0xFFD1D1D6;
    /** Zeile unter der Maus. */
    public static final int HOVER = 0xFFE5E5EA;

    private PhoneUi() {}

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    public static boolean inCircle(double mouseX, double mouseY, int cx, int cy, int r) {
        double dx = mouseX - cx, dy = mouseY - cy;
        return dx * dx + dy * dy <= r * r;
    }

    /**
     * Radius einer Form, die mit Abstand {@code inset} in einer Form mit Radius {@code outer} liegt,
     * damit beide Ecken sauber ineinander verlaufen (konzentrisch). Nie kleiner als 1.
     */
    public static int innerRadius(int outer, int inset) {
        return Math.max(1, outer - inset);
    }

    /**
     * Wie fein Rundungen gestuft werden: Stufen pro Handy-Pixel. Im scharfen Modus so fein wie die
     * Bildpunkte (Treppe mit mehr, kleineren Pixeln, aber harte Kanten wie bei Minecraft), sonst 1.
     */
    private static int steps() {
        int p = dev.blockphone.client.PhoneHd.pixels();
        return Math.max(1, Math.min(p, 4));
    }

    /** Rechteck mit abgerundeten Ecken (Radius r in Pixeln). Ecken als feine Pixel-Treppe. */
    public static void roundedRect(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int color) {
        if (x1 < x0) { int t = x0; x0 = x1; x1 = t; } // wie g.fill: vertauschte Ecken sind erlaubt
        if (y1 < y0) { int t = y0; y0 = y1; y1 = t; }
        r = Math.max(0, Math.min(r, Math.min(x1 - x0, y1 - y0) / 2));
        int s = steps();
        Quads q = new Quads(g, color);
        q.add(x0 + r, y0, x1 - r, y1);
        for (int i = 0; i < r * s; i++) {
            float top = i / (float) s, bottom = (i + 1) / (float) s;
            float inset = cornerInset(r, i, s);
            q.add(x0 + inset, y0 + top, x0 + r, y0 + bottom);
            q.add(x1 - r, y0 + top, x1 - inset, y0 + bottom);
            q.add(x0 + inset, y1 - bottom, x0 + r, y1 - top);
            q.add(x1 - r, y1 - bottom, x1 - inset, y1 - top);
        }
        q.add(x0, y0 + r, x0 + r, y1 - r);
        q.add(x1 - r, y0 + r, x1, y1 - r);
        q.done();
    }

    /**
     * Malt in den vier Ecken die Flaeche ausserhalb einer Rundung mit Radius r in der Farbe {@code color}
     * (z. B. Rahmenfarbe ueber einem eckigen Bild), damit es runde Ecken bekommt.
     */
    public static void cornerMask(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(x1 - x0, y1 - y0) / 2));
        int s = steps();
        Quads q = new Quads(g, color);
        for (int i = 0; i < r * s; i++) {
            float top = i / (float) s, bottom = (i + 1) / (float) s;
            float inset = cornerInset(r, i, s);
            q.add(x0, y0 + top, x0 + inset, y0 + bottom);
            q.add(x1 - inset, y0 + top, x1, y0 + bottom);
            q.add(x0, y1 - bottom, x0 + inset, y1 - top);
            q.add(x1 - inset, y1 - bottom, x1, y1 - top);
        }
        q.done();
    }

    /** Einrueckung der Stufe i (von aussen gezaehlt) einer Ecke mit Radius r bei s Stufen pro Pixel. */
    private static float cornerInset(int r, int i, int s) {
        double dy = r - (i + 0.5) / s;
        return Math.round((r - Math.sqrt(r * (double) r - dy * dy)) * s) / (float) s;
    }

    /** Gefuellter Kreis um (cx, cy), als feine Pixel-Treppe. */
    public static void circle(GuiGraphics g, int cx, int cy, int r, int color) {
        int s = steps();
        Quads q = new Quads(g, color);
        for (int i = -r * s; i < r * s; i++) {
            double mid = (i + 0.5) / s;
            float half = Math.round(Math.sqrt(Math.max(0, r * (double) r - mid * mid)) * s) / (float) s;
            q.add(cx - half, cy + i / (float) s, cx + half, cy + (i + 1) / (float) s);
        }
        q.done();
    }

    /** Sammelt die Rechtecke einer Form und zeichnet sie in einem Rutsch (statt jedes einzeln, spart Zeit). */
    private static final class Quads {
        private final GuiGraphics g;
        private final int color;
//? if >=26.4 {
/*        Quads(GuiGraphics g, int color) {
            this.g = g;
            this.color = color;
        }

        void add(float x0, float y0, float x1, float y1) {
            if (x1 <= x0 || y1 <= y0) return;
            g.pose().pushMatrix();
            g.pose().translate(x0, y0);
            g.pose().scale(x1 - x0, y1 - y0);
            g.fill(0, 0, 1, 1, color);
            g.pose().popMatrix();
        }

        void done() {
            g.nextStratum();
        }
*///?} else {
        private final org.joml.Matrix4f m;
        private final com.mojang.blaze3d.vertex.VertexConsumer vc;

        Quads(GuiGraphics g, int color) {
            this.g = g;
            this.color = color;
            this.m = g.pose().last().pose();
            this.vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        }

        void add(float x0, float y0, float x1, float y1) {
            if (x1 <= x0 || y1 <= y0) return;
            vc.addVertex(m, x0, y0, 0).setColor(color);
            vc.addVertex(m, x0, y1, 0).setColor(color);
            vc.addVertex(m, x1, y1, 0).setColor(color);
            vc.addVertex(m, x1, y0, 0).setColor(color);
        }

        void done() {
            g.flush(); // gleich zeichnen, damit die Reihenfolge mit anderen Bildern stimmt
        }
//?}
    }

    /**
     * Knopf mit Text in der Mitte. Ob er angeklickt wurde, prueft man in mouseClicked
     * mit {@link #inside(double, double, int, int, int, int)} und denselben Werten.
     */
    public static void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, boolean hovered) {
        roundedRect(g, x, y, x + w, y + h, Math.min(6, h / 2), hovered ? brighter(color) : color);
        Font font = font();
        int textColor = isLight(color) ? TEXT : WHITE;
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2 + 1, textColor, false);
    }

    /** Breite und Hoehe von {@link #toggle}. */
    public static final int TOGGLE_W = 20, TOGGLE_H = 12;

    /** Schalter im iOS-Stil mit der linken oberen Ecke bei (x, y): gruen = an. */
    public static void toggle(GuiGraphics g, int x, int y, boolean on) {
        roundedRect(g, x, y, x + TOGGLE_W, y + TOGGLE_H, 6, on ? GREEN : SEPARATOR);
        circle(g, on ? x + 14 : x + 6, y + 6, 5, WHITE);
    }

    /**
     * Vergroesserung fuer {@code g.pose().scale} so runden, dass jeder Schrift- oder Item-Pixel ganze
     * Bildpunkte gross ist (sonst werden die Pixel ungleich breit).
     */
    public static float snapScale(float scale) {
        return dev.blockphone.client.PhoneHd.snapScale(scale);
    }

    /** Position fuer {@code g.pose().translate} auf ganze Bildpunkte runden. */
    public static float snap(float v) {
        return dev.blockphone.client.PhoneHd.snap(v);
    }

    /** Listenzeile mit Hintergrund (heller, wenn die Maus darueber ist) und Trennlinie unten. */
    public static void row(GuiGraphics g, int x0, int y, int x1, int h, boolean hovered) {
        g.fill(x0, y, x1, y + h, hovered ? HOVER : WHITE);
        g.fill(x0 + 6, y + h - 1, x1, y + h, SEPARATOR);
    }

    /** Text mit automatischem Zeilenumbruch. Gibt die Hoehe in Pixeln zurueck. */
    public static int text(GuiGraphics g, Component text, int x, int y, int width, int color) {
        Font font = font();
        List<FormattedCharSequence> lines = font.split(text, Math.max(10, width));
        int ty = y;
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, x, ty, color, false);
            ty += 10;
        }
        return ty - y;
    }

    /** Text, der hoechstens width breit ist (sonst mit ... gekuerzt). */
    public static String fit(String text, int width) {
        Font font = font();
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    /**
     * Untergrund eines App-Symbols im einfachen Minecraft-Stil: flaches Quadrat mit 1-Pixel-abgeschnittenen
     * Ecken, ohne Schattierung. Alle eingebauten Symbole nutzen das, damit sie einheitlich aussehen.
     */
    public static void iconTile(GuiGraphics g, int x, int y, int size, int color) {
        if (size <= 0) return;
        int cut = size >= 6 ? Math.max(1, Math.round(size / 14f)) : 0;
        if (cut == 0) {
            g.fill(x, y, x + size, y + size, color);
            return;
        }
        g.fill(x + cut, y, x + size - cut, y + cut, color);
        g.fill(x, y + cut, x + size, y + size - cut, color);
        g.fill(x + cut, y + size - cut, x + size - cut, y + size, color);
    }

    /**
     * Zeichnet ein quadratisches Pixel-Bild (z. B. 14 x 14 Zeichen) ohne Schattierung.
     * {@code colors} liefert zu jedem Zeichen die ARGB-Farbe (0 = durchsichtig).
     */
    public static void pixelGrid(GuiGraphics g, int x, int y, int pixelSize, String[] rows,
                                 IntUnaryOperator colors) {
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int py = y + r * pixelSize;
            int c = 0;
            while (c < row.length()) {
                int color = colors.applyAsInt(row.charAt(c));
                if (color == 0) {
                    c++;
                    continue;
                }
                int end = c + 1;
                while (end < row.length() && colors.applyAsInt(row.charAt(end)) == color) end++;
                g.fill(x + c * pixelSize, py, x + end * pixelSize, py + pixelSize, color);
                c = end;
            }
        }
    }

    /** Dunklere Farbe, factor 0..1 (1 = gleich). */
    public static int darker(int color, float factor) {
        int a = color >>> 24;
        int r = Math.round(((color >> 16) & 0xFF) * factor);
        int gr = Math.round(((color >> 8) & 0xFF) * factor);
        int b = Math.round((color & 0xFF) * factor);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    /** Etwas hellere Farbe (fuer den Zustand "Maus darueber"). */
    public static int brighter(int color) {
        int a = color >>> 24, r = (color >> 16) & 0xFF, gr = (color >> 8) & 0xFF, b = color & 0xFF;
        r = Math.min(255, r + (255 - r) / 5);
        gr = Math.min(255, gr + (255 - gr) / 5);
        b = Math.min(255, b + (255 - b) / 5);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    /** true bei hellen Farben (dann dunkle Schrift darauf). */
    public static boolean isLight(int color) {
        int r = (color >> 16) & 0xFF, gr = (color >> 8) & 0xFF, b = color & 0xFF;
        return r * 299 + gr * 587 + b * 114 > 160_000;
    }
}
