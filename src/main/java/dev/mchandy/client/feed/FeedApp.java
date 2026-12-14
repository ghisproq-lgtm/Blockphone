package dev.mchandy.client.feed;

import dev.mchandy.MCHandy;
import dev.mchandy.api.client.GameClock;
import dev.mchandy.api.client.PhoneApp;
import dev.mchandy.api.client.PhoneAppScreen;
import dev.mchandy.api.client.PhoneApps;
import dev.mchandy.api.client.PhoneUi;
import dev.mchandy.client.PhoneScreen;
import dev.mchandy.client.Photos;
import dev.mchandy.net.FeedPayloads;
import dev.mchandy.net.FeedPayloads.Comment;
import dev.mchandy.net.FeedPayloads.Post;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Blockfeed: Fotos vom Handy posten, Herzen geben, kommentieren.
 *
 * <p>Seiten: FEED (alle Beitraege untereinander), VIEW (ein Foto ueber den ganzen Bildschirm, Mausrad =
 * naechstes), COMMENTS, PROFILE (alle Fotos eines Spielers), PICK (Foto aussuchen), NEW (Text dazu und posten).
 * Die Daten kommen aus {@link FeedClient}, entschieden wird alles auf dem Server (FeedManager).
 */
public final class FeedApp extends PhoneAppScreen {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "blockfeed");
    private static final ResourceLocation CAMERA = ResourceLocation.fromNamespaceAndPath(MCHandy.MOD_ID, "camera");
    private static final int COLOR = 0xFF14B8A6;
    private static final int BAR = 20, HEAD_ROW = 17, ACTIONS = 15, LINE = 10, GAP = 2, COLS = 3;
    private static final int REFRESH_TICKS = 300;

    private static final String[] HEART = {
            ".##.##.",
            "#######",
            "#######",
            ".#####.",
            "..###..",
            "...#..."};
    private static final String[] HEART_EMPTY = {
            ".##.##.",
            "#..#..#",
            "#.....#",
            ".#...#.",
            "..#.#..",
            "...#..."};
    private static final String[] BUBBLE = {
            ".#######.",
            "#.......#",
            "#.......#",
            "#.......#",
            "#.......#",
            ".##.####.",
            ".#.#.....",
            ".##......"};
    private static final String[] HOUSE = {
            "....#....",
            "...###...",
            "..#####..",
            ".#######.",
            "#########",
            ".#######.",
            ".###.###.",
            ".###.###."};

    enum Page { FEED, VIEW, COMMENTS, PROFILE, PICK, NEW }

    /** Fuer den Testlauf: die zuletzt geoeffnete App. */
    static FeedApp open;

    private Page page = Page.FEED;
    /** Wohin VIEW und COMMENTS zurueckgehen. */
    private Page viewFrom = Page.FEED, commentsFrom = Page.FEED;
    private int scroll, feedScroll, profileScroll, ticks;
    private int post;
    private UUID profile;
    private String profileName = "";
    private File photo;
    private String caption = "", draft = "";
    private EditBox input;
    /** Wartet auf den zweiten Klick: -1 = Beitrag, sonst Kommentar-ID, 0 = nichts. */
    private int confirm;
    private long confirmAt;
    private boolean jumpToEnd;
    /** Doppelklick auf das grosse Foto und das Herz, das dann kurz erscheint. */
    private long lastClick, heartAt;

    /** Klickflaechen der zuletzt gezeichneten Seite, in Handy-Pixeln. */
    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    /** Meldet die App an (einmal beim Start, aus BuiltinApps). */
    public static void register() {
        PhoneApps.register(PhoneApp.builder(ID)
                .name(Component.literal("Blockfeed"))
                .icon(FeedApp::icon)
                .color(COLOR)
                .screen(FeedApp::new)
                .order(42)
                .build());
    }

    /** Zwei gestapelte Fotos mit Herz. */
    private static void icon(GuiGraphics g, int ix, int iy, int size, boolean hovered) {
        PhoneUi.roundedRect(g, ix, iy, ix + size, iy + size, size / 5, hovered ? PhoneUi.brighter(COLOR) : COLOR);
        int p = Math.max(1, size / 14);
        int w = 10 * p, x0 = ix + (size - w) / 2, y0 = iy + (size - w) / 2;
        g.fill(x0 + p, y0 - p, x0 + w + p, y0 + w - p, 0xFF9FE5DC);
        g.fill(x0 - p, y0 + p, x0 + w - p, y0 + w + p, PhoneUi.WHITE);
        PhoneUi.pixelGrid(g, x0 - p + (w - 7 * p) / 2, y0 + p + (w - 6 * p) / 2, p, HEART, c -> c == '#' ? PhoneUi.PINK : 0);
    }

    // ------------------------------------------------------------ Seiten wechseln

    @Override
    protected void init() {
        open = this;
        FeedClient.refresh();
        build();
    }

    private void show(Page next) {
        if (page == Page.FEED) feedScroll = scroll;
        if (page == Page.PROFILE) profileScroll = scroll;
        page = next;
        scroll = next == Page.FEED ? feedScroll : next == Page.PROFILE ? profileScroll : 0;
        confirm = 0;
        hits.clear();
        build();
    }

    /** Textfeld der Seite neu anlegen (Text bleibt erhalten). */
    private void build() {
        if (input != null) removeWidget(input);
        input = null;
        if (page == Page.COMMENTS) {
            input = field(bottom() - 15, width - 36, FeedPayloads.MAX_COMMENT, "feed.mchandy.comment_hint", draft);
            input.setResponder(s -> draft = s);
        } else if (page == Page.NEW) {
            input = field(bottom() - 36, width - 18, FeedPayloads.MAX_CAPTION, "feed.mchandy.caption_hint", caption);
            input.setResponder(s -> caption = s);
        }
        if (input != null) setFocused(input);
    }

    private EditBox field(int fy, int w, int max, String hint, String text) {
        EditBox box = addWidget(new EditBox(font, x + 9, fy, w, 10, Component.translatable(hint)));
        box.setBordered(false);
        box.setTextShadow(false);
        box.setTextColor(PhoneUi.TEXT);
        box.setMaxLength(max);
        box.setHint(Component.translatable(hint));
        box.setValue(text);
        return box;
    }

    private void view(int id) {
        viewFrom = page;
        post = id;
        show(Page.VIEW);
    }

    private void comments(int id) {
        commentsFrom = page;
        if (post != id) draft = "";
        post = id;
        jumpToEnd = true;
        FeedClient.openComments(id);
        show(Page.COMMENTS);
    }

    private void profile(UUID id, String name) {
        profile = id;
        profileName = name;
        profileScroll = 0;
        show(Page.PROFILE);
        scroll = 0;
    }

    private void pick() {
        Photos.changed(); // neue Fotos mitnehmen
        show(Page.PICK);
    }

    @Override
    public boolean back() {
        switch (page) {
            case VIEW -> show(viewFrom);
            case COMMENTS -> show(commentsFrom);
            case PROFILE, PICK -> show(Page.FEED);
            case NEW -> show(Page.PICK);
            default -> { return false; }
        }
        return true;
    }

    @Override
    public Component title() {
        return switch (page) {
            case COMMENTS -> Component.translatable("feed.mchandy.comments");
            case PROFILE -> Component.literal(profileName);
            case PICK, NEW -> Component.translatable("feed.mchandy.new_post");
            case VIEW -> {
                Post p = FeedClient.post(post);
                yield p == null ? super.title() : Component.literal(p.name());
            }
            default -> super.title();
        };
    }

    @Override
    public int backgroundColor() {
        return page == Page.VIEW ? PhoneUi.BLACK : PhoneUi.WHITE;
    }

    @Override
    public void tick() {
        ticks++;
        if (confirm != 0 && System.currentTimeMillis() - confirmAt > 3000) confirm = 0;
        if (ticks % REFRESH_TICKS == 0 && (page == Page.FEED || page == Page.PROFILE) && PhoneApps.isOpen(ID)) FeedClient.refresh();
        if (page == Page.NEW && FeedClient.sending() == FeedClient.Sending.DONE) {
            FeedClient.forgetSending();
            caption = "";
            photo = null;
            show(Page.FEED);
            scroll = 0;
        }
        // Beitrag wurde geloescht, waehrend er offen war
        if ((page == Page.VIEW || page == Page.COMMENTS) && FeedClient.loaded() && FeedClient.post(post) == null) {
            if (page == Page.COMMENTS && commentsFrom == Page.VIEW) show(viewFrom);
            else back();
        }
    }

    // ------------------------------------------------------------ Eingabe

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (inside(mouseX, mouseY, h.x, h.y, h.w, h.h)) {
                h.action.run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (page == Page.VIEW) {
            next(scrollY < 0 ? 1 : -1);
            return true;
        }
        scroll = Math.max(0, scroll - (int) (scrollY * (page == Page.FEED ? 24 : 14))); // Ende: beim Zeichnen
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (page == Page.COMMENTS) sendComment();
            else if (page == Page.NEW) publish();
            else return false;
            return true;
        }
        if (page == Page.VIEW && (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP)) {
            next(key == GLFW.GLFW_KEY_DOWN ? 1 : -1);
            return true;
        }
        return false;
    }

    /** In der grossen Ansicht zum naechsten oder vorigen Beitrag (im Profil nur die des Spielers). */
    private void next(int step) {
        List<Post> list = viewFrom == Page.PROFILE ? FeedClient.postsOf(profile) : FeedClient.posts();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id() != post) continue;
            int n = Mth.clamp(i + step, 0, list.size() - 1);
            post = list.get(n).id();
            confirm = 0;
            heartAt = 0;
            return;
        }
    }

    private void sendComment() {
        if (input == null || input.getValue().isBlank()) return;
        FeedClient.send(new FeedPayloads.Write(post, input.getValue().strip()));
        input.setValue("");
        jumpToEnd = true;
    }

    private void publish() {
        if (photo == null || !photo.exists()) return;
        FeedClient.forgetSending();
        FeedClient.upload(photo, caption.strip());
    }

    /** Zweimal klicken zum Loeschen: true beim zweiten Klick. */
    private boolean confirmed(int what) {
        if (confirm == what) {
            confirm = 0;
            return true;
        }
        confirm = what;
        confirmAt = System.currentTimeMillis();
        return false;
    }

    // ------------------------------------------------------------ Zeichnen

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        if (!FeedClient.supported() || !FeedClient.enabled()) {
            message(g, "feed.mchandy.off");
            return;
        }
        switch (page) {
            case FEED -> renderFeed(g, mouseX, mouseY);
            case VIEW -> renderView(g, mouseX, mouseY);
            case COMMENTS -> renderComments(g, mouseX, mouseY);
            case PROFILE -> renderProfile(g, mouseX, mouseY);
            case PICK -> renderPick(g, mouseX, mouseY);
            case NEW -> renderNew(g, mouseX, mouseY);
        }
    }

    private void message(GuiGraphics g, String key) {
        PhoneUi.text(g, Component.translatable(key), x + 8, y + 10, width - 16, PhoneUi.TEXT_GREY);
    }

    private void hit(int hx, int hy, int w, int h, Runnable action) {
        hits.add(new Hit(hx, hy, w, h, action));
    }

    /** Klickflaeche in einer Liste, oben und unten am sichtbaren Bereich abgeschnitten. */
    private void listHit(int hx, int hy, int w, int h, int listBottom, Runnable action) {
        int top = Math.max(y, hy), end = Math.min(listBottom, hy + h);
        if (end > top) hit(hx, top, w, end - top, action);
    }

    private void limitScroll(int contentHeight, int viewHeight) {
        scroll = Mth.clamp(scroll, 0, Math.max(0, contentHeight - viewHeight));
    }

    private void head(GuiGraphics g, UUID id, int hx, int hy, int size) {
        PlayerFaceRenderer.draw(g, dev.mchandy.client.PlayerHeads.skin(id), hx, hy, size);
    }

    /** Leiste unten: Startseite, neuer Beitrag, eigenes Profil. */
    private void renderBar(GuiGraphics g, int mouseX, int mouseY) {
        int by = bottom() - BAR, third = width / 3;
        g.fill(x, by, right(), by + 1, PhoneUi.SEPARATOR);
        boolean feed = page == Page.FEED;
        PhoneUi.pixelGrid(g, x + third / 2 - 4, by + 6, 1, HOUSE, c -> c == '#' ? (feed ? COLOR : PhoneUi.GREY) : 0);
        int cx = x + width / 2;
        boolean hover = inside(mouseX, mouseY, cx - 12, by + 1, 24, BAR - 1);
        PhoneUi.roundedRect(g, cx - 11, by + 4, cx + 11, by + 17, 4, hover ? PhoneUi.brighter(COLOR) : COLOR);
        g.fill(cx - 3, by + 10, cx + 3, by + 11, PhoneUi.WHITE);
        g.fill(cx - 1, by + 8, cx + 1, by + 13, PhoneUi.WHITE);
        if (minecraft.player == null) return;
        UUID me = minecraft.player.getUUID();
        int hx = right() - third / 2 - 5;
        if (page == Page.PROFILE && me.equals(profile)) g.fill(hx - 1, by + 4, hx + 11, by + 16, COLOR);
        head(g, me, hx, by + 5, 10);
        hit(x, by, third, BAR, () -> {
            if (page == Page.FEED) {
                scroll = 0;
                FeedClient.refresh();
            } else {
                show(Page.FEED);
            }
        });
        hit(x + third, by, width - 2 * third, BAR, this::pick);
        hit(right() - third, by, third, BAR, () -> profile(me, minecraft.player.getGameProfile().getName()));
    }

    // ---------------- alle Beitraege

    private int photoH() {
        return width * 11 / 10;
    }

    private List<FormattedCharSequence> captionLines(Post p) {
        if (p.caption().isEmpty()) return List.of();
        List<FormattedCharSequence> lines = font.split(Component.literal(p.caption()), width - 12);
        return lines.size() > 3 ? lines.subList(0, 3) : lines;
    }

    private void renderFeed(GuiGraphics g, int mouseX, int mouseY) {
        int end = bottom() - BAR;
        List<Post> posts = FeedClient.posts();
        if (posts.isEmpty()) {
            message(g, FeedClient.loaded() ? "feed.mchandy.empty" : "feed.mchandy.loading");
            renderBar(g, mouseX, mouseY);
            return;
        }
        int total = 0;
        for (Post p : posts) total += cardH(p);
        limitScroll(total, end - y);
        enableScissor(g, x, y, right(), end);
        int cy = y - scroll;
        for (Post p : posts) {
            int h = cardH(p);
            if (cy + h > y && cy < end) renderCard(g, p, cy, end, mouseX, mouseY);
            cy += h;
            if (cy >= end) break;
        }
        disableScissor(g);
        renderBar(g, mouseX, mouseY);
    }

    private int cardH(Post p) {
        return HEAD_ROW + photoH() + ACTIONS + captionLines(p).size() * LINE + 6;
    }

    private void renderCard(GuiGraphics g, Post p, int cy, int end, int mouseX, int mouseY) {
        String stamp = GameClock.shortStamp(p.time());
        head(g, p.author(), x + 5, cy + 3, 11);
        g.drawString(font, PhoneUi.fit(p.name(), width - 34 - font.width(stamp)), x + 20, cy + 5, PhoneUi.TEXT, false);
        g.drawString(font, stamp, right() - 6 - font.width(stamp), cy + 5, PhoneUi.TEXT_GREY, false);
        listHit(x, cy, width, HEAD_ROW, end, () -> profile(p.author(), p.name()));

        int py = cy + HEAD_ROW;
        Photos.Image img = FeedClient.image(p.id(), false);
        if (img == null) g.fill(x, py, right(), py + photoH(), PhoneUi.HOVER);
        else PhoneScreen.blitFit(g, img, x, py, width, photoH(), true);
        listHit(x, py, width, photoH(), end, () -> view(p.id()));

        int ay = py + photoH() + 4;
        int next = likes(g, p, x + 6, ay, PhoneUi.TEXT, end);
        bubble(g, p, next + 10, ay, PhoneUi.TEXT, end);
        int ty = py + photoH() + ACTIONS + 1;
        for (FormattedCharSequence line : captionLines(p)) {
            g.drawString(font, line, x + 6, ty, PhoneUi.TEXT, false);
            ty += LINE;
        }
        g.fill(x, cy + cardH(p) - 1, right(), cy + cardH(p), PhoneUi.SEPARATOR);
    }

    /** Herz mit Anzahl, gibt das rechte Ende zurueck. */
    private int likes(GuiGraphics g, Post p, int hx, int hy, int color, int end) {
        PhoneUi.pixelGrid(g, hx, hy, 1, p.liked() ? HEART : HEART_EMPTY, c -> c == '#' ? (p.liked() ? PhoneUi.PINK : color) : 0);
        String n = Integer.toString(p.likes());
        g.drawString(font, n, hx + 11, hy - 1, color, false);
        int w = 11 + font.width(n);
        listHit(hx - 5, hy - 4, w + 8, 14, end, () -> FeedClient.like(p, !p.liked()));
        return hx + w;
    }

    private void bubble(GuiGraphics g, Post p, int bx, int by, int color, int end) {
        PhoneUi.pixelGrid(g, bx, by - 1, 1, BUBBLE, c -> c == '#' ? color : 0);
        String n = Integer.toString(p.comments());
        g.drawString(font, n, bx + 13, by - 1, color, false);
        listHit(bx - 5, by - 4, 12 + font.width(n) + 10, 14, end, () -> comments(p.id()));
    }

    // ---------------- ein Foto gross

    private void renderView(GuiGraphics g, int mouseX, int mouseY) {
        Post p = FeedClient.post(post);
        if (p == null) return;
        List<FormattedCharSequence> lines = captionLines(p);
        int textH = lines.size() * LINE + ACTIONS + 6;
        int end = bottom() - textH;
        Photos.Image img = FeedClient.image(p.id(), false);
        if (img != null) PhoneScreen.blitFit(g, img, x, y, width, end - y - 3, false);
        hit(x, y, width, end - y, () -> {
            long now = System.currentTimeMillis();
            if (now - lastClick < 350) {
                FeedClient.like(p, true);
                heartAt = now;
                lastClick = 0;
            } else {
                lastClick = now;
            }
        });
        if (System.currentTimeMillis() - heartAt < 700) {
            PhoneUi.pixelGrid(g, x + width / 2 - 21, (y + end) / 2 - 18, 6, HEART, c -> c == '#' ? PhoneUi.PINK : 0);
        }
        int ty = end;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, x + 6, ty, PhoneUi.WHITE, false);
            ty += LINE;
        }
        int ay = bottom() - ACTIONS + 1;
        int next = likes(g, p, x + 6, ay, PhoneUi.WHITE, bottom());
        bubble(g, p, next + 10, ay, PhoneUi.WHITE, bottom());
        if (p.mayDelete()) {
            String label = I18n.get(confirm == -1 ? "feed.mchandy.really" : "feed.mchandy.delete");
            int w = font.width(label);
            g.drawString(font, label, right() - 6 - w, ay - 1, PhoneUi.RED, false);
            hit(right() - 10 - w, ay - 5, w + 10, 15, () -> {
                if (confirmed(-1)) FeedClient.send(new FeedPayloads.Delete(p.id(), 0));
            });
        }
    }

    // ---------------- Kommentare

    private void renderComments(GuiGraphics g, int mouseX, int mouseY) {
        int end = bottom() - 23;
        List<Comment> list = FeedClient.comments(post);
        if (list == null || list.isEmpty()) {
            message(g, list == null ? "feed.mchandy.loading" : "feed.mchandy.no_comments");
        } else {
            List<List<FormattedCharSequence>> texts = new ArrayList<>();
            int total = 4;
            for (Comment c : list) {
                List<FormattedCharSequence> lines = font.split(Component.literal(c.text()), width - 27);
                texts.add(lines);
                total += 18 + lines.size() * LINE;
            }
            if (jumpToEnd) {
                scroll = total;
                jumpToEnd = false;
            }
            limitScroll(total, end - y);
            enableScissor(g, x, y, right(), end);
            int cy = y + 4 - scroll;
            for (int i = 0; i < list.size(); i++) {
                Comment c = list.get(i);
                head(g, c.author(), x + 5, cy, 12);
                String del = confirm == c.id() ? I18n.get("feed.mchandy.really") : "x";
                String stamp = GameClock.shortStamp(c.time());
                int rx = right() - 6;
                if (c.mayDelete()) {
                    int w = font.width(del);
                    g.drawString(font, del, rx - w, cy, confirm == c.id() ? PhoneUi.RED : PhoneUi.GREY, false);
                    listHit(rx - w - 3, cy - 2, w + 8, 12, end, () -> {
                        if (confirmed(c.id())) FeedClient.send(new FeedPayloads.Delete(post, c.id()));
                    });
                    rx -= w + 4;
                }
                if (confirm != c.id()) {
                    g.drawString(font, stamp, rx - font.width(stamp), cy, PhoneUi.TEXT_GREY, false);
                    rx -= font.width(stamp) + 4;
                }
                g.drawString(font, PhoneUi.fit(c.name(), rx - x - 21), x + 21, cy, PhoneUi.TEXT_GREY, false);
                int ty = cy + 11;
                for (FormattedCharSequence line : texts.get(i)) {
                    g.drawString(font, line, x + 21, ty, PhoneUi.TEXT, false);
                    ty += LINE;
                }
                cy = ty + 7;
            }
            disableScissor(g);
        }
        PhoneUi.roundedRect(g, x + 4, bottom() - 19, right() - 24, bottom() - 3, 6, PhoneUi.HOVER);
        boolean ready = !draft.isBlank();
        PhoneUi.circle(g, right() - 12, bottom() - 11, 7, ready ? COLOR : PhoneUi.SEPARATOR);
        PhoneUi.pixelGrid(g, right() - 15, bottom() - 14, 1, new String[] {"..#..", ".###.", "#.#.#", "..#..", "..#..", "..#.."},
                c -> c == '#' ? PhoneUi.WHITE : 0);
        hit(right() - 21, bottom() - 20, 18, 18, this::sendComment);
    }

    // ---------------- Profil

    private void renderProfile(GuiGraphics g, int mouseX, int mouseY) {
        int end = bottom() - BAR, top = 38;
        List<Post> list = FeedClient.postsOf(profile);
        int cw = (width - GAP * (COLS + 1)) / COLS, ch = cw * 4 / 3;
        int rows = (list.size() + COLS - 1) / COLS;
        limitScroll(top + rows * (ch + GAP) + GAP, end - y);
        enableScissor(g, x, y, right(), end);
        int py = y - scroll;
        head(g, profile, x + 8, py + 5, 24);
        int hearts = 0;
        for (Post p : list) hearts += p.likes();
        g.drawString(font, I18n.get(list.size() == 1 ? "feed.mchandy.post_count_one" : "feed.mchandy.post_count", list.size()),
                x + 40, py + 8, PhoneUi.TEXT, false);
        PhoneUi.pixelGrid(g, x + 40, py + 21, 1, HEART, c -> c == '#' ? PhoneUi.PINK : 0);
        g.drawString(font, Integer.toString(hearts), x + 51, py + 20, PhoneUi.TEXT_GREY, false);
        if (list.isEmpty()) {
            PhoneUi.text(g, Component.translatable("feed.mchandy.no_posts"), x + 8, py + top + 6, width - 16, PhoneUi.TEXT_GREY);
        }
        for (int i = 0; i < list.size(); i++) {
            int px = x + GAP + i % COLS * (cw + GAP), iy = py + top + GAP + i / COLS * (ch + GAP);
            if (iy + ch < y || iy > end) continue;
            Post p = list.get(i);
            Photos.Image img = FeedClient.image(p.id(), true);
            if (img == null) g.fill(px, iy, px + cw, iy + ch, PhoneUi.HOVER);
            else PhoneScreen.blitFit(g, img, px, iy, cw, ch, true);
            if (mouseY < end && inside(mouseX, mouseY, px, iy, cw, ch)) g.fill(px, iy, px + cw, iy + ch, 0x30FFFFFF);
            listHit(px, iy, cw, ch, end, () -> view(p.id()));
        }
        disableScissor(g);
        renderBar(g, mouseX, mouseY);
    }

    // ---------------- neuer Beitrag

    private void renderPick(GuiGraphics g, int mouseX, int mouseY) {
        List<File> files = Photos.list();
        if (files.isEmpty()) {
            message(g, "feed.mchandy.no_photos");
            boolean hover = inside(mouseX, mouseY, x + 8, y + 60, width - 16, 18);
            PhoneUi.button(g, x + 8, y + 60, width - 16, 18, I18n.get("feed.mchandy.open_camera"), COLOR, hover);
            hit(x + 8, y + 60, width - 16, 18, () -> openApp(CAMERA));
            return;
        }
        g.drawString(font, I18n.get("feed.mchandy.pick"), x + 6, y + 3, PhoneUi.TEXT_GREY, false);
        int top = y + 15;
        int cw = (width - GAP * (COLS + 1)) / COLS, ch = cw * 4 / 3;
        int rows = (files.size() + COLS - 1) / COLS;
        limitScroll(rows * (ch + GAP) + GAP, bottom() - top);
        enableScissor(g, x, top, right(), bottom());
        for (int i = 0; i < files.size(); i++) {
            int px = x + GAP + i % COLS * (cw + GAP), py = top + GAP + i / COLS * (ch + GAP) - scroll;
            if (py + ch < top || py > bottom()) continue;
            File f = files.get(i);
            Photos.Image img = Photos.thumb(f);
            if (img == null) g.fill(px, py, px + cw, py + ch, PhoneUi.HOVER);
            else PhoneScreen.blitFit(g, img, px, py, cw, ch, true);
            if (mouseY >= top && inside(mouseX, mouseY, px, py, cw, ch)) g.fill(px, py, px + cw, py + ch, 0x30FFFFFF);
            int hy = Math.max(top, py);
            if (py + ch > hy) hit(px, hy, cw, py + ch - hy, () -> {
                photo = f;
                FeedClient.forgetSending();
                show(Page.NEW);
            });
        }
        disableScissor(g);
    }

    private void renderNew(GuiGraphics g, int mouseX, int mouseY) {
        if (photo == null) return;
        int end = bottom() - 56;
        Photos.Image img = Photos.full(photo);
        if (img == null) img = Photos.thumb(photo);
        if (img != null) PhoneScreen.blitFit(g, img, x + 6, y + 2, width - 12, end - y, false);

        FeedClient.Sending s = FeedClient.sending();
        String error = s == FeedClient.Sending.FAILED ? "feed.mchandy.failed" : s == FeedClient.Sending.TOO_FAST ? "feed.mchandy.too_fast" : null;
        if (error != null) g.drawString(font, PhoneUi.fit(I18n.get(error), width - 12), x + 6, bottom() - 51, PhoneUi.RED, false);

        PhoneUi.roundedRect(g, x + 4, bottom() - 40, right() - 4, bottom() - 24, 6, PhoneUi.HOVER);
        boolean busy = s == FeedClient.Sending.RUNNING;
        boolean hover = !busy && inside(mouseX, mouseY, x + 4, bottom() - 20, width - 8, 17);
        PhoneUi.button(g, x + 4, bottom() - 20, width - 8, 17, I18n.get(busy ? "feed.mchandy.sending" : "feed.mchandy.post"),
                busy ? PhoneUi.GREY : COLOR, hover);
        hit(x + 4, bottom() - 20, width - 8, 17, this::publish);
    }

    // ------------------------------------------------------------ fuer den Testlauf

    Page debugPage() { return page; }

    void debugPost(File f, String text) {
        photo = f;
        caption = text;
        show(Page.NEW);
    }

    void debugView(int id) { view(id); }

    void debugComments(int id) { comments(id); }

    void debugProfile(UUID id, String name) { profile(id, name); }

    void debugPick() { pick(); }

    /** Klick in die Mitte der i-ten Klickflaeche, negativ = von hinten gezaehlt. */
    void debugClick(int i) {
        Hit h = hits.get(i < 0 ? hits.size() + i : i);
        mouseClicked(h.x + h.w / 2.0, h.y + h.h / 2.0, 0);
    }
}
