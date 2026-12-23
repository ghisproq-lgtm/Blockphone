package dev.blockphone.client.games;

//? if <26.4 {
import com.mojang.blaze3d.systems.RenderSystem;
//?}
//? if <26.4 {
import com.mojang.blaze3d.vertex.BufferBuilder;
//?}
//? if <26.4 {
import com.mojang.blaze3d.vertex.BufferUploader;
//?}
//? if <26.4 {
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
//?}
//? if <26.4 {
import com.mojang.blaze3d.vertex.MeshData;
//?}
//? if <26.4 {
import com.mojang.blaze3d.vertex.Tesselator;
//?}
//? if <26.4 {
import com.mojang.blaze3d.vertex.VertexConsumer;
//?}
//? if <26.4 {
import com.mojang.blaze3d.vertex.VertexFormat;
//?}
import dev.blockphone.api.client.PhoneUi;
import dev.blockphone.client.PhoneHd;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
//? if <26.4 {
import net.minecraft.client.renderer.GameRenderer;
//?}
//? if <26.4 {
import net.minecraft.client.renderer.RenderType;
//?}
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
//? if <26.4 {
import org.joml.Matrix4f;
//?}

/**
 * Zeichen-Helfer fuer die Spiele im Minecraft-Stil: Block-Texturen aus dem Spiel (pixelgenau, ein
 * Textur-Pixel = ein Handy-Pixel), Pixel-Bilder, Minecraft-Knoepfe und Inventar-Flaechen.
 */
final class GameGfx {
    private GameGfx() {}

    static final ResourceLocation ATLAS = TextureAtlas.LOCATION_BLOCKS;

    // Farben wie in Minecraft-Menues
    static final int PANEL = 0xFFC6C6C6;
    static final int PANEL_LIGHT = 0xFFFFFFFF;
    static final int PANEL_DARK = 0xFF555555;
    static final int SLOT = 0xFF8B8B8B;
    static final int SLOT_DARK = 0xFF373737;
    static final int LABEL = 0xFF3F3F3F;
    static final int GOLD = 0xFFFFD83D;
    static final int BG = 0xFF17171B;

    /** Block-Textur, z. B. "diamond_block". */
    static TextureAtlasSprite block(String name) {
//? if >=26.4 {
/*        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS)
                .getSprite(ResourceLocation.withDefaultNamespace("block/" + name));
*///?} else {
        return Minecraft.getInstance().getTextureAtlas(ATLAS).apply(ResourceLocation.withDefaultNamespace("block/" + name));
//?}
    }

    // ------------------------------------------------------------ Texturen

    /**
     * Sammelt Texturstuecke aus dem Block-Atlas und zeichnet sie in einem Rutsch.
     * Ein Feld der Groesse n zeigt n x n Textur-Pixel (aus der Mitte der Block-Textur), damit
     * jeder Textur-Pixel genau ein Handy-Pixel gross ist: scharf wie in Minecraft.
     */
    static final class Tiles {
        private final GuiGraphics g;
//? if >=26.4 {
/*        private final int atlasWidth, atlasHeight;

        Tiles(GuiGraphics g) {
            this.g = g;
            var texture = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS)
                    .getTexture().texture();
            atlasWidth = texture.getWidth(0);
            atlasHeight = texture.getHeight(0);
        }
*///?} else {
        private final Matrix4f m;
        private final BufferBuilder bb;
        private boolean any;

        Tiles(GuiGraphics g) {
            this.g = g;
            this.m = g.pose().last().pose();
            this.bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        }
//?}

        /** Quadrat bei (x, y) mit Kantenlaenge size, Mitte der Textur. */
        Tiles cell(TextureAtlasSprite s, int x, int y, int size, int color) {
            int n = Math.min(16, size);
            int off = (16 - n) / 2;
            return part(s, x, y, size, size, off, off, n, n, color);
        }

        /** Rechteck mit einem Ausschnitt (u, v, uw, vh in Textur-Pixeln 0..16). */
        Tiles part(TextureAtlasSprite s, int x, int y, int w, int h, int u, int v, int uw, int vh, int color) {
            float u0 = s.getU(u / 16f), u1 = s.getU((u + uw) / 16f);
            float v0 = s.getV(v / 16f), v1 = s.getV((v + vh) / 16f);
//? if >=26.4 {
/*            g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, ATLAS, x, y, u0 * atlasWidth, v0 * atlasHeight,
                    w, h, Math.round((u1 - u0) * atlasWidth), Math.round((v1 - v0) * atlasHeight),
                    atlasWidth, atlasHeight, color);
*///?} else {
            bb.addVertex(m, x, y, 0).setUv(u0, v0).setColor(color);
            bb.addVertex(m, x, y + h, 0).setUv(u0, v1).setColor(color);
            bb.addVertex(m, x + w, y + h, 0).setUv(u1, v1).setColor(color);
            bb.addVertex(m, x + w, y, 0).setUv(u1, v0).setColor(color);
            any = true;
//?}
            return this;
        }

        /** Flaeche mit der Textur fuellen, ein Textur-Pixel = ein Handy-Pixel (wiederholt). */
        Tiles fill(TextureAtlasSprite s, int x0, int y0, int x1, int y1, int color) {
            for (int y = y0; y < y1; y += 16) {
                for (int x = x0; x < x1; x += 16) {
                    int w = Math.min(16, x1 - x), h = Math.min(16, y1 - y);
                    part(s, x, y, w, h, 0, 0, w, h, color);
                }
            }
            return this;
        }

        void draw() {
//? if >=26.4 {
/*            g.nextStratum();
*///?} else {
            MeshData mesh = bb.build();
            if (mesh == null) return;
            g.flush(); // erst alles davor zeichnen, damit die Reihenfolge stimmt
            RenderSystem.setShaderTexture(0, ATLAS);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.enableBlend();
            BufferUploader.drawWithShader(mesh);
//?}
        }
    }

    // ------------------------------------------------------------ Flaechen in einem Rutsch

    /** Viele einfarbige Rechtecke in einem Rutsch. */
    static final class Rects {
        private final GuiGraphics g;
//? if >=26.4 {
/*        Rects(GuiGraphics g) {
            this.g = g;
        }

        Rects rect(int x0, int y0, int x1, int y1, int color) {
            if (x1 > x0 && y1 > y0 && (color >>> 24) != 0) g.fill(x0, y0, x1, y1, color);
            return this;
        }
*///?} else {
        private final Matrix4f m;
        private final VertexConsumer vc;

        Rects(GuiGraphics g) {
            this.g = g;
            this.m = g.pose().last().pose();
            this.vc = g.bufferSource().getBuffer(RenderType.gui());
        }

        Rects rect(int x0, int y0, int x1, int y1, int color) {
            if (x1 <= x0 || y1 <= y0 || (color >>> 24) == 0) return this;
            vc.addVertex(m, x0, y0, 0).setColor(color);
            vc.addVertex(m, x0, y1, 0).setColor(color);
            vc.addVertex(m, x1, y1, 0).setColor(color);
            vc.addVertex(m, x1, y0, 0).setColor(color);
            return this;
        }
//?}

        /** Hell oben/links, dunkel unten/rechts: sieht aus wie ein Block. */
        Rects bevel(int x, int y, int size, int light, int dark) {
            rect(x, y, x + size, y + 1, light);
            rect(x, y + 1, x + 1, y + size, light);
            rect(x + 1, y + size - 1, x + size, y + size, dark);
            rect(x + size - 1, y + 1, x + size, y + size - 1, dark);
            return this;
        }

        void draw() {
            g.flush();
        }
    }

    /**
     * Kleines Pixel-Bild aus Buchstaben (ein Buchstabe = ein Pixel, '.' = durchsichtig).
     * pal: abwechselnd Buchstabe und Farbe, z. B. "R", 0xFFFF0000.
     */
    static void pixels(Rects r, String[] rows, int x, int y, int px, Object... pal) {
        for (int j = 0; j < rows.length; j++) {
            String row = rows[j];
            for (int i = 0; i < row.length(); i++) {
                char c = row.charAt(i);
                if (c == '.') continue;
                int color = 0;
                for (int k = 0; k < pal.length; k += 2) {
                    if (((String) pal[k]).charAt(0) == c) {
                        color = (Integer) pal[k + 1];
                        break;
                    }
                }
                r.rect(x + i * px, y + j * px, x + (i + 1) * px, y + (j + 1) * px, color);
            }
        }
    }

    // ------------------------------------------------------------ Minecraft-Menues

    /** Flaeche wie ein Minecraft-Inventar: grau, hell oben links, dunkel unten rechts, Treppen-Ecken. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        PhoneUi.roundedRect(g, x, y, x + w, y + h, 4, 0xFF000000);
        PhoneUi.roundedRect(g, x + 1, y + 1, x + w - 2, y + h - 2, 3, PANEL_LIGHT);
        PhoneUi.roundedRect(g, x + 2, y + 2, x + w - 1, y + h - 1, 3, PANEL_DARK);
        PhoneUi.roundedRect(g, x + 2, y + 2, x + w - 2, y + h - 2, 2, PANEL);
    }

    /** Vertiefte Flaeche wie ein Inventar-Platz. */
    static void slot(Rects r, int x, int y, int w, int h) {
        r.rect(x, y, x + w, y + h, SLOT);
        r.rect(x, y, x + w - 1, y + 1, SLOT_DARK);
        r.rect(x, y + 1, x + 1, y + h - 1, SLOT_DARK);
        r.rect(x + 1, y + h - 1, x + w, y + h, PANEL_LIGHT);
        r.rect(x + w - 1, y + 1, x + w, y + h - 1, PANEL_LIGHT);
    }

    private static final ResourceLocation BUTTON = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HOVER = ResourceLocation.withDefaultNamespace("widget/button_highlighted");
    private static final ResourceLocation BUTTON_OFF = ResourceLocation.withDefaultNamespace("widget/button_disabled");

    /** Echter Minecraft-Knopf (Stein-Grafik aus dem Spiel). */
    static void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean hovered, boolean enabled) {
//? if >=26.4 {
/*        g.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, !enabled ? BUTTON_OFF : hovered ? BUTTON_HOVER : BUTTON, x, y, w, h);
*///?} else {
        g.blitSprite(!enabled ? BUTTON_OFF : hovered ? BUTTON_HOVER : BUTTON, x, y, w, h);
//?}
        Font font = Minecraft.getInstance().font;
        int color = !enabled ? 0xFFA0A0A0 : hovered ? 0xFFFFFFA0 : 0xFFFFFFFF;
        g.drawString(font, label, x + (w - font.width(label) + 1) / 2, y + (h - 8) / 2 + 1, color, true);
    }

    // ------------------------------------------------------------ Schrift

    /** Kleine Schrift (etwa 2/3), auf ganze Bildpunkte gerundet, damit sie scharf bleibt. */
    static float smallScale() {
        return PhoneHd.active() ? PhoneHd.snapScaleDown(0.7f) : 0.66f;
    }

    static int smallWidth(String s) {
        return Math.round(Minecraft.getInstance().font.width(s) * smallScale());
    }

    static void small(GuiGraphics g, String s, int x, int y, int color, boolean shadow) {
        float sc = smallScale();
        g.pose().pushPose();
//? if >=26.4 {
/*        g.pose().translate(PhoneHd.snap(x), PhoneHd.snap(y));
*///?} else {
        g.pose().translate(PhoneHd.snap(x), PhoneHd.snap(y), 0);
//?}
        g.pose().scale(sc, sc, 1f);
        g.drawString(Minecraft.getInstance().font, s, 0, 0, color, shadow);
        g.pose().popPose();
    }

    static void smallCentered(GuiGraphics g, String s, int cx, int y, int color, boolean shadow) {
        small(g, s, cx - smallWidth(s) / 2, y, color, shadow);
    }

    static void smallRight(GuiGraphics g, String s, int right, int y, int color, boolean shadow) {
        small(g, s, right - smallWidth(s), y, color, shadow);
    }

    /** Text in einer Breite, mit Zeilenumbruch, klein. Gibt die Hoehe zurueck. */
    static int smallWrapped(GuiGraphics g, String s, int x, int y, int width, int color, boolean shadow) {
        float sc = smallScale();
        Font font = Minecraft.getInstance().font;
        var lines = font.split(net.minecraft.network.chat.Component.literal(s), Math.max(10, Math.round(width / sc)));
        int lineH = Math.max(6, Math.round(9 * sc));
        int ty = y;
        for (var l : lines) {
            g.pose().pushPose();
//? if >=26.4 {
/*            g.pose().translate(PhoneHd.snap(x), PhoneHd.snap(ty));
*///?} else {
            g.pose().translate(PhoneHd.snap(x), PhoneHd.snap(ty), 0);
//?}
            g.pose().scale(sc, sc, 1f);
            g.drawString(font, l, 0, 0, color, shadow);
            g.pose().popPose();
            ty += lineH;
        }
        return ty - y;
    }
}
