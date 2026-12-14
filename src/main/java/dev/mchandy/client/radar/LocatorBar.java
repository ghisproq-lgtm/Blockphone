package dev.mchandy.client.radar;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mchandy.MCHandy;
import dev.mchandy.client.CameraMode;
import dev.mchandy.net.RadarPayloads;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Locator Bar wie in Minecraft ab 1.21.6: Leiste ueber der Schnellleiste (dort, wo sonst die
 * Erfahrung steht) mit einem Punkt pro Spieler in seiner Richtung.
 *
 * <p>Normal unsichtbar. Sie erscheint nur, solange jemand seinen Standort mit mir teilt, und zeigt nur
 * diese Leute. Hat der Server {@code locatorBar} eingeschaltet, zeigt sie alle ({@link #onEveryone}).
 */
public final class LocatorBar {
    private LocatorBar() {}

    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "locator_bar");
    /** Leere Erfahrungsleiste von Minecraft, passt so auch zu Texturpaketen. */
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("hud/experience_bar_background");
    private static final int BAR_W = 182, BAR_H = 5;
    /** So weit links und rechts der Blickmitte (Grad) sind Punkte zu sehen. */
    private static final float HALF_ANGLE = 60f;
    private static final int TRAVEL = (BAR_W - 9) / 2;
    /** Nach neuer Erfahrung so lange (Ticks) die normale Leiste zeigen. */
    private static final int XP_TICKS = 100;
    /** Kommt so lange nichts vom Server, sind die Orte von "alle" veraltet. */
    private static final long EVERYONE_MS = 2500;
    private static final long GLIDE_MS = 1000;
    private static final double SNAP_SQR = 64 * 64;

    /** Punkt nach Entfernung: bis 128, 205, 282 Bloecke, weiter weg. # = Rand, o = Farbe, + = heller. */
    private static final String[][] DOTS = {
            {"  #####  ", " #+++oo# ", "#++ooooo#", "#+oooooo#", "#+oooooo#", "#ooooooo#", "#ooooooo#", " #ooooo# ", "  #####  "},
            {"         ", "  #####  ", " #++ooo# ", " #+oooo# ", " #ooooo# ", " #ooooo# ", " #ooooo# ", "  #####  ", "         "},
            {"         ", "         ", "  #####  ", "  #+oo#  ", "  #ooo#  ", "  #ooo#  ", "  #####  ", "         ", "         "},
            {"         ", "         ", "         ", "   ###   ", "   #o#   ", "   ###   ", "         ", "         ", "         "},
    };
    private static final String[] ARROW_UP = {"  #  ", " #o# ", "#ooo#"};

    /** Wo ein Punkt gerade gezeigt wird: gleitet zwischen den Orten vom Server, damit nichts springt. */
    private static final class Track {
        Vec3 from, to;
        long start;

        Vec3 at(long now) {
            float t = Mth.clamp((now - start) / (float) GLIDE_MS, 0f, 1f);
            return from.lerp(to, t);
        }

        void moveTo(Vec3 target, long now) {
            if (to != null && to.equals(target)) return;
            Vec3 shown = to == null ? target : at(now);
            from = shown.distanceToSqr(target) > SNAP_SQR ? target : shown;
            to = target;
            start = now;
        }
    }

    private static final Map<UUID, Track> TRACKS = new HashMap<>();
    private static List<RadarPayloads.Dot> everyone = List.of();
    private static long everyoneAt;
    private static int xpTicks;
    private static float lastProgress = -1;
    private static int lastLevel;

    /** Vom Server, nur wenn dort locatorBar eingeschaltet ist. */
    public static void onEveryone(RadarPayloads.Everyone msg) {
        everyone = msg.dots();
        everyoneAt = System.currentTimeMillis();
    }

    static void clear() {
        TRACKS.clear();
        everyone = List.of();
        lastProgress = -1;
        xpTicks = 0;
    }

    /** 20 mal pro Sekunde: wer gehoert auf die Leiste? */
    static void tick(Minecraft mc) {
        LocalPlayer me = mc.player;
        if (me == null || mc.level == null) return;
        if (lastProgress >= 0 && (me.experienceProgress != lastProgress || me.experienceLevel != lastLevel)) xpTicks = XP_TICKS;
        else if (xpTicks > 0) xpTicks--;
        lastProgress = me.experienceProgress;
        lastLevel = me.experienceLevel;

        long now = System.currentTimeMillis();
        Map<UUID, Vec3> targets = new HashMap<>();
        if (now - everyoneAt < EVERYONE_MS) {
            for (RadarPayloads.Dot d : everyone) targets.put(d.player(), new Vec3(d.x(), d.y(), d.z()));
        }
        ResourceLocation dim = mc.level.dimension().location();
        for (SharedLocations.Location l : SharedLocations.locations()) {
            if (l.online() && l.dimension().equals(dim)) targets.putIfAbsent(l.player(), new Vec3(l.x(), l.y(), l.z()));
        }
        targets.remove(me.getUUID());
        TRACKS.keySet().retainAll(targets.keySet());
        targets.forEach((id, pos) -> TRACKS.computeIfAbsent(id, k -> new Track()).moveTo(pos, now));
    }

    /** Wer gerade auf der Leiste ist (auch Leute hinter mir, deren Punkt man nicht sieht). */
    static List<UUID> shown() {
        return new ArrayList<>(TRACKS.keySet());
    }

    static boolean visible() {
        Minecraft mc = Minecraft.getInstance();
        if (TRACKS.isEmpty() || mc.player == null || CameraMode.isActive()) return false;
        // Erfahrung und Sprungkraft des Pferds haben kurz Vorrang (wie in Minecraft)
        if (mc.player.jumpableVehicle() != null) return mc.player.getJumpRidingScale() <= 0;
        return xpTicks <= 0;
    }

    /** Feste Farbe pro Spieler, auch in der Freundesliste der Radar-App. */
    static int color(UUID id) {
        float hue = (id.hashCode() & 0xFFFF) / 65536f;
        return 0xFF000000 | Mth.hsvToRgb(Math.min(hue, 0.9999f), 0.75f, 1f);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (!visible()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        int x = g.guiWidth() / 2 - BAR_W / 2, y = g.guiHeight() - 29;
        RenderSystem.enableBlend();
        g.blitSprite(BACKGROUND, x, y, BAR_W, BAR_H);
        RenderSystem.disableBlend();

        Camera cam = mc.gameRenderer.getMainCamera();
        float partial = delta.getGameTimeDeltaPartialTick(true);
        long now = System.currentTimeMillis();
        record Seen(UUID id, float angle, Vec3 diff, double dist) {}
        List<Seen> seen = new ArrayList<>();
        for (Map.Entry<UUID, Track> e : TRACKS.entrySet()) {
            // In Sichtweite kennt der Client den genauen Ort
            Player p = mc.level.getPlayerByUUID(e.getKey());
            Vec3 pos = (p != null ? p.getPosition(partial) : e.getValue().at(now)).add(0, 1.6, 0);
            Vec3 diff = pos.subtract(cam.getPosition());
            float yaw = (float) Math.toDegrees(Math.atan2(-diff.x, diff.z));
            float angle = Mth.wrapDegrees(yaw - cam.getYRot());
            if (Math.abs(angle) <= HALF_ANGLE) seen.add(new Seen(e.getKey(), angle, diff, diff.length()));
        }
        seen.sort((a, b) -> Double.compare(b.dist, a.dist)); // Nahe zuletzt, also obenauf
        for (Seen s : seen) {
            int cx = g.guiWidth() / 2 + Math.round(s.angle / HALF_ANGLE * TRAVEL);
            int color = color(s.id);
            int size = s.dist < 128 ? 0 : s.dist < 205 ? 1 : s.dist < 282 ? 2 : 3;
            dot(g, DOTS[size], cx - 4, y - 2, color);
            // Pfeil, wenn die Person ueber oder unter dem Bild ist
            double flat = Math.sqrt(s.diff.x * s.diff.x + s.diff.z * s.diff.z);
            float up = (float) Math.toDegrees(Math.atan2(s.diff.y, flat)) + cam.getXRot();
            float half = mc.options.fov().get() / 2f;
            if (up > half) arrow(g, cx - 2, y - 6, color, true);
            else if (up < -half) arrow(g, cx - 2, y + 8, color, false);
        }
    }

    /** Muster aus Pixeln zeichnen (auch als kleiner Punkt in der Radar-App). */
    static void dot(GuiGraphics g, String[] rows, int x, int y, int color) {
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) pixel(g, rows[r].charAt(c), x + c, y + r, color);
        }
    }

    private static void arrow(GuiGraphics g, int x, int y, int color, boolean up) {
        for (int r = 0; r < ARROW_UP.length; r++) {
            String row = ARROW_UP[up ? r : ARROW_UP.length - 1 - r];
            for (int c = 0; c < row.length(); c++) pixel(g, row.charAt(c), x + c, y + r, color);
        }
    }

    private static void pixel(GuiGraphics g, char ch, int x, int y, int color) {
        if (ch == ' ') return;
        int rgb = switch (ch) {
            case '#' -> 0xFF101010;
            case '+' -> mix(color, 0xFFFFFFFF);
            default -> color;
        };
        g.fill(x, y, x + 1, y + 1, rgb);
    }

    private static int mix(int a, int b) {
        return 0xFF000000 | (((a & 0xFEFEFE) >> 1) + ((b & 0xFEFEFE) >> 1));
    }

    @EventBusSubscriber(modid = MCHandy.MOD_ID, value = Dist.CLIENT)
    public static final class Layers {
        @SubscribeEvent
        public static void register(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.EXPERIENCE_BAR, LAYER, LocatorBar::render);
        }

        /** Die Leiste ersetzt Erfahrungs- und Sprungleiste (die Level-Zahl bleibt). */
        @SubscribeEvent
        public static void replace(RenderGuiLayerEvent.Pre event) {
            boolean bar = event.getName().equals(VanillaGuiLayers.EXPERIENCE_BAR) || event.getName().equals(VanillaGuiLayers.JUMP_METER);
            if (bar && visible()) event.setCanceled(true);
        }
    }
}
