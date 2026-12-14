package dev.mchandy.client.maps;

import dev.mchandy.MCHandy;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

import java.util.ArrayList;
import java.util.List;

/**
 * Die einzige Klasse, die Xaero's Minimap direkt benutzt. Wird nur geladen, wenn Xaero installiert ist
 * (siehe {@link XaeroSync}). Benutzt nur, was Xaero fuer andere Mods anbietet:
 * die "Custom Waypoints" ({@code MinimapWorldManager.getCustomWaypoints(id)}) fuer unsere Markierungen
 * und das Lesen der Wegpunkte der aktuellen Welt. Nichts davon wird in Xaeros Dateien geschrieben.
 */
final class XaeroAccess {
    static final ResourceLocation ORIGIN = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "phone_markers");

    private XaeroAccess() {}

    /** Ein Wegpunkt aus Xaero, so wie das Handy ihn braucht. */
    record XWaypoint(String name, String initials, int x, int y, int z, int rgb) {}

    private static MinimapSession session() {
        return BuiltInHudModules.MINIMAP.getCurrentSession();
    }

    /** Identitaet der Xaero-Sitzung (neue Sitzung = alles neu eintragen), 0 = keine. */
    static int sessionId() {
        MinimapSession s = session();
        return s == null ? 0 : System.identityHashCode(s);
    }

    /** Wegpunkte des gerade gewaehlten Sets in der aktuellen Dimension (ohne Todespunkte, ausgeblendete, fremde). */
    static List<XWaypoint> readWaypoints(ResourceKey<Level> dim) {
        List<XWaypoint> out = new ArrayList<>();
        MinimapSession s = session();
        if (s == null || s.getWorldManager() == null) return out;
        MinimapWorld world = s.getWorldManager().getCurrentWorld();
        if (world == null) return out;
        if (world.getDimId() != null && world.getDimId() != dim) return out;
        WaypointSet set = world.getCurrentWaypointSet();
        if (set == null) return out;
        for (Waypoint w : set.getWaypoints()) {
            if (w == null || w.isDisabled() || w.isTemporary() || w.isThirdParty()) continue;
            if (w.getPurpose() != null && w.getPurpose().isDeath()) continue;
            WaypointColor c = w.getWaypointColor();
            int rgb = c != null ? c.getHex() : 0xFFFFFF;
            out.add(new XWaypoint(w.getLocalizedName(), w.getInitials(), w.getX(), w.getY(), w.getZ(), rgb));
        }
        return out;
    }

    /** Unsere Markierungen als Xaero-Wegpunkte zeigen (ersetzt die vorherigen). */
    static void pushMarkers(List<Waypoints.Waypoint> list) {
        MinimapSession s = session();
        if (s == null || s.getWorldManager() == null) return;
        Int2ObjectMap<Waypoint> custom = s.getWorldManager().getCustomWaypoints(ORIGIN);
        if (custom == null) return;
        custom.clear();
        int i = 0;
        for (Waypoints.Waypoint w : list) {
            String name = w.name == null || w.name.isBlank() ? "?" : w.name;
            String initials = name.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
            custom.put(i++, new Waypoint(w.x, w.y, w.z, name, initials, nearestColor(w.color)));
        }
    }

    /** Nur fuer den Test: einen echten Xaero-Wegpunkt ins aktuelle Set legen. */
    static void debugAddXaeroWaypoint(String name, int x, int y, int z) {
        MinimapSession s = session();
        if (s == null) return;
        MinimapWorld world = s.getWorldManager().getCurrentWorld();
        if (world == null || world.getCurrentWaypointSet() == null) return;
        for (Waypoint w : world.getCurrentWaypointSet().getWaypoints()) if (name.equals(w.getName())) return;
        world.getCurrentWaypointSet().add(new Waypoint(x, y, z, name, name.substring(0, 1), WaypointColor.AQUA));
    }

    static void clearMarkers() {
        MinimapSession s = session();
        if (s == null || s.getWorldManager() == null) return;
        Int2ObjectMap<Waypoint> custom = s.getWorldManager().getCustomWaypoints(ORIGIN);
        if (custom != null) custom.clear();
    }

    /** Naechste der 16/21 Xaero-Farben zu unserer Farbe. */
    private static WaypointColor nearestColor(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        WaypointColor best = WaypointColor.WHITE;
        long bestD = Long.MAX_VALUE;
        for (WaypointColor c : WaypointColor.values()) {
            int h = c.getHex();
            long dr = ((h >> 16) & 0xFF) - r, dg = ((h >> 8) & 0xFF) - g, db = (h & 0xFF) - b;
            long d = dr * dr * 2 + dg * dg * 4 + db * db * 3;
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }
}
