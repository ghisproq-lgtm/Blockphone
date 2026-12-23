package dev.blockphone.client.radar;

import com.mojang.math.Axis;
import dev.blockphone.Blockphone;
import dev.blockphone.api.client.PhoneApp;
import dev.blockphone.api.client.PhoneAppScreen;
import dev.blockphone.api.client.PhoneApps;
import dev.blockphone.api.client.PhoneIcon;
import dev.blockphone.api.client.PhoneUi;
import dev.blockphone.client.radar.SharedLocations.Friend;
import dev.blockphone.client.radar.SharedLocations.Location;
import dev.blockphone.client.radar.SharedLocations.Sharing;
import dev.blockphone.net.RadarPayloads;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Radar: Standort mit Freunden teilen. Eigene Grund-App mit eigenem Aussehen.
 *
 * <p>Seiten: Liste (Reiter "Freunde" = wer mit mir teilt, "Ich teile" = mit wem ich teile),
 * Detailseite einer Person mit Richtungspfeil, Spieler aussuchen, Dauer aussuchen.
 */
public class RadarApp extends PhoneAppScreen {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "radar");

    static final int TEAL = 0xFF14866D;
    private static final int TEAL_LIGHT = 0xFF5ED3B0;
    private static final int SEGMENT_BG = 0xFFE5E5EA;
    private static final int ROW_H = 24;

    /** Wie lange man teilen kann (echte Zeit, Millisekunden). */
    private record Choice(String label, LongSupplier time) {
        Choice(String label, long duration) {
            this(label, () -> duration);
        }

        long duration() { return time.getAsLong(); }
    }

    private static final long MINUTE = 60_000, HOUR = 60 * MINUTE;

    private static final List<Choice> CHOICES = List.of(
            new Choice("radar.blockphone.dur_15m", 15 * MINUTE),
            new Choice("radar.blockphone.dur_1h", HOUR),
            new Choice("radar.blockphone.dur_6h", 6 * HOUR),
            new Choice("radar.blockphone.dur_midnight", SharedLocations::untilMidnight),
            new Choice("radar.blockphone.dur_1d", 24 * HOUR),
            new Choice("radar.blockphone.dur_live", RadarPayloads.LIVE));

    private enum Page { LIST, DETAIL, PICK, DURATION }

    private Page page = Page.LIST;
    private boolean mineTab;
    private UUID selected;
    private String selectedName = "";
    private Page durationBack = Page.PICK;
    private double scroll;

    private static final String[] ICON_PIXELS = {
            // Radarschirm: zwei Ringe, Mitte, Strahl schraeg nach oben rechts, weisser Punkt = Freund
            "..............",
            "....LLLLLL....",
            "..LLDDDDDDLL..",
            "..LDDDDDDDLL..",
            ".LDDDLLLLLDDL.",
            ".LDDLDDDLLWDL.",
            ".LDDLDLLDLDDL.",
            ".LDDLDLLDLDDL.",
            ".LDDLDDDDLDDL.",
            ".LDDDLLLLDDDL.",
            "..LDDDDDDDDL..",
            "..LLDDDDDDLL..",
            "....LLLLLL....",
            "..............",
    };

    /** Meldet die App an (einmal beim Start, aus BuiltinApps). */
    public static void register() {
        PhoneApps.register(PhoneApp.builder(ID)
                .name(Component.literal("Radar"))
                .icon(PhoneIcon.pixelArt(TEAL, ICON_PIXELS, c -> switch (c) {
                    case 'L' -> TEAL_LIGHT;
                    case 'D' -> 0xFF0E5E4C;
                    case 'W' -> PhoneUi.WHITE;
                    default -> 0;
                }))
                .color(TEAL)
                .screen(RadarApp::new)
                .order(45)
                .build());

        // Geteilte Standorte auf der Karte der Maps-App zeigen (nur Leute, die nicht ohnehin
        // in Sichtweite sind, die zeichnet die Karte schon selbst).
        dev.blockphone.api.client.MapMarkers.register(ID, out -> {
            net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
            for (SharedLocations.Location loc : SharedLocations.locations()) {
                if (level != null && level.getPlayerByUUID(loc.player()) != null) continue;
                out.accept(new dev.blockphone.api.client.MapMarker(loc.x(), loc.z(), Component.literal(loc.name()),
                        TEAL, loc.player(), null,
                        net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                                loc.dimension())));
            }
        });
        SharedLocations.setMapOpener(loc -> dev.blockphone.api.client.MapMarkers.showOnMap(loc.x(), loc.z()));
    }

    private static UUID pendingDetail;
    private static String pendingName = "";

    /** Handy mit der Detailseite dieser Person oeffnen (z. B. von einer Markierung auf der Karte aus). */
    public static boolean openDetail(UUID player, String name) {
        pendingDetail = player;
        pendingName = name;
        boolean ok = PhoneApps.open(ID);
        pendingDetail = null;
        return ok;
    }

    // ------------------------------------------------------------ App

    @Override
    protected void init() {
        SharedLocations.refresh();
        if (pendingDetail != null) {
            selected = pendingDetail;
            selectedName = pendingName;
            pendingDetail = null;
            show(Page.DETAIL);
        }
    }

    @Override
    public Component title() {
        return switch (page) {
            case LIST -> Component.literal("Radar");
            case DETAIL -> Component.literal(PhoneUi.fit(selectedName, width - 70));
            case PICK -> Component.translatable("radar.blockphone.share_with_title");
            case DURATION -> Component.translatable("radar.blockphone.how_long");
        };
    }

    @Override
    public int backgroundColor() {
        return PhoneUi.LIST_BG;
    }

    @Override
    public boolean back() {
        switch (page) {
            case DETAIL, PICK -> show(Page.LIST);
            case DURATION -> show(durationBack);
            default -> { return false; }
        }
        return true;
    }

    private void show(Page p) {
        page = p;
        scroll = 0;
    }

    @Override
    public void tick() {
        if (page == Page.DETAIL && SharedLocations.friend(selected) == null) show(Page.LIST); // abgelaufen/abgelehnt
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!SharedLocations.serverSupports()) {
            PhoneUi.text(g, Component.translatable("radar.blockphone.no_server"), x + 8, y + 20, width - 16, PhoneUi.TEXT_GREY);
            return;
        }
        switch (page) {
            case LIST -> renderList(g, mouseX, mouseY, partialTick);
            case DETAIL -> renderDetail(g, mouseX, mouseY, partialTick);
            case PICK -> renderPick(g, mouseX, mouseY);
            case DURATION -> renderDuration(g, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || !SharedLocations.serverSupports()) return false;
        return switch (page) {
            case LIST -> clickList(mx, my);
            case DETAIL -> clickDetail(mx, my);
            case PICK -> clickPick(mx, my);
            case DURATION -> clickDuration(mx, my);
        };
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollY) {
        scroll = Math.max(0, scroll - scrollY * 12);
        return true;
    }

    // ------------------------------------------------------------ Liste

    private int listTop() { return y + 22; }

    private int listBottom() { return bottom() - 24; }

    private void renderList(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Reiter
        int half = (width - 12) / 2;
        PhoneUi.roundedRect(g, x + 6, y + 4, right() - 6, y + 18, 5, SEGMENT_BG);
        int sel = mineTab ? x + 6 + half : x + 6;
        PhoneUi.roundedRect(g, sel + 1, y + 5, sel + half - 1, y + 17, 4, PhoneUi.WHITE);
        center(g, I18n.get("radar.blockphone.tab_friends"), x + 6 + half / 2, y + 7, mineTab ? PhoneUi.TEXT_GREY : PhoneUi.TEXT);
        center(g, I18n.get("radar.blockphone.tab_mine"), x + 6 + half + half / 2, y + 7, mineTab ? PhoneUi.TEXT : PhoneUi.TEXT_GREY);

        int top = listTop(), bot = listBottom();
        List<?> rows = mineTab ? SharedLocations.sharing() : SharedLocations.friends();
        clampScroll(rows.size() * ROW_H, bot - top);
        if (rows.isEmpty()) {
            String empty = mineTab ? I18n.get("radar.blockphone.empty_mine")
                    : I18n.get("radar.blockphone.empty_friends");
            PhoneUi.text(g, Component.literal(empty), x + 10, top + 20, width - 20, PhoneUi.TEXT_GREY);
        }
        enableScissor(g, x, top, right(), bot);
        int ry = top - (int) scroll;
        for (Object o : rows) {
            boolean hover = mouseY >= top && mouseY < bot && inside(mouseX, mouseY, x, ry, width, ROW_H);
            if (o instanceof Friend f) renderFriendRow(g, f, ry, hover, partialTick);
            else if (o instanceof Sharing s) renderSharingRow(g, s, ry, hover, mouseX, mouseY);
            ry += ROW_H;
        }
        disableScissor(g);

        boolean hover = inside(mouseX, mouseY, x + 6, bottom() - 20, width - 12, 16);
        PhoneUi.button(g, x + 6, bottom() - 20, width - 12, 16, I18n.get("radar.blockphone.share_button"), TEAL, hover);
    }

    private void renderFriendRow(GuiGraphics g, Friend f, int ry, boolean hover, float partialTick) {
        PhoneUi.row(g, x, ry, right(), ROW_H, hover);
        head(g, f.player(), x + 4, ry + 5, 14);
        Location loc = f.location();
        if (!f.hidden() && loc != null && loc.online()) { // gleiche Farbe wie der Punkt auf der Locator Bar
            PhoneUi.circle(g, x + 17, ry + 18, 3, PhoneUi.WHITE);
            PhoneUi.circle(g, x + 17, ry + 18, 2, LocatorBar.color(f.player()));
        }
        int nameColor = f.hidden() ? PhoneUi.TEXT_GREY : PhoneUi.TEXT;
        g.drawString(font, PhoneUi.fit(f.name(), width - 44), x + 22, ry + 3, nameColor, false);
        String sub;
        if (f.hidden()) sub = I18n.get("radar.blockphone.hidden_lower");
        else if (loc == null) sub = I18n.get("radar.blockphone.unknown_place");
        else if (!loc.online()) sub = I18n.get("radar.blockphone.offline_ago", SharedLocations.formatDuration(SharedLocations.now() - loc.updated()));
        else {
            double d = SharedLocations.distance(loc);
            sub = d < 0 ? I18n.get("radar.blockphone.in_dim", SharedLocations.dimensionName(loc.dimension())) : SharedLocations.formatDistance(d);
            sub += " · " + (f.live() ? I18n.get("radar.blockphone.live") : I18n.get("radar.blockphone.left", SharedLocations.formatDuration(f.end() - SharedLocations.now())));
        }
        g.drawString(font, PhoneUi.fit(sub, width - 44), x + 22, ry + 13, PhoneUi.TEXT_GREY, false);
        if (loc != null && !f.hidden()) {
            float angle = SharedLocations.relativeAngle(loc, partialTick);
            int cx = right() - 11, cy = ry + ROW_H / 2;
            if (!Float.isNaN(angle)) arrow(g, cx, cy, 7, angle, loc.online() ? TEAL : PhoneUi.GREY);
            else PhoneUi.circle(g, cx, cy, 3, loc.online() ? TEAL : PhoneUi.GREY);
        }
    }

    private void renderSharingRow(GuiGraphics g, Sharing s, int ry, boolean hover, int mouseX, int mouseY) {
        PhoneUi.row(g, x, ry, right(), ROW_H, hover);
        head(g, s.player(), x + 4, ry + 5, 14);
        g.drawString(font, PhoneUi.fit(s.name(), width - 66), x + 22, ry + 3, PhoneUi.TEXT, false);
        String sub = s.live() ? I18n.get("radar.blockphone.live") : I18n.get("radar.blockphone.left", SharedLocations.formatDuration(s.end() - SharedLocations.now()));
        if (!s.online()) sub += " · offline";
        g.drawString(font, PhoneUi.fit(sub, width - 66), x + 22, ry + 13, PhoneUi.TEXT_GREY, false);
        int bx = right() - 36, by = ry + 6;
        PhoneUi.button(g, bx, by, 32, 12, I18n.get("radar.blockphone.stop"), PhoneUi.RED, inside(mouseX, mouseY, bx, by, 32, 12));
    }

    private boolean clickList(double mx, double my) {
        int half = (width - 12) / 2;
        if (inside(mx, my, x + 6, y + 4, width - 12, 14)) {
            boolean mine = mx >= x + 6 + half;
            if (mine != mineTab) {
                mineTab = mine;
                scroll = 0;
            }
            return true;
        }
        if (inside(mx, my, x + 6, bottom() - 20, width - 12, 16)) {
            show(Page.PICK);
            return true;
        }
        int top = listTop(), bot = listBottom();
        if (my < top || my >= bot) return false;
        int index = (int) ((my - top + scroll) / ROW_H);
        if (mineTab) {
            List<Sharing> list = SharedLocations.sharing();
            if (index < 0 || index >= list.size()) return false;
            Sharing s = list.get(index);
            int ry = top - (int) scroll + index * ROW_H;
            if (inside(mx, my, right() - 36, ry + 6, 32, 12)) {
                SharedLocations.stop(s.player());
            } else {
                // Dauer aendern
                selected = s.player();
                selectedName = s.name();
                durationBack = Page.LIST;
                show(Page.DURATION);
            }
            return true;
        }
        List<Friend> list = SharedLocations.friends();
        if (index < 0 || index >= list.size()) return false;
        selected = list.get(index).player();
        selectedName = list.get(index).name();
        show(Page.DETAIL);
        return true;
    }

    // ------------------------------------------------------------ Detailseite

    private void renderDetail(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Friend f = SharedLocations.friend(selected);
        if (f == null) return;
        Location loc = f.location();
        int cx = x + width / 2;
        int ty = y + 4;
        head(g, f.player(), cx - 10, ty, 20);
        ty += 23;
        center(g, PhoneUi.fit(f.name(), width - 10), cx, ty, PhoneUi.TEXT);
        ty += 10;
        String status;
        int statusColor = PhoneUi.TEXT_GREY;
        if (f.hidden()) status = I18n.get("radar.blockphone.hidden");
        else if (loc == null) status = I18n.get("radar.blockphone.unknown_place");
        else if (loc.online()) {
            status = I18n.get("radar.blockphone.live");
            statusColor = TEAL;
        } else status = I18n.get("radar.blockphone.last_seen");
        center(g, status, cx, ty, statusColor);
        ty += 12;

        if (!f.hidden() && loc != null) {
            // Kompass mit Pfeil
            int r = 21, ccy = ty + r;
            PhoneUi.circle(g, cx, ccy, r, PhoneUi.WHITE);
            PhoneUi.circle(g, cx, ccy, r - 2, 0xFFE8F6F1);
            g.fill(cx - 1, ccy - r + 2, cx + 1, ccy - r + 5, PhoneUi.SEPARATOR); // "vorne"-Strich
            float angle = SharedLocations.relativeAngle(loc, partialTick);
            int col = loc.online() ? TEAL : PhoneUi.GREY;
            if (!Float.isNaN(angle)) arrow(g, cx, ccy, 15, angle, col);
            else PhoneUi.circle(g, cx, ccy, 5, col);
            ty += 2 * r + 3;
            double d = SharedLocations.distance(loc);
            String dist = d < 0 ? I18n.get("radar.blockphone.in_dim", SharedLocations.dimensionName(loc.dimension()))
                    : d < 3 ? I18n.get("radar.blockphone.right_here") : I18n.get("radar.blockphone.away", SharedLocations.formatDistance(d));
            center(g, dist, cx, ty, PhoneUi.TEXT);
            ty += 12;

            int lx = x + 8;
            g.drawString(font, I18n.get("radar.blockphone.place", SharedLocations.dimensionName(loc.dimension())), lx, ty, PhoneUi.TEXT_GREY, false);
            ty += 10;
            g.drawString(font, PhoneUi.fit(String.format("X %d  Y %d  Z %d",
                    Math.round(loc.x()), Math.round(loc.y()), Math.round(loc.z())), width - 16), lx, ty, PhoneUi.TEXT, false);
            ty += 10;
            String updated = loc.online() ? I18n.get("radar.blockphone.just_now")
                    : I18n.get("radar.blockphone.ago", SharedLocations.formatDuration(SharedLocations.now() - loc.updated()));
            g.drawString(font, PhoneUi.fit(I18n.get("radar.blockphone.updated", updated), width - 16), lx, ty, PhoneUi.TEXT_GREY, false);
            ty += 10;
            if (!loc.online()) {
                g.drawString(font, PhoneUi.fit("(" + SharedLocations.formatClock(loc.updated()) + ")", width - 16),
                        lx, ty, PhoneUi.TEXT_GREY, false);
                ty += 10;
            }
        } else {
            ty += 8;
            PhoneUi.text(g, Component.translatable(f.hidden()
                    ? "radar.blockphone.hidden_info"
                    : "radar.blockphone.waiting_info"), x + 8, ty, width - 16, PhoneUi.TEXT_GREY);
            ty += 34;
        }
        String left = f.live() ? I18n.get("radar.blockphone.sharing_live")
                : I18n.get("radar.blockphone.sharing_left", SharedLocations.formatDuration(f.end() - SharedLocations.now()));
        g.drawString(font, PhoneUi.fit(left, width - 16), x + 8, ty, PhoneUi.TEXT_GREY, false);

        for (DetailButton b : detailButtons(f)) {
            PhoneUi.button(g, b.x, b.y, b.w, 14, b.label, b.color, inside(mouseX, mouseY, b.x, b.y, b.w, 14));
        }
    }

    private record DetailButton(int x, int y, int w, String label, int color, Runnable action) {}

    private List<DetailButton> detailButtons(Friend f) {
        List<DetailButton> list = new ArrayList<>();
        int bw = (width - 16) / 2;
        int by = bottom() - 18;
        list.add(new DetailButton(x + 6, by, bw, f.hidden() ? I18n.get("radar.blockphone.show") : I18n.get("radar.blockphone.hide"), PhoneUi.GREY,
                () -> SharedLocations.setHidden(f.player(), !f.hidden())));
        list.add(new DetailButton(x + 10 + bw, by, bw, I18n.get("radar.blockphone.decline"), PhoneUi.RED, () -> {
            SharedLocations.decline(f.player());
            show(Page.LIST);
        }));
        by -= 17;
        if (SharedLocations.hasMap() && f.location() != null && !f.hidden() && SharedLocations.distance(f.location()) >= 0) {
            Location loc = f.location();
            list.add(new DetailButton(x + 6, by, width - 12, I18n.get("radar.blockphone.show_on_map"), PhoneUi.BLUE,
                    () -> SharedLocations.showOnMap(loc)));
            by -= 17;
        }
        if (SharedLocations.sharingWith(f.player()) == null) {
            list.add(new DetailButton(x + 6, by, width - 12, I18n.get("radar.blockphone.share_mine"), TEAL, () -> {
                durationBack = Page.DETAIL;
                page = Page.DURATION;
            }));
        }
        return list;
    }

    private boolean clickDetail(double mx, double my) {
        Friend f = SharedLocations.friend(selected);
        if (f == null) return false;
        for (DetailButton b : detailButtons(f)) {
            if (inside(mx, my, b.x, b.y, b.w, 14)) {
                b.action.run();
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------ Spieler aussuchen

    private List<PlayerInfo> others() {
        List<PlayerInfo> list = new ArrayList<>();
        if (minecraft.getConnection() == null || minecraft.player == null) return list;
        for (PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
            if (!info.getProfile().getId().equals(minecraft.player.getUUID())) list.add(info);
        }
        list.sort((a, b) -> a.getProfile().getName().compareToIgnoreCase(b.getProfile().getName()));
        return list;
    }

    private void renderPick(GuiGraphics g, int mouseX, int mouseY) {
        List<PlayerInfo> list = others();
        int top = y + 4, bot = bottom();
        if (list.isEmpty()) {
            PhoneUi.text(g, Component.translatable("radar.blockphone.nobody_online"), x + 10, top + 20, width - 20, PhoneUi.TEXT_GREY);
            return;
        }
        clampScroll(list.size() * ROW_H, bot - top);
        enableScissor(g, x, top, right(), bot);
        int ry = top - (int) scroll;
        for (PlayerInfo info : list) {
            boolean hover = mouseY >= top && inside(mouseX, mouseY, x, ry, width, ROW_H);
            PhoneUi.row(g, x, ry, right(), ROW_H, hover);
            PlayerFaceRenderer.draw(g, info.getSkin(), x + 4, ry + 5, 14);
            g.drawString(font, PhoneUi.fit(info.getProfile().getName(), width - 30), x + 22, ry + 3, PhoneUi.TEXT, false);
            Sharing s = SharedLocations.sharingWith(info.getProfile().getId());
            String sub = s == null ? I18n.get("radar.blockphone.tap_to_share")
                    : s.live() ? I18n.get("radar.blockphone.already_live") : I18n.get("radar.blockphone.already");
            g.drawString(font, PhoneUi.fit(sub, width - 30), x + 22, ry + 13, PhoneUi.TEXT_GREY, false);
            ry += ROW_H;
        }
        disableScissor(g);
    }

    private boolean clickPick(double mx, double my) {
        List<PlayerInfo> list = others();
        int top = y + 4;
        if (my < top) return false;
        int index = (int) ((my - top + scroll) / ROW_H);
        if (index < 0 || index >= list.size()) return false;
        selected = list.get(index).getProfile().getId();
        selectedName = list.get(index).getProfile().getName();
        durationBack = Page.PICK;
        show(Page.DURATION);
        return true;
    }

    // ------------------------------------------------------------ Dauer aussuchen

    private int choiceTop() { return y + 18; }

    private void renderDuration(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, PhoneUi.fit(I18n.get("radar.blockphone.share_with", selectedName), width - 12), x + 6, y + 5, PhoneUi.TEXT, false);
        int ry = choiceTop();
        for (Choice c : CHOICES) {
            boolean hover = inside(mouseX, mouseY, x, ry, width, 18);
            PhoneUi.row(g, x, ry, right(), 18, hover);
            boolean live = c.duration() == RadarPayloads.LIVE;
            g.drawString(font, PhoneUi.fit(I18n.get(c.label()), width - 14), x + 8, ry + 5, live ? TEAL : PhoneUi.TEXT, false);
            ry += 18;
        }
        PhoneUi.text(g, Component.translatable("radar.blockphone.real_time"),
                x + 8, ry + 6, width - 16, PhoneUi.TEXT_GREY);
        Sharing s = SharedLocations.sharingWith(selected);
        if (s != null) {
            int by = bottom() - 20;
            PhoneUi.button(g, x + 6, by, width - 12, 16, I18n.get("radar.blockphone.stop_sharing"), PhoneUi.RED,
                    inside(mouseX, mouseY, x + 6, by, width - 12, 16));
        }
    }

    private boolean clickDuration(double mx, double my) {
        int ry = choiceTop();
        for (Choice c : CHOICES) {
            if (inside(mx, my, x, ry, width, 18)) {
                SharedLocations.share(selected, c.duration());
                mineTab = true;
                show(Page.LIST);
                return true;
            }
            ry += 18;
        }
        if (SharedLocations.sharingWith(selected) != null && inside(mx, my, x + 6, bottom() - 20, width - 12, 16)) {
            SharedLocations.stop(selected);
            mineTab = true;
            show(Page.LIST);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ Zeichnen

    private void clampScroll(int content, int visible) {
        scroll = Math.max(0, Math.min(scroll, Math.max(0, content - visible)));
    }

    private void center(GuiGraphics g, String text, int cx, int ty, int color) {
        g.drawString(font, text, cx - font.width(text) / 2, ty, color, false);
    }

    /** Skin-Kopf: aus der Spielerliste, sonst der Standard-Skin. */
    private void head(GuiGraphics g, UUID id, int hx, int hy, int size) {
        PlayerFaceRenderer.draw(g, dev.blockphone.client.PlayerHeads.skin(id), hx, hy, size);
    }

    /** Pfeil um (cx, cy), size = halbe Laenge, angle in Grad (0 = nach oben = geradeaus). */
    static void arrow(GuiGraphics g, int cx, int cy, int size, float angle, int color) {
        g.pose().pushPose();
//? if >=26.4 {
/*        g.pose().translate(cx, cy);
        g.pose().rotate((float) Math.toRadians(angle));
*///?} else {
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
//?}
        // Spitze: Dreieck aus Zeilen
        int headLen = Math.max(3, size * 6 / 10);
        int headHalf = Math.max(2, size * 6 / 10);
        for (int i = 0; i < headLen; i++) {
            int half = Math.max(1, (i + 1) * headHalf / headLen);
            g.fill(-half, -size + i, half, -size + i + 1, color);
        }
        // Schaft
        int shaft = Math.max(1, size / 5);
        g.fill(-shaft, -size + headLen, shaft, size, color);
        g.pose().popPose();
    }
}
