package dev.blockphone.client.maps;

//? if <26.4 {
import com.mojang.blaze3d.vertex.VertexConsumer;
//?}
import dev.blockphone.api.client.MapMarker;
import dev.blockphone.api.client.MapMarkers;
import dev.blockphone.api.client.PhoneAppScreen;
import dev.blockphone.api.client.PhoneIcon;
import dev.blockphone.api.client.PhoneUi;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
//? if <26.4 {
import net.minecraft.client.renderer.RenderType;
//?}
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
//? if <26.4 {
import org.joml.Matrix4f;
//?}
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Maps-App: Karte der Umgebung von oben (Norden oben), eigener Pfeil in der Mitte,
 * andere Spieler als Koepfe, Spawn, letzter Todesort, eigene Markierungen.
 * Mausrad = Zoom, Ziehen = verschieben, Rechtsklick = Markierung setzen.
 */
public class MapsApp extends PhoneAppScreen {
    static final float MIN_ZOOM = 0.25f, MAX_ZOOM = 8f;
    private static final int MAP_BG = 0xFFE9E5DC;
    private static final int DARK = 0xFF1C1C1E;
    private static final int PILL = 0xC81C1C1E;

    // bleibt zwischen dem Oeffnen erhalten
    private static float zoom = 1f;
    private static boolean follow = true;
    private static double centerX, centerZ;
    private static long hintUntil;
    // @dev
    static MapsApp current;
    // @end-dev

    /** Kartenposition und Auswahl gelten nur fuer die aktuelle Sitzung. */
    static void resetSession() {
        zoom = 1f;
        follow = true;
        centerX = 0;
        centerZ = 0;
        hintUntil = 0;
        // @dev
        current = null;
        // @end-dev
        MapMarkers.takeFocus();
    }

    private boolean pressed, dragging;
    private double pressX, pressY;
    private Target selected;      // offenes Blatt unten (oder null)
    private boolean editing;      // Blatt einer eigenen Markierung
    private EditBox nameBox;
    private String typedName;
    private final List<Target> targets = new ArrayList<>();
    private int pillWidth = 60;

    enum Kind { SPAWN, DEATH, EXTRA, OWN, PLAYER }

    /** Alles, was als Punkt auf der Karte liegt. */
    record Target(Kind kind, double x, double z, int y, String name, int color, UUID head, PhoneIcon icon,
                  Waypoints.Waypoint own) {
        boolean pinned() {
            return kind != Kind.PLAYER;
        }
    }

    // ------------------------------------------------------------ Symbol fuer den Startbildschirm

    private static final String[] ICON_PIXELS = {
            "..............", // aussen 1 Pixel Rand frei wie bei den anderen Symbolen
            "..RRR..YY.....",
            ".RRRRR.YY.BBB.",
            ".RRwRR.YY.BBB.",
            ".RRRRR.YY..BB.",
            "..RRR..YY.....",
            "...R...YY...W.",
            ".......YY.WW..",
            ".......YYW....",
            ".....WWYY.....",
            "...WW..YY.....",
            ".WW....YY.....",
            ".......YY.....",
            "..............",
    };

    public static final PhoneIcon ICON = PhoneIcon.pixelArt(
            0xFFD7ECC8, 0xFFE9F5E0, PhoneUi.GREEN, ICON_PIXELS, c -> switch (c) {
                case 'B' -> 0xFF64B5F6;
                case 'W', 'w' -> PhoneUi.WHITE;
                case 'Y' -> 0xFFFFE082;
                case 'R' -> PhoneUi.RED;
                default -> 0;
            });

    // ------------------------------------------------------------ Grundlagen

    @Override
    protected void init() {
        // @dev
        current = this;
        // @end-dev
        if (hintUntil == 0) hintUntil = System.currentTimeMillis() + 6000;
        MapMarkers.Focus f = MapMarkers.takeFocus();
        if (f != null) {
            follow = false;
            centerX = f.x();
            centerZ = f.z();
        }
        if (editing && selected != null) createNameBox();
    }

    @Override
    public void removed() {
        finishEdit();
        // @dev
        if (current == this) current = null;
        // @end-dev
    }

    @Override
    public Component title() {
        return Component.translatable("app.blockphone.maps");
    }

    @Override
    public void tick() {
        float sx = width / 2f / zoom, sz = height / 2f / zoom;
        MapTiles.update(centerX - sx, centerZ - sz, centerX + sx, centerZ + sz);
    }

    private float scx() {
        return x + width / 2f;
    }

    private float scy() {
        return y + height / 2f;
    }

    private float toScreenX(double wx) {
        return scx() + (float) ((wx - centerX) * zoom);
    }

    private float toScreenY(double wz) {
        return scy() + (float) ((wz - centerZ) * zoom);
    }

    private double toWorldX(double sx) {
        return centerX + (sx - scx()) / zoom;
    }

    private double toWorldZ(double sy) {
        return centerZ + (sy - scy()) / zoom;
    }

    // ------------------------------------------------------------ Zeichnen

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        LocalPlayer player = minecraft.player;
        if (player == null) return;
        Vec3 me = player.getPosition(partialTick);
        if (follow) {
            centerX = me.x;
            centerZ = me.z;
        }

        enableScissor(g, x, y, right(), bottom());
        g.fill(x, y, right(), bottom(), MAP_BG);
        MapTiles.draw(g, centerX, centerZ, zoom, scx(), scy(), x, y, right(), bottom());

        pillWidth = font.width("X " + player.getBlockX() + "  Z " + player.getBlockZ()) + 8;
        collectTargets(player);
        Target hover = null;
        for (Target t : targets) {
            float[] p = place(t);
            drawTarget(g, t, Math.round(p[0]), Math.round(p[1]), p[2] > 0);
        }
        drawArrow(g, toScreenX(me.x), toScreenY(me.z), player.getViewYRot(partialTick));
        if (!overSheetOrButton(mouseX, mouseY)) hover = hit(mouseX, mouseY);

        drawOverlay(g, mouseX, mouseY, player);
        if (hover != null && hover != selected) {
            float[] p = place(hover);
            label(g, hover.name, Math.round(p[0]), Math.round(p[1]) - 9);
        }
        if (selected != null) drawSheet(g, mouseX, mouseY, player);
        disableScissor(g);
    }

    private void collectTargets(LocalPlayer player) {
        targets.clear();
        ResourceKey<Level> dim = minecraft.level.dimension();
        if (dim == Level.OVERWORLD) {
//? if >=26.4 {
/*            BlockPos spawn = minecraft.level.getRespawnData().pos();
*///?} else {
            BlockPos spawn = minecraft.level.getSharedSpawnPos();
//?}
            targets.add(new Target(Kind.SPAWN, spawn.getX() + 0.5, spawn.getZ() + 0.5, spawn.getY(),
                    Component.translatable("screen.blockphone.maps.spawn").getString(), PhoneUi.GREEN, null, null, null));
        }
        Optional<GlobalPos> death = player.getLastDeathLocation();
        if (death.isPresent() && death.get().dimension() == dim) {
            BlockPos d = death.get().pos();
            targets.add(new Target(Kind.DEATH, d.getX() + 0.5, d.getZ() + 0.5, d.getY(),
                    Component.translatable("screen.blockphone.maps.death").getString(), DARK, null, null, null));
        }
        for (MapMarker m : MapMarkers.collectAll()) {
            if (m.dimension() != null && m.dimension() != dim) continue;
            targets.add(new Target(Kind.EXTRA, m.x(), m.z(), Integer.MIN_VALUE, m.name().getString(), m.color(),
                    m.playerHead(), m.icon(), null));
        }
        for (Waypoints.Waypoint w : Waypoints.all()) {
            if (!w.in(dim)) continue;
            targets.add(new Target(Kind.OWN, w.x + 0.5, w.z + 0.5, w.y, w.name, w.color, null, null, w));
        }
        for (AbstractClientPlayer p : minecraft.level.players()) {
            if (p == player || p.isInvisibleTo(player) || dev.blockphone.LocationVisibility.sneaking(p)) continue;
            targets.add(new Target(Kind.PLAYER, p.getX(), p.getZ(), p.getBlockY(), p.getGameProfile().getName(),
                    PhoneUi.WHITE, p.getUUID(), null, null));
        }
        // ausgewaehlten Punkt mit den neuen Daten weiterfuehren (bewegte Spieler)
        if (selected != null) {
            for (Target t : targets) {
                if (sameTarget(t, selected)) {
                    selected = t;
                    return;
                }
            }
            // Auch das Detailblatt darf keinen alten Spielerstandort mehr anzeigen.
            if (selected.head != null) finishEdit();
        }
    }

    private static boolean sameTarget(Target a, Target b) {
        if (a.kind != b.kind) return false;
        if (a.own != null || b.own != null) return a.own == b.own;
        if (a.head != null || b.head != null) return a.head != null && a.head.equals(b.head);
        return a.name.equals(b.name) && Math.abs(a.x - b.x) < 0.01 && Math.abs(a.z - b.z) < 0.01;
    }

    /** Bildschirmposition; liegt der Punkt ausserhalb, wird er an den Rand gesetzt ([2] = 1). */
    private float[] place(Target t) {
        float sx = toScreenX(t.x), sy = toScreenY(t.z);
        int m = 7;
        float cx = Mth.clamp(sx, x + m, right() - m), cy = Mth.clamp(sy, y + m, bottom() - m);
        boolean edge = cx != sx || cy != sy;
        if (edge) {
            // am Rand nicht unter den Knoepfen oder dem Koordinaten-Schild verschwinden
            boolean vertical = cx == x + m || cx == right() - m;
            int by = bottomButtonsY();
            int[][] keepOut = {
                    {right() - 22, y, right(), zoomOutY() + 12},           // Zoom + und -
                    {x, y, x + pillWidth + 8, y + 19},                    // Koordinaten
                    {x, by - 13, x + 27, bottom()},                       // Markierung setzen
                    {right() - 27, by - 13, right(), bottom()}};          // zurueck zu mir
            for (int pass = 0; pass < 2; pass++) {
                for (int[] r : keepOut) {
                    if (cx < r[0] || cx > r[2] || cy < r[1] || cy > r[3]) continue;
                    if (vertical) {
                        float up = r[1] - 2, down = r[3] + 2;
                        cy = (up >= y + m && (cy - up <= down - cy || down > bottom() - m)) ? up : Math.min(down, bottom() - m);
                    } else {
                        float left = r[0] - 2, rightX = r[2] + 2;
                        cx = (left >= x + m && (cx - left <= rightX - cx || rightX > right() - m)) ? left : Math.min(rightX, right() - m);
                    }
                }
            }
        }
        return new float[]{cx, cy, edge ? 1 : 0};
    }

    private void drawTarget(GuiGraphics g, Target t, int px, int py, boolean edge) {
        if (t.head != null) {
            int s = edge ? 7 : 9;
            int border = t.kind == Kind.PLAYER ? PhoneUi.WHITE : t.color;
            g.fill(px - s / 2 - 1, py - s / 2 - 1, px - s / 2 + s + 1, py - s / 2 + s + 1, border);
            PlayerFaceRenderer.draw(g, skin(t.head), px - s / 2, py - s / 2, s);
            return;
        }
        if (t.icon != null) {
            int s = edge ? 8 : 10;
            t.icon.draw(g, px - s / 2, py - s / 2, s, false);
            return;
        }
        switch (t.kind) {
            case SPAWN -> letterPin(g, px, py, "S", PhoneUi.GREEN, edge);
            case DEATH -> letterPin(g, px, py, "X", DARK, edge);
            default -> {
                int r = edge ? 3 : 4;
                PhoneUi.circle(g, px, py, r + 1, PhoneUi.WHITE);
                PhoneUi.circle(g, px, py, r, t.color);
                if (t == selected || (selected != null && sameTarget(t, selected))) {
                    PhoneUi.circle(g, px, py, 2, PhoneUi.WHITE);
                }
            }
        }
    }

    private void letterPin(GuiGraphics g, int px, int py, String letter, int color, boolean edge) {
        int r = edge ? 5 : 6;
        PhoneUi.circle(g, px, py, r + 1, PhoneUi.WHITE);
        PhoneUi.circle(g, px, py, r, color);
        g.drawString(font, letter, px - font.width(letter) / 2 + 1, py - 3, PhoneUi.WHITE, false);
    }

    private net.minecraft.client.resources.PlayerSkin skin(UUID id) {
        return dev.blockphone.client.PlayerHeads.skin(id);
    }

    /** Blauer Pfeil fuer die eigene Blickrichtung (Norden = oben). */
    private void drawArrow(GuiGraphics g, float px, float py, float yaw) {
        g.pose().pushPose();
//? if >=26.4 {
/*        g.pose().translate(px, py);
        g.pose().rotate((float) Math.toRadians(yaw + 180f));
*///?} else {
        g.pose().translate(px, py, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(yaw + 180f));
//?}
        arrowShape(g, 1.45f, PhoneUi.WHITE);
        arrowShape(g, 1f, PhoneUi.BLUE);
        g.pose().popPose();
    }

    private static void arrowShape(GuiGraphics g, float s, int color) {
//? if >=26.4 {
/*        int top = Math.round(-7 * s);
        int notch = Math.round(2.2f * s);
        int bot = Math.round(5 * s);
        for (int y = top; y < bot; y++) {
            float t = (y - top) / (12f * s);
            int outer = Math.max(1, Math.round(5f * s * t));
            if (y <= notch) {
                g.fill(-outer, y, outer, y + 1, color);
            } else {
                float it = (y - notch) / (2.8f * s);
                int inner = Math.max(0, Math.round(5f * s * it));
                if (inner < outer) {
                    g.fill(-outer, y, -inner, y + 1, color);
                    g.fill(inner, y, outer, y + 1, color);
                }
            }
        }
*///?} else {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float[][] pts = {{0, -7 * s}, {5 * s, 5 * s}, {0, 2.2f * s}, {-5 * s, 5 * s}};
        for (int[] order : new int[][]{{0, 1, 2, 3}, {3, 2, 1, 0}}) {
            for (int i : order) vc.addVertex(m, pts[i][0], pts[i][1], 0).setColor(color);
        }
        g.flush();
//?}
    }

    private void label(GuiGraphics g, String text, int cx, int bottomY) {
        text = PhoneUi.fit(text, width - 12);
        int w = font.width(text) + 6;
        int lx = Mth.clamp(cx - w / 2, x + 2, right() - 2 - w);
        int ly = Math.max(y + 2, bottomY - 11);
        PhoneUi.roundedRect(g, lx, ly, lx + w, ly + 11, 4, PILL);
        g.drawString(font, text, lx + 3, ly + 2, PhoneUi.WHITE, false);
    }

    // ------------------------------------------------------------ Knoepfe auf der Karte

    private int zoomInY() { return y + 12; }
    private int zoomOutY() { return y + 30; }
    private int buttonsX() { return right() - 11; }

    private int bottomButtonsY() {
        return (selected != null ? sheetTop() : bottom()) - 13;
    }

    private void drawOverlay(GuiGraphics g, int mouseX, int mouseY, LocalPlayer player) {
        // Koordinaten
        String pos = "X " + player.getBlockX() + "  Z " + player.getBlockZ();
        int w = font.width(pos) + 8;
        PhoneUi.roundedRect(g, x + 3, y + 3, x + 3 + w, y + 15, 5, PILL);
        g.drawString(font, pos, x + 7, y + 5, PhoneUi.WHITE, false);

        roundButton(g, buttonsX(), zoomInY(), 8, "+", mouseX, mouseY);
        roundButton(g, buttonsX(), zoomOutY(), 8, "-", mouseX, mouseY);

        int by = bottomButtonsY();
        // Markierung an der eigenen Stelle
        roundButton(g, x + 13, by, 9, "", mouseX, mouseY);
        PhoneUi.circle(g, x + 13, by - 1, 4, PhoneUi.RED);
        g.fill(x + 12, by + 2, x + 14, by + 5, PhoneUi.RED);
        PhoneUi.circle(g, x + 13, by - 1, 1, PhoneUi.WHITE);
        // zurueck zu mir
        int lx = right() - 13;
        boolean hov = PhoneUi.inCircle(mouseX, mouseY, lx, by, 9);
        PhoneUi.circle(g, lx, by, 9, PhoneUi.SEPARATOR);
        PhoneUi.circle(g, lx, by, 8, hov ? PhoneUi.HOVER : PhoneUi.WHITE);
        g.pose().pushPose();
//? if >=26.4 {
/*        g.pose().translate(lx, by);
        g.pose().rotate((float) Math.toRadians(45f));
*///?} else {
        g.pose().translate(lx, by, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45f));
//?}
        arrowShape(g, 0.75f, follow ? PhoneUi.BLUE : PhoneUi.GREY);
        g.pose().popPose();

        if (System.currentTimeMillis() < hintUntil && selected == null) {
            String hint = Component.translatable("screen.blockphone.maps.hint").getString();
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(hint), width - 50);
            int hy = by - 5 - lines.size() * 10 + 2;
            int hw = 0;
            for (var l : lines) hw = Math.max(hw, font.width(l));
            int hx = (int) scx() - hw / 2;
            PhoneUi.roundedRect(g, hx - 4, hy - 3, hx + hw + 4, hy + lines.size() * 10 + 1, 5, PILL);
            for (var l : lines) {
                g.drawString(font, l, (int) scx() - font.width(l) / 2, hy, PhoneUi.WHITE, false);
                hy += 10;
            }
        }
    }

    private void roundButton(GuiGraphics g, int cx, int cy, int r, String text, int mouseX, int mouseY) {
        boolean hov = PhoneUi.inCircle(mouseX, mouseY, cx, cy, r);
        PhoneUi.circle(g, cx, cy, r, PhoneUi.SEPARATOR);
        PhoneUi.circle(g, cx, cy, r - 1, hov ? PhoneUi.HOVER : PhoneUi.WHITE);
        if (!text.isEmpty()) g.drawString(font, text, cx - font.width(text) / 2 + 1, cy - 4, PhoneUi.TEXT, false);
    }

    private boolean overButton(double mx, double my) {
        int by = bottomButtonsY();
        return PhoneUi.inCircle(mx, my, buttonsX(), zoomInY(), 8)
                || PhoneUi.inCircle(mx, my, buttonsX(), zoomOutY(), 8)
                || PhoneUi.inCircle(mx, my, x + 13, by, 9)
                || PhoneUi.inCircle(mx, my, right() - 13, by, 9);
    }

    private boolean overSheetOrButton(double mx, double my) {
        return overButton(mx, my) || (selected != null && my >= sheetTop() - 2);
    }

    // ------------------------------------------------------------ Blatt unten (Markierung / Info)

    private int sheetHeight() {
        return editing ? 70 : 50;
    }

    private int sheetTop() {
        return bottom() - 4 - sheetHeight();
    }

    private int sheetX0() { return x + 4; }
    private int sheetX1() { return right() - 4; }

    private void drawSheet(GuiGraphics g, int mouseX, int mouseY, LocalPlayer player) {
        Target t = selected;
        int x0 = sheetX0(), x1 = sheetX1(), y0 = sheetTop();
        // ohne Verschiebung nach vorne, sonst verdeckt das Blatt das Textfeld (das danach gezeichnet wird)
        PhoneUi.roundedRect(g, x0 - 1, y0 - 1, x1 + 1, bottom() - 3, 9, PhoneUi.SEPARATOR); // Rand: 8 + 1, konzentrisch
        PhoneUi.roundedRect(g, x0, y0, x1, bottom() - 4, 8, PhoneUi.WHITE);
        int ty;
        if (editing) {
            PhoneUi.roundedRect(g, x0 + 5, y0 + 4, x1 - 5, y0 + 18, PhoneUi.innerRadius(8, 4), PhoneUi.HOVER);
            ty = y0 + 22;
        } else {
            g.drawString(font, PhoneUi.fit(t.name, x1 - x0 - 12), x0 + 6, y0 + 6, PhoneUi.TEXT, false);
            ty = y0 + 17;
        }
        int dist = (int) Math.round(Math.sqrt(Mth.square(t.x - player.getX()) + Mth.square(t.z - player.getZ())));
        String yy = t.y == Integer.MIN_VALUE ? "" : " Y " + t.y;
        String info = "X " + Mth.floor(t.x) + yy + " Z " + Mth.floor(t.z) + " · "
                + Component.translatable("screen.blockphone.maps.distance", dist).getString();
        g.drawString(font, PhoneUi.fit(info, x1 - x0 - 12), x0 + 6, ty, PhoneUi.TEXT_GREY, false);

        int bw = (x1 - x0 - 15) / 2;
        int by = bottom() - 4 - 21;
        if (editing) {
            for (int i = 0; i < Waypoints.COLORS.length; i++) {
                int cx = colorX(i), cy = y0 + 39;
                if (t.own.color == Waypoints.COLORS[i]) PhoneUi.circle(g, cx, cy, 6, PhoneUi.SEPARATOR);
                PhoneUi.circle(g, cx, cy, 4, Waypoints.COLORS[i]);
            }
            PhoneUi.button(g, x0 + 5, by, bw, 16, Component.translatable("screen.blockphone.delete").getString(),
                    PhoneUi.RED, inside(mouseX, mouseY, x0 + 5, by, bw, 16));
            PhoneUi.button(g, x1 - 5 - bw, by, bw, 16, Component.translatable("call.blockphone.done").getString(),
                    PhoneUi.BLUE, inside(mouseX, mouseY, x1 - 5 - bw, by, bw, 16));
        } else {
            PhoneUi.button(g, x0 + 5, by, bw, 16, Component.translatable("screen.blockphone.maps.save").getString(),
                    PhoneUi.BLUE, inside(mouseX, mouseY, x0 + 5, by, bw, 16));
            PhoneUi.button(g, x1 - 5 - bw, by, bw, 16, CommonComponents.GUI_OK.getString(), PhoneUi.HOVER, inside(mouseX, mouseY, x1 - 5 - bw, by, bw, 16));
        }
    }

    private int colorX(int i) {
        int span = (Waypoints.COLORS.length - 1) * 16;
        return (sheetX0() + sheetX1()) / 2 - span / 2 + i * 16;
    }

    private void select(Target t) {
        finishEdit();
        selected = t;
        editing = t != null && t.own != null;
        if (editing) {
            typedName = t.own.name;
            createNameBox();
            setFocused(null);
        }
    }

    private void createNameBox() {
        if (nameBox != null) removeWidget(nameBox);
        int y0 = sheetTop();
        nameBox = addWidget(new EditBox(font, sheetX0() + 9, y0 + 7, sheetX1() - sheetX0() - 18, 10,
                Component.translatable("screen.blockphone.maps.name")));
        nameBox.setBordered(false);
        nameBox.setTextColor(PhoneUi.TEXT);
        nameBox.setMaxLength(32);
        nameBox.setHint(Component.translatable("screen.blockphone.maps.name"));
        nameBox.setValue(typedName == null ? "" : typedName);
        nameBox.setResponder(s -> typedName = s);
    }

    /** Namen uebernehmen und Blatt zu. */
    private void finishEdit() {
        if (editing && selected != null && selected.own != null) {
            String name = typedName == null ? "" : typedName.trim();
            if (!name.isEmpty() && !name.equals(selected.own.name)) {
                selected.own.name = name;
                Waypoints.save();
            }
        }
        if (nameBox != null) {
            removeWidget(nameBox);
            nameBox = null;
        }
        editing = false;
        selected = null;
        typedName = null;
    }

    /** Neue Markierung an dieser Stelle, mit Namensfeld zum Tippen. */
    private void newWaypoint(double wx, double wz, int wy) {
        int n = Waypoints.all().size() + 1;
        String name = Component.translatable("screen.blockphone.maps.new_marker", n).getString();
        Waypoints.Waypoint w = Waypoints.add(name, Mth.floor(wx), wy, Mth.floor(wz), minecraft.level.dimension());
        select(new Target(Kind.OWN, w.x + 0.5, w.z + 0.5, w.y, w.name, w.color, null, null, w));
        typedName = "";
        if (nameBox != null) {
            nameBox.setValue("");
            setFocused(nameBox);
            nameBox.setFocused(true);
        }
    }

    private boolean clickSheet(double mx, double my) {
        Target t = selected;
        int x0 = sheetX0(), x1 = sheetX1(), y0 = sheetTop();
        int bw = (x1 - x0 - 15) / 2;
        int by = bottom() - 4 - 21;
        if (editing) {
            for (int i = 0; i < Waypoints.COLORS.length; i++) {
                if (PhoneUi.inCircle(mx, my, colorX(i), y0 + 39, 6)) {
                    t.own.color = Waypoints.COLORS[i];
                    Waypoints.save();
                    return true;
                }
            }
            if (inside(mx, my, x0 + 5, by, bw, 16)) {
                Waypoints.Waypoint w = t.own;
                editing = false; // Namen nicht mehr speichern
                finishEdit();
                Waypoints.remove(w);
                return true;
            }
            if (inside(mx, my, x1 - 5 - bw, by, bw, 16)) {
                finishEdit();
                return true;
            }
            if (nameBox != null && inside(mx, my, x0 + 5, y0 + 4, x1 - x0 - 10, 14)) {
                setFocused(nameBox);
                nameBox.setFocused(true);
//? if >=26.4 {
/*                nameBox.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mx, my, new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
*///?} else {
                nameBox.mouseClicked(mx, my, 0);
//?}
                return true;
            }
            if (nameBox != null) {
                nameBox.setFocused(false);
                setFocused(null);
            }
        } else {
            if (inside(mx, my, x0 + 5, by, bw, 16)) {
                int wy = t.y != Integer.MIN_VALUE ? t.y : surfaceY(t.x, t.z);
                finishEdit();
                Waypoints.Waypoint w = Waypoints.add(t.name, Mth.floor(t.x), wy, Mth.floor(t.z), minecraft.level.dimension());
                select(new Target(Kind.OWN, w.x + 0.5, w.z + 0.5, w.y, w.name, w.color, null, null, w));
                return true;
            }
            if (inside(mx, my, x1 - 5 - bw, by, bw, 16)) {
                finishEdit();
                return true;
            }
        }
        return true; // Klicks auf das Blatt gehen nicht an die Karte
    }

    private int surfaceY(double wx, double wz) {
        int h = MapTiles.heightAt(minecraft.level.dimension(), Mth.floor(wx), Mth.floor(wz));
        if (h != MapTiles.UNKNOWN_HEIGHT) return h + 1;
        return minecraft.player != null ? minecraft.player.getBlockY() : 64;
    }

    // ------------------------------------------------------------ Eingaben

    private Target hit(double mx, double my) {
        for (int i = targets.size() - 1; i >= 0; i--) {
            Target t = targets.get(i);
            float[] p = place(t);
            int r = t.head != null || t.kind == Kind.SPAWN || t.kind == Kind.DEATH ? 7 : 6;
            if (Math.abs(mx - p[0]) <= r && Math.abs(my - p[1]) <= r) return t;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!inside(mx, my, x, y, width, height)) return false;
        if (selected != null && my >= sheetTop() && mx >= sheetX0() && mx < sheetX1()) {
            return clickSheet(mx, my);
        }
        if (button == 0) {
            int by = bottomButtonsY();
            if (PhoneUi.inCircle(mx, my, buttonsX(), zoomInY(), 8)) {
                zoomAt(2f, scx(), scy());
                return true;
            }
            if (PhoneUi.inCircle(mx, my, buttonsX(), zoomOutY(), 8)) {
                zoomAt(0.5f, scx(), scy());
                return true;
            }
            if (PhoneUi.inCircle(mx, my, right() - 13, by, 9)) {
                follow = true;
                return true;
            }
            if (PhoneUi.inCircle(mx, my, x + 13, by, 9) && minecraft.player != null) {
                LocalPlayer p = minecraft.player;
                newWaypoint(p.getX(), p.getZ(), p.getBlockY());
                return true;
            }
            pressed = true;
            dragging = false;
            pressX = mx;
            pressY = my;
            return true;
        }
        if (button == 1) {
            hintUntil = 0;
            newWaypoint(toWorldX(mx), toWorldZ(my), surfaceY(toWorldX(mx), toWorldZ(my)));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!pressed || button != 0) return false;
        if (!dragging && Math.abs(mx - pressX) + Math.abs(my - pressY) > 3) {
            dragging = true;
            follow = false;
        }
        if (dragging) {
            centerX -= dx / zoom;
            centerZ -= dy / zoom;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (!pressed || button != 0) return false;
        pressed = false;
        if (!dragging) {
            Target t = hit(mx, my);
            if (t != null) select(t);
            else if (selected != null) finishEdit();
        }
        dragging = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollY) {
        if (scrollY == 0) return true;
        float factor = (float) Math.pow(1.25, scrollY);
        if (follow || !inside(mx, my, x, y, width, height)) zoomAt(factor, scx(), scy());
        else zoomAt(factor, (float) mx, (float) my);
        return true;
    }

    /** Zoomen, sodass der Punkt unter (sx, sy) stehen bleibt. */
    private void zoomAt(float factor, float sx, float sy) {
        double wx = toWorldX(sx), wz = toWorldZ(sy);
        zoom = Mth.clamp(zoom * factor, MIN_ZOOM, MAX_ZOOM);
        if (!follow) {
            centerX = wx - (sx - scx()) / zoom;
            centerZ = wz - (sy - scy()) / zoom;
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (editing && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            finishEdit();
            return true;
        }
        if (nameBox != null && nameBox.isFocused()) return false; // Tippen geht ins Feld
        if (keyCode == GLFW.GLFW_KEY_EQUAL || keyCode == GLFW.GLFW_KEY_KP_ADD) {
            zoomAt(1.5f, scx(), scy());
            return true;
        }
//? if >=26.4 {
/*        if (keyCode == GLFW.GLFW_KEY_MINUS || keyCode == com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.keypad.subtract").getValue()) {
*///?} else {
        if (keyCode == GLFW.GLFW_KEY_MINUS || keyCode == GLFW.GLFW_KEY_KP_SUBTRACT) {
//?}
            zoomAt(1 / 1.5f, scx(), scy());
            return true;
        }
        return false;
    }

    @Override
    public boolean back() {
        if (selected != null) {
            finishEdit();
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ fuer den automatischen Test

    // @dev
    static String debugState() {
        MapsApp a = current;
        return "zoom=" + zoom + " follow=" + follow + " center=" + centerX + "," + centerZ
                + " hintLeft=" + (hintUntil - System.currentTimeMillis())
                + (a == null ? " (keine App)" : " area=" + a.x + "," + a.y + " " + a.width + "x" + a.height);
    }

    static void debugZoom(float z) {
        zoom = Mth.clamp(z, MIN_ZOOM, MAX_ZOOM);
    }

    static void debugPan(double dx, double dz) {
        follow = false;
        centerX += dx;
        centerZ += dz;
    }

    static void debugFollow() {
        follow = true;
    }

    void debugSelectFirstOwn() {
        for (Target t : targets) {
            if (t.own != null) {
                select(t);
                return;
            }
        }
    }

    void debugNewWaypointAt(double wx, double wz) {
        newWaypoint(wx, wz, surfaceY(wx, wz));
    }

    void debugClose() {
        finishEdit();
    }
    // @end-dev
}
