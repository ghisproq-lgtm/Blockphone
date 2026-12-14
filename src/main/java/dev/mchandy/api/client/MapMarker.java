package dev.mchandy.api.client;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Ein Punkt auf der Karte der Maps-App, den ein anderer Teil des Handys oder ein Zusatzmod
 * dazulegt (siehe {@link MapMarkers}).
 *
 * <pre>{@code
 * MapMarker.point(100, -40, Component.literal("Basis"), PhoneUi.ORANGE)
 * MapMarker.player(uuid, Component.literal("Steve"), x, z).in(Level.NETHER)
 * }</pre>
 *
 * @param x          Blockkoordinate X
 * @param z          Blockkoordinate Z
 * @param name       wird angezeigt, wenn man mit der Maus darauf zeigt oder es antippt
 * @param color      Farbe des Punkts (und Rand um den Kopf), z. B. {@link PhoneUi#BLUE}
 * @param playerHead wenn gesetzt: statt eines Punkts der Skin-Kopf dieses Spielers
 * @param icon       wenn gesetzt: eigenes kleines Symbol (wird etwa 10 x 10 Pixel gross gezeichnet)
 * @param dimension  nur in dieser Dimension zeigen; null = in jeder
 */
public record MapMarker(double x, double z, Component name, int color,
                        @Nullable UUID playerHead, @Nullable PhoneIcon icon,
                        @Nullable ResourceKey<Level> dimension) {

    /** Einfacher farbiger Punkt. */
    public static MapMarker point(double x, double z, Component name, int color) {
        return new MapMarker(x, z, name, color, null, null, null);
    }

    /** Skin-Kopf eines Spielers (z. B. fuer geteilte Standorte). */
    public static MapMarker player(UUID player, Component name, double x, double z) {
        return new MapMarker(x, z, name, PhoneUi.WHITE, player, null, null);
    }

    /** Derselbe Punkt, aber nur in dieser Dimension. */
    public MapMarker in(@Nullable ResourceKey<Level> dimension) {
        return new MapMarker(x, z, name, color, playerHead, icon, dimension);
    }

    /** Derselbe Punkt mit eigenem Symbol. */
    public MapMarker withIcon(@Nullable PhoneIcon icon) {
        return new MapMarker(x, z, name, color, playerHead, icon, dimension);
    }

    /** Derselbe Punkt mit anderer Farbe. */
    public MapMarker withColor(int color) {
        return new MapMarker(x, z, name, color, playerHead, icon, dimension);
    }
}
