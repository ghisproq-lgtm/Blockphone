package dev.blockphone.client.radar;

import dev.blockphone.net.RadarPayloads;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import dev.blockphone.net.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Was der Client ueber geteilte Standorte weiss (nur Client). Der Server schickt die Daten,
 * diese Klasse haelt sie bereit, fuer die Radar-App und spaeter fuer die Karte (Maps-App).
 *
 * <p>Fuer die Karte: {@link #locations()} liefert alle Leute, deren Ort ich sehen darf
 * (Name, Dimension, Position). {@link #setMapOpener} meldet eine Karte an, dann zeigt die
 * Radar-App den Knopf "Auf Karte zeigen".
 *
 * <p>Zeiten sind echte Zeit in Millisekunden nach der Uhr des Servers, zum Vergleichen {@link #now()} nehmen.
 */
public final class SharedLocations {
    private SharedLocations() {}

    /** Ein Ort auf der Karte: wer, wo, wann und ob gerade online. */
    public record Location(UUID player, String name, ResourceLocation dimension, double x, double y, double z,
                           long updated, boolean online) {}

    /** Jemand teilt mit mir. location = null, solange der Server keinen Ort kennt oder ich es ausgeblendet habe. */
    public record Friend(UUID player, String name, long start, long end, boolean hidden,
                         @Nullable Location location) {
        public boolean live() { return end == RadarPayloads.LIVE; }
    }

    /** Ich teile mit jemandem. */
    public record Sharing(UUID player, String name, long start, long end, boolean online) {
        public boolean live() { return end == RadarPayloads.LIVE; }
    }

    private static final Map<UUID, Friend> INCOMING = new LinkedHashMap<>();
    private static final Map<UUID, Sharing> OUTGOING = new LinkedHashMap<>();
    private static int version;
    private static Consumer<Location> mapOpener;

    // ------------------------------------------------------------ lesen

    /** Alle, die mit mir teilen (auch ausgeblendete), ohne schon abgelaufene. */
    public static List<Friend> friends() {
        long now = now();
        List<Friend> list = new ArrayList<>();
        for (Friend f : INCOMING.values()) if (f.live() || f.end() > now) list.add(f);
        return list;
    }

    /** Mit wem ich teile, ohne schon abgelaufene. */
    public static List<Sharing> sharing() {
        long now = now();
        List<Sharing> list = new ArrayList<>();
        for (Sharing s : OUTGOING.values()) if (s.live() || s.end() > now) list.add(s);
        return list;
    }

    /** Alle Orte, die ich sehen darf (nicht ausgeblendet, Ort bekannt). Fuer die Karte. */
    public static List<Location> locations() {
        List<Location> list = new ArrayList<>();
        for (Friend f : friends()) if (!f.hidden() && f.location() != null) list.add(f.location());
        return list;
    }

    @Nullable
    public static Friend friend(UUID id) {
        Friend f = INCOMING.get(id);
        if (f == null || (!f.live() && f.end() <= now())) return null;
        return f;
    }

    @Nullable
    public static Sharing sharingWith(UUID id) {
        Sharing s = OUTGOING.get(id);
        if (s == null || (!s.live() && s.end() <= now())) return null;
        return s;
    }

    /** Zaehlt bei jeder Aenderung hoch (damit Seiten wissen, wann sie neu zeichnen muessen). */
    public static int version() {
        return version;
    }

    /** So viel geht die Uhr des Servers vor (Millisekunden). */
    private static long clockOffset;

    /** Echte Zeit nach der Uhr des Servers (Millisekunden). */
    public static long now() {
        return System.currentTimeMillis() + clockOffset;
    }

    // ------------------------------------------------------------ Karte

    /** Eine Karte anmelden: bekommt den Ort, wenn jemand "Auf Karte zeigen" drueckt. null = abmelden. */
    public static void setMapOpener(@Nullable Consumer<Location> opener) {
        mapOpener = opener;
    }

    public static boolean hasMap() {
        return mapOpener != null;
    }

    public static void showOnMap(Location loc) {
        if (mapOpener != null) mapOpener.accept(loc);
    }

    // ------------------------------------------------------------ an den Server

    /** Meinen Standort teilen. duration in Millisekunden (echte Zeit) oder {@link RadarPayloads#LIVE}. */
    public static void share(UUID target, long duration) {
        send(new RadarPayloads.Share(target, duration));
    }

    public static void stop(UUID target) {
        send(new RadarPayloads.Stop(target));
    }

    public static void decline(UUID sharer) {
        send(new RadarPayloads.Answer(sharer, RadarPayloads.Answer.DECLINE));
    }

    public static void setHidden(UUID sharer, boolean hidden) {
        send(new RadarPayloads.Answer(sharer, hidden ? RadarPayloads.Answer.HIDE : RadarPayloads.Answer.SHOW));
    }

    public static void refresh() {
        send(new RadarPayloads.Refresh());
    }

    /** true, wenn der Server die Radar-App kennt. */
    public static boolean serverSupports() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getConnection() != null && PacketDistributor.canSendToServer(RadarPayloads.Share.TYPE);
    }

    private static void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        if (serverSupports()) PacketDistributor.sendToServer(p);
    }

    // ------------------------------------------------------------ vom Server

    public static void onState(RadarPayloads.State state) {
        clockOffset = state.now() - System.currentTimeMillis();
        INCOMING.clear();
        for (RadarPayloads.Incoming in : state.incoming()) {
            INCOMING.put(in.from(), new Friend(in.from(), in.name(), in.start(), in.end(), in.hidden(),
                    toLocation(in.from(), in.name(), in.spot())));
        }
        OUTGOING.clear();
        for (RadarPayloads.Outgoing out : state.outgoing()) {
            OUTGOING.put(out.to(), new Sharing(out.to(), out.name(), out.start(), out.end(), out.online()));
        }
        version++;
    }

    public static void onMoved(RadarPayloads.Moved moved) {
        for (int i = 0; i < moved.who().size(); i++) {
            Friend f = INCOMING.get(moved.who().get(i));
            if (f == null || f.hidden()) continue;
            INCOMING.put(f.player(), new Friend(f.player(), f.name(), f.start(), f.end(), false,
                    toLocation(f.player(), f.name(), moved.spots().get(i))));
        }
        version++;
    }

    @Nullable
    private static Location toLocation(UUID id, String name, @Nullable RadarPayloads.Spot s) {
        if (s == null) return null;
        return new Location(id, name, s.dimension(), s.x(), s.y(), s.z(), s.time(), s.online());
    }

    /** Beim Verlassen eines Servers. */
    public static void clear() {
        INCOMING.clear();
        OUTGOING.clear();
        version++;
    }

    // ------------------------------------------------------------ Helfer fuer die Anzeige

    /** Dauer lesbar: "12 Min.", "3 Std. 20 Min.", "2 Tage 4 Std.". */
    public static String formatDuration(long millis) {
        long minutes = Math.max(0, millis) / 60_000;
        if (minutes < 1) return I18n.get("radar.blockphone.lt_min");
        long hours = minutes / 60, days = hours / 24;
        if (days > 0) return I18n.get(days == 1 ? "radar.blockphone.day" : "radar.blockphone.days", days)
                + (hours % 24 > 0 ? " " + I18n.get("radar.blockphone.hours", hours % 24) : "");
        if (hours > 0) return I18n.get("radar.blockphone.hours", hours) + (minutes % 60 > 0 ? " " + I18n.get("radar.blockphone.minutes", minutes % 60) : "");
        return I18n.get("radar.blockphone.minutes", minutes);
    }

    /** Echte Uhrzeit auf diesem Rechner zu einem Zeitpunkt, z. B. "heute, 14:30 Uhr" oder "12.12., 14:30 Uhr". */
    public static String formatClock(long time) {
        ZonedDateTime t = Instant.ofEpochMilli(time - clockOffset).atZone(ZoneId.systemDefault());
        String day = t.toLocalDate().equals(LocalDate.now()) ? I18n.get("radar.blockphone.today")
                : I18n.get("radar.blockphone.date", t.getDayOfMonth(), t.getMonthValue());
        return I18n.get("radar.blockphone.clock", day, String.format("%d:%02d", t.getHour(), t.getMinute()));
    }

    /** Millisekunden bis Mitternacht (echte Uhrzeit auf diesem Rechner). */
    public static long untilMidnight() {
        ZonedDateTime t = ZonedDateTime.now();
        return Math.max(1000, Duration.between(t, t.toLocalDate().plusDays(1).atStartOfDay(t.getZone())).toMillis());
    }

    /** Name der Dimension in der Sprache des Clients. */
    public static String dimensionName(ResourceLocation dim) {
        return switch (dim.toString()) {
            case "minecraft:overworld" -> I18n.get("radar.blockphone.overworld");
            case "minecraft:the_nether" -> I18n.get("radar.blockphone.nether");
            case "minecraft:the_end" -> I18n.get("radar.blockphone.end");
            default -> dim.getPath();
        };
    }

    /** Entfernung in Bloecken, oder -1 wenn in einer anderen Dimension. */
    public static double distance(Location loc) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !p.level().dimension().location().equals(loc.dimension())) return -1;
        return Math.sqrt(p.distanceToSqr(loc.x(), loc.y(), loc.z()));
    }

    /** "35 m", "1,2 km". */
    public static String formatDistance(double blocks) {
        if (blocks < 0) return "";
        if (blocks < 1000) return Math.round(blocks) + " m";
        return String.format(java.util.Locale.ROOT, "%.1f km", blocks / 1000).replace(".", I18n.get("radar.blockphone.decimal"));
    }

    /**
     * Winkel zum Ziel relativ zur eigenen Blickrichtung in Grad: 0 = geradeaus, 90 = rechts,
     * -90 = links, 180 = hinter mir. NaN, wenn in einer anderen Dimension.
     */
    public static float relativeAngle(Location loc, float partialTick) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !p.level().dimension().location().equals(loc.dimension())) return Float.NaN;
        double dx = loc.x() - p.getX(), dz = loc.z() - p.getZ();
        if (dx * dx + dz * dz < 0.25) return Float.NaN; // direkt hier
        float target = (float) Math.toDegrees(Math.atan2(-dx, dz)); // gleiche Zaehlung wie die Blickrichtung (yaw)
        return Mth.wrapDegrees(target - p.getViewYRot(partialTick));
    }
}
