package dev.blockphone.api.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import java.util.function.IntUnaryOperator;

/**
 * Symbol einer App auf dem Startbildschirm. Es wird als Quadrat gezeichnet
 * (normal 28 x 28 Pixel, aber immer mit der uebergebenen Groesse rechnen).
 *
 * <p>Fertige Varianten:
 * <ul>
 *   <li>{@link #item(ItemLike, int)}: ein Minecraft-Item auf farbigem Grund (am einfachsten)</li>
 *   <li>{@link #letters(String, int)}: ein oder zwei Buchstaben auf farbigem Grund</li>
 *   <li>{@link #texture(ResourceLocation, int)}: ein eigenes Bild aus dem Mod</li>
 * </ul>
 * Oder selbst zeichnen: {@code (g, x, y, size, hovered) -> { ... }}
 */
@FunctionalInterface
public interface PhoneIcon {
    /** Zeichnet das Symbol mit der linken oberen Ecke bei (x, y). */
    void draw(GuiGraphics g, int x, int y, int size, boolean hovered);

    /** Hauptfarbe des Symbols (fuer die kleine Mitteilung auf dem Sperrbildschirm). */
    default int color() {
        return PhoneUi.GREY;
    }

    /** Ein Item, z. B. {@code PhoneIcon.item(Items.DIAMOND, PhoneUi.BLUE)}. */
    static PhoneIcon item(ItemLike item, int background) {
        return item(new ItemStack(item), background);
    }

    static PhoneIcon item(ItemStack stack, int background) {
        ItemStack copy = stack.copy();
        return new Colored(background, (g, x, y, size, hovered) -> {
            PhoneUi.iconTile(g, x, y, size, hovered ? PhoneUi.brighter(background) : background);
            // scharfer Bildschirm: jeder Item-Pixel ganze Bildpunkte gross, kantig wie in Minecraft
            float s = dev.blockphone.client.PhoneHd.snapScale(size * 0.7f / 16f);
            g.pose().pushPose();
//? if >=26.4 {
/*            g.pose().translate(dev.blockphone.client.PhoneHd.snap(x + (size - 16 * s) / 2f),
                    dev.blockphone.client.PhoneHd.snap(y + (size - 16 * s) / 2f));
*///?} else {
            g.pose().translate(dev.blockphone.client.PhoneHd.snap(x + (size - 16 * s) / 2f),
                    dev.blockphone.client.PhoneHd.snap(y + (size - 16 * s) / 2f), 0);
//?}
//? if >=26.4 {
/*            g.pose().scale(s, s);
*///?} else {
            g.pose().scale(s, s, 1f);
//?}
            g.renderItem(copy, 0, 0);
            g.pose().popPose();
        });
    }

    /** Ein oder zwei Buchstaben, z. B. {@code PhoneIcon.letters("N", PhoneUi.ORANGE)}. */
    static PhoneIcon letters(String text, int background) {
        return new Colored(background, (g, x, y, size, hovered) -> {
            PhoneUi.iconTile(g, x, y, size, hovered ? PhoneUi.brighter(background) : background);
            Font font = Minecraft.getInstance().font;
            float s = dev.blockphone.client.PhoneHd.snapScale(size / 16f);
            int color = PhoneUi.isLight(background) ? PhoneUi.TEXT : PhoneUi.WHITE;
            g.pose().pushPose();
//? if >=26.4 {
/*            g.pose().translate(dev.blockphone.client.PhoneHd.snap(x + size / 2f - (font.width(text) / 2) * s),
                    dev.blockphone.client.PhoneHd.snap(y + size / 2f - 3.5f * s));
*///?} else {
            g.pose().translate(dev.blockphone.client.PhoneHd.snap(x + size / 2f - (font.width(text) / 2) * s),
                    dev.blockphone.client.PhoneHd.snap(y + size / 2f - 3.5f * s), 0);
//?}
//? if >=26.4 {
/*            g.pose().scale(s, s);
*///?} else {
            g.pose().scale(s, s, 1f);
//?}
            g.drawString(font, text, 0, 0, color, false);
            g.pose().popPose();
        });
    }

    /**
     * Eigenes quadratisches Bild, z. B. {@code assets/meinaddon/textures/gui/app.png} mit 32 x 32 Pixeln:
     * {@code PhoneIcon.texture(ResourceLocation.fromNamespaceAndPath("meinaddon", "textures/gui/app.png"), 32)}.
     * Durchsichtige Ecken sind erlaubt.
     */
    static PhoneIcon texture(ResourceLocation texture, int textureSize) {
        return (g, x, y, size, hovered) -> {
//? if <26.4 {
            RenderSystem.enableBlend();
//?}
//? if <26.4 {
            RenderSystem.defaultBlendFunc();
//?}
            dev.blockphone.client.PhoneTextures.blit(g, texture, x, y, size, size, 0f, 0f, textureSize, textureSize, textureSize, textureSize);
//? if <26.4 {
            RenderSystem.disableBlend();
//?}
            if (hovered) PhoneUi.roundedRect(g, x, y, x + size, y + size, size / 5, 0x30FFFFFF);
        };
    }

    /**
     * Flaches Pixel-Symbol (z. B. 14 x 14 Zeichen) im Minecraft-Stil auf farbigem Grund, ohne Schattierung.
     */
    static PhoneIcon pixelArt(int background, String[] rows, IntUnaryOperator colors) {
        return pixelArt(background, PhoneUi.brighter(background), background, rows, colors);
    }

    /** Wie {@link #pixelArt(int, String[], IntUnaryOperator)}, mit eigener Hover- und Mitteilungsfarbe. */
    static PhoneIcon pixelArt(int background, int hoverBackground, int badgeColor, String[] rows, IntUnaryOperator colors) {
        int cell = Math.max(1, 28 / rows.length);
        return new Colored(badgeColor, (g, x, y, size, hovered) -> {
            g.pose().pushPose();
//? if >=26.4 {
/*            g.pose().translate(x, y);
*///?} else {
            g.pose().translate(x, y, 0);
//?}
            if (size != 28) {
                float s = dev.blockphone.client.PhoneHd.snapScale(size / 28f);
//? if >=26.4 {
/*                g.pose().scale(s, s);
*///?} else {
                g.pose().scale(s, s, 1f);
//?}
            }
            PhoneUi.iconTile(g, 0, 0, 28, hovered ? hoverBackground : background);
            PhoneUi.pixelGrid(g, 0, 0, cell, rows, colors);
            g.pose().popPose();
        });
    }

    /** Symbol mit eigener Hauptfarbe (fuer selbst gezeichnete Symbole). */
    static PhoneIcon withColor(int color, PhoneIcon icon) {
        return new Colored(color, icon);
    }

    record Colored(int color, PhoneIcon icon) implements PhoneIcon {
        @Override
        public void draw(GuiGraphics g, int x, int y, int size, boolean hovered) {
            icon.draw(g, x, y, size, hovered);
        }
    }
}
