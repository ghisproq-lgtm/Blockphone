package dev.mchandy.client.maps;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import dev.mchandy.api.client.MapMarker;
import dev.mchandy.api.client.MapMarkers;
import dev.mchandy.api.client.PhoneIcon;
import dev.mchandy.api.client.PhoneUi;
import dev.mchandy.client.MCHandyClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Zusammenspiel mit Xaero's Minimap / World Map (optional, nur wenn installiert):
 * <ul>
 *   <li>eigene Markierungen der Handy-Karte erscheinen in Xaero (Minimap und Weltkarte),</li>
 *   <li>Xaeros Wegpunkte erscheinen auf der Handy-Karte,</li>
 *   <li>Handy-Tasten, die mit Xaero doppelt belegt sind, bekommen einmalig eine freie Taste.</li>
 * </ul>
 * Geht dabei etwas schief (z. B. andere Xaero-Version), wird nur der Abgleich abgeschaltet.
 */
public final class XaeroSync {
    private static final Logger LOG = LogUtils.getLogger();
    static final boolean MINIMAP = ModList.get() != null && ModList.get().isLoaded("xaerominimap");
    private static final ResourceLocation PROVIDER = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "xaero");

    private static boolean broken, registered, keysChecked;
    private static int ticks;
    private static int lastSession;
    private static int lastHash;
    private static ResourceKey<Level> lastDim;
    private static List<XaeroAccess.XWaypoint> fromXaero = List.of();

    private XaeroSync() {}

    /** Schalter in der Einstellungen-App (gespeichert in config/mchandy/settings.json). */
    static final String SETTING = "xaero_sync";
    private static boolean pushed;

    static boolean active() {
        return MINIMAP && !broken && enabled();
    }

    static boolean enabled() {
        return dev.mchandy.client.PhoneSettings.getBool(SETTING, true);
    }

    static void setEnabled(boolean on) {
        dev.mchandy.client.PhoneSettings.setBool(SETTING, on);
    }

    /** Jeden Client-Tick. */
    static void tick(Minecraft mc) {
        if (!MINIMAP) return;
        if (!keysChecked && mc.getOverlay() == null) {
            keysChecked = true;
            fixKeyConflicts(mc);
        }
        if (broken) return;
        if (!registered) {
            registered = true;
            MapMarkers.register(PROVIDER, XaeroSync::provide);
        }
        if (mc.level == null || mc.player == null) {
            lastSession = 0;
            fromXaero = List.of();
            return;
        }
        if (++ticks % 20 != 0) return; // einmal pro Sekunde reicht
        if (!enabled()) {
            // ausgeschaltet: unsere Punkte aus Xaero wieder herausnehmen, nichts mehr lesen
            fromXaero = List.of();
            if (pushed) {
                try {
                    XaeroAccess.clearMarkers();
                } catch (Throwable t) {
                    fail(t);
                }
                pushed = false;
                lastSession = 0;
                lastHash = 0;
                lastDim = null;
            }
            return;
        }
        try {
            ResourceKey<Level> dim = mc.level.dimension();
            fromXaero = XaeroAccess.readWaypoints(dim);
            int session = XaeroAccess.sessionId();
            List<Waypoints.Waypoint> mine = new ArrayList<>();
            for (Waypoints.Waypoint w : Waypoints.all()) {
                if (w.in(dim) && !alreadyInXaero(w)) mine.add(w);
            }
            int hash = hash(mine);
            if (session != 0 && (session != lastSession || dim != lastDim || hash != lastHash)) {
                XaeroAccess.pushMarkers(mine);
                pushed = true;
                lastSession = session;
                lastDim = dim;
                lastHash = hash;
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    /** Gleicher Name und gleiche Stelle wie ein Xaero-Wegpunkt (z. B. mit "Merken" uebernommen): nicht doppelt zeigen. */
    private static boolean alreadyInXaero(Waypoints.Waypoint w) {
        for (XaeroAccess.XWaypoint x : fromXaero) {
            if (x.x() == w.x && x.z() == w.z && x.name().equalsIgnoreCase(w.name)) return true;
        }
        return false;
    }

    private static int hash(List<Waypoints.Waypoint> list) {
        int h = 1;
        for (Waypoints.Waypoint w : list) h = 31 * h + Objects.hash(w.name, w.x, w.y, w.z, w.color);
        return h;
    }

    /** Xaeros Wegpunkte als Punkte auf der Handy-Karte (Quadrat mit Anfangsbuchstaben wie in Xaero). */
    private static void provide(java.util.function.Consumer<MapMarker> out) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (XaeroAccess.XWaypoint w : fromXaero) {
            int color = 0xFF000000 | w.rgb();
            out.accept(MapMarker.point(w.x() + 0.5, w.z() + 0.5, Component.literal(w.name()), color)
                    .withIcon(initialsIcon(w.initials(), color))
                    .in(mc.level.dimension()));
        }
    }

    private static PhoneIcon initialsIcon(String initials, int color) {
        String text = initials == null || initials.isEmpty() ? "?" : initials.substring(0, Math.min(1, initials.length()));
        return (g, x, y, size, hovered) -> {
            g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF000000);
            g.fill(x, y, x + size, y + size, color);
            var font = Minecraft.getInstance().font;
            int tc = PhoneUi.isLight(color) ? PhoneUi.TEXT : PhoneUi.WHITE;
            g.drawString(font, text, x + (size - font.width(text)) / 2 + 1, y + (size - 8) / 2 + 1, tc, false);
        };
    }

    /** Beim Verlassen der Welt. */
    static void reset() {
        fromXaero = List.of();
        pushed = false;
        lastSession = 0;
        lastHash = 0;
        lastDim = null;
    }

    private static void fail(Throwable t) {
        broken = true;
        fromXaero = List.of();
        LOG.warn("MC-Handy: Abgleich mit Xaero's Minimap abgeschaltet (andere Version?)", t);
    }

    // ------------------------------------------------------------ Tasten

    /** Freie Tasten, die wir statt einer doppelt belegten nehmen (in dieser Reihenfolge). */
    private static final int[] SPARE = {GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_K, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_G,
            GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_O, GLFW.GLFW_KEY_I, GLFW.GLFW_KEY_SEMICOLON};

    /**
     * Ist eine Handy-Taste noch auf ihrem Standard und belegt Xaero dieselbe Taste, bekommt das Handy
     * einmalig eine freie Taste (sonst wuerde z. B. Y beim Klingeln auch ein Xaero-Menue oeffnen).
     * Wer die Taste danach selbst zurueckstellt, wird nicht mehr umgestellt.
     */
    private static void fixKeyConflicts(Minecraft mc) {
        Path marker = mc.gameDirectory.toPath().resolve("config/mchandy/xaero-tasten-geprueft");
        if (Files.exists(marker)) return;
        List<String> changed = new ArrayList<>();
        try {
            KeyMapping[] all = mc.options.keyMappings;
            for (KeyMapping mine : new KeyMapping[]{MCHandyClient.OPEN_PHONE, MCHandyClient.ACCEPT,
                    MCHandyClient.DECLINE, MCHandyClient.SWITCH_CAMERA}) {
                if (!mine.isDefault() || mine.isUnbound()) continue;
                KeyMapping clash = null;
                for (KeyMapping other : all) {
                    if (other != mine && isXaero(other) && other.getKey().equals(mine.getKey())
                            && other.getKeyModifier() == mine.getKeyModifier()) {
                        clash = other;
                        break;
                    }
                }
                if (clash == null) continue;
                InputConstants.Key free = freeKey(all);
                if (free == null) continue;
                String before = mine.getTranslatedKeyMessage().getString();
                mine.setKey(free);
                changed.add(Component.translatable(mine.getName()).getString() + ": " + before + " -> "
                        + free.getDisplayName().getString());
                LOG.info("MC-Handy: Taste {} war doppelt mit {} belegt, jetzt {}", mine.getName(), clash.getName(), free.getName());
            }
            if (!changed.isEmpty()) {
                KeyMapping.resetMapping();
                mc.options.save();
                SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                        Component.translatable("toast.mchandy.xaero_keys"), Component.literal(String.join(", ", changed)));
            }
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, "Handy-Tasten wurden auf Doppelbelegung mit Xaero geprueft.\n"
                    + String.join("\n", changed) + "\n");
        } catch (Throwable t) {
            LOG.warn("MC-Handy: Tasten-Pruefung mit Xaero ging nicht", t);
        }
    }

    private static boolean isXaero(KeyMapping k) {
        String s = (k.getName() + " " + k.getCategory()).toLowerCase(Locale.ROOT);
        return s.contains("xaero");
    }

    private static InputConstants.Key freeKey(KeyMapping[] all) {
        for (int code : SPARE) {
            InputConstants.Key key = InputConstants.Type.KEYSYM.getOrCreate(code);
            boolean used = false;
            for (KeyMapping k : all) {
                if (k.getKey().equals(key)) {
                    used = true;
                    break;
                }
            }
            if (!used) return key;
        }
        return null;
    }

    /** Fuer den Test. */
    static void debugAddXaeroWaypoint(String name, int x, int y, int z) {
        if (!active()) return;
        try {
            XaeroAccess.debugAddXaeroWaypoint(name, x, y, z);
        } catch (Throwable t) {
            fail(t);
        }
    }

    /** Fuer den Test: alle Tasten ins Log schreiben (Name, Taste, Kategorie). */
    static void logKeys(Minecraft mc) {
        for (KeyMapping k : mc.options.keyMappings) {
            LOG.info("MAPSTEST-KEY {} = {} [{}]{}", k.getName(), k.getKey().getName(), k.getCategory(),
                    k.isDefault() ? "" : " (geaendert, Standard " + k.getDefaultKey().getName() + ")");
        }
    }
}
