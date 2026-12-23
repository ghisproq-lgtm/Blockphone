package dev.blockphone.client.games;

import dev.blockphone.Blockphone;
import dev.blockphone.api.client.PhoneApp;
import dev.blockphone.api.client.PhoneAppScreen;
import dev.blockphone.api.client.PhoneApps;
import dev.blockphone.api.client.PhoneUi;
import dev.blockphone.client.PhoneSettings;
import dev.blockphone.net.GamesPayloads;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Spiele-App (Grund-App): Startseite mit drei kleinen Spielen, Pause, Neustart, "Vorbei" mit Punkten
 * und eine Bestenliste vom Server.
 *
 * <p>Die Spiele bleiben im Speicher, solange man auf dem Server/in der Welt ist. Wird das Handy
 * geschlossen, pausiert das laufende Spiel automatisch; gerechnet wird nur, solange die App offen ist.
 * Solange die App offen ist, ist das Handy ein Minecraft-Menue: Tasten bewegen den Spieler nicht.
 */
public class GamesApp extends PhoneAppScreen {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "games");
    static final int COLOR = 0xFF6A3FB5;
    private static final String SOUND_KEY = "games_sound";

    enum Page { MENU, PLAY, BOARD }

    /** Ein Spiel pro Sorte, damit jedes fuer sich pausiert bleiben kann. */
    private static final Game[] games = new Game[GameKind.values().length];
    private static GameKind current;
    private static Page lastPage = Page.MENU;
    private static GameKind boardKind = GameKind.FALLING;

    // @dev
    /** Fuer den Testlauf: die gerade offene App. */
    static GamesApp open;
    // @end-dev

    private Page page = Page.MENU;
    private final List<Btn> buttons = new ArrayList<>();

    private record Btn(int x, int y, int w, int h, Runnable action) {}

    /** Meldet die App an (einmal beim Start, aus BuiltinApps). */
    public static void register() {
        PhoneApps.register(PhoneApp.builder(ID)
                .name(Component.translatable("games.blockphone.name"))
                .icon(GamesApp::icon)
                .color(COLOR)
                .screen(GamesApp::new)
                .order(47)
                .build());
    }

    static boolean soundOn() {
        return PhoneSettings.getBool(SOUND_KEY, true);
    }

    /** Beim Verlassen eines Servers/einer Welt: alle Spiele vergessen. */
    static void resetAll() {
        java.util.Arrays.fill(games, null);
        current = null;
        lastPage = Page.MENU;
        GameScores.clearBoards();
    }

    static Game game(GameKind kind) {
        return games[kind.ordinal()];
    }

    // ------------------------------------------------------------ App

    @Override
    protected void init() {
        // @dev
        open = this;
        // @end-dev
        if (lastPage == Page.PLAY && current != null && games[current.ordinal()] != null) {
            page = Page.PLAY;
            games[current.ordinal()].pause();
        } else {
            page = lastPage == Page.BOARD ? Page.BOARD : Page.MENU;
        }
        for (GameKind k : GameKind.values()) GameScores.request(k);
    }

    @Override
    public boolean showHeader() {
        return false; // eigene Kopfzeile
    }

    @Override
    public int backgroundColor() {
        return GameGfx.BG;
    }

    @Override
    public void removed() {
        // Handy zu oder andere App: laufendes Spiel automatisch anhalten
        for (Game g : games) if (g != null) g.pause();
        lastPage = page;
        Game.Sounds.clear();
        // @dev
        if (open == this) open = null;
        // @end-dev
    }

    @Override
    public boolean back() {
        switch (page) {
            case PLAY -> {
                Game g = playing();
                if (g != null) g.pause();
                show(Page.MENU);
            }
            case BOARD -> show(Page.MENU);
            default -> { return false; }
        }
        return true;
    }

    private void show(Page p) {
        page = p;
        lastPage = p;
        if (p == Page.BOARD) GameScores.request(boardKind);
        if (p == Page.MENU) for (GameKind k : GameKind.values()) GameScores.request(k);
    }

    private Game playing() {
        return current != null ? games[current.ordinal()] : null;
    }

    /** Spiel oeffnen: pausiertes weiterspielen, sonst neu (erst "Bereit" mit der Steuerung). */
    void play(GameKind kind) {
        Game g = games[kind.ordinal()];
        if (g == null || g.state == Game.State.OVER) {
            g = kind.create();
            g.reset();
            games[kind.ordinal()] = g;
        }
        current = kind;
        show(Page.PLAY);
        click();
    }

    private void restart() {
        Game g = playing();
        if (g == null) return;
        g.start();
        click();
    }

    private static void click() {
        Game.Sounds.play(SoundEvents.UI_BUTTON_CLICK, 1.0f, 0.4f);
    }

    @Override
    public void tick() {
        if (soundOn()) Game.Sounds.tick();
        else Game.Sounds.clear();
        Game g = playing();
        if (page == Page.PLAY && g != null) {
            // @dev
            if (!minecraft.isWindowActive() && !(dev.blockphone.client.DevHarness.AVAILABLE && GamesTest.ENABLED)) g.pause(); // Fenster nicht mehr vorne: Pause
            // @end-dev
            // @release if (!minecraft.isWindowActive()) g.pause(); // Fenster nicht mehr vorne: Pause
            g.tick();
        }
    }

    // ------------------------------------------------------------ Tasten und Maus

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (page == Page.BOARD) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                show(Page.MENU);
                return true;
            }
            if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_A) { tab(-1); return true; }
            if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_D) { tab(1); return true; }
            return false;
        }
        if (page == Page.MENU) {
            if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_3) {
                play(GameKind.values()[key - GLFW.GLFW_KEY_1]);
                return true;
            }
            return false;
        }
        Game g = playing();
        if (g == null) return false;
        boolean confirm = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE;
        switch (g.state) {
            case RUNNING -> {
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    g.pause();
                    click();
                    return true;
                }
                return g.key(key);
            }
            case PAUSED -> {
                if (key == GLFW.GLFW_KEY_ESCAPE || confirm) {
                    g.resume();
                    click();
                    return true;
                }
                if (key == GLFW.GLFW_KEY_R) {
                    restart();
                    return true;
                }
                return g.isControlKey(key); // Steuertasten nicht an die Welt/das Handy weitergeben
            }
            case READY -> {
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    show(Page.MENU);
                    return true;
                }
                if (confirm || g.isControlKey(key)) {
                    g.start();
                    if (!confirm) g.key(key);
                    click();
                    return true;
                }
                return false;
            }
            case OVER -> {
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    show(Page.MENU);
                    return true;
                }
                if ((confirm || key == GLFW.GLFW_KEY_R) && g.overTicks > 10) {
                    restart();
                    return true;
                }
                return g.isControlKey(key) || confirm;
            }
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (Btn b : List.copyOf(buttons)) {
                if (inside(mx, my, b.x, b.y, b.w, b.h)) {
                    b.action.run();
                    return true;
                }
            }
        }
        Game g = playing();
        if (page == Page.PLAY && g != null && g.state == Game.State.RUNNING) return g.mouseClicked(mx, my, button);
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        Game g = playing();
        return page == Page.PLAY && g != null && g.state == Game.State.RUNNING && g.mouseDragged(mx, my);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        Game g = playing();
        return page == Page.PLAY && g != null && g.state == Game.State.RUNNING && g.mouseReleased(mx, my);
    }

    private void tab(int d) {
        GameKind[] all = GameKind.values();
        boardKind = all[(boardKind.ordinal() + d + all.length) % all.length];
        GameScores.request(boardKind);
        click();
    }

    // ------------------------------------------------------------ Zeichnen

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        buttons.clear();
        switch (page) {
            case MENU -> renderMenu(g, mouseX, mouseY);
            case PLAY -> renderPlay(g, mouseX, mouseY);
            case BOARD -> renderBoard(g, mouseX, mouseY);
        }
    }

    /** Knopf zeichnen und fuer Klicks merken. */
    private void button(GuiGraphics g, int bx, int by, int bw, int bh, String label, int mouseX, int mouseY, Runnable action) {
        boolean hover = inside(mouseX, mouseY, bx, by, bw, bh);
        GameGfx.button(g, bx, by, bw, bh, label, hover, true);
        buttons.add(new Btn(bx, by, bw, bh, action));
    }

    /** Kopfzeile mit Zurueck-Pfeil und Titel. Gibt die Unterkante zurueck. */
    private int topBar(GuiGraphics g, String title, int mouseX, int mouseY, Runnable backAction) {
        String label = "< " + title;
        int tw = font.width(label);
        boolean hover = inside(mouseX, mouseY, x, y, tw + 8, 14);
        g.drawString(font, label, x + 4, y + 3, hover ? 0xFFFFFFA0 : 0xFFFFFFFF, true);
        buttons.add(new Btn(x, y, tw + 8, 14, backAction));
        return y + 16;
    }

    // ---- Startseite

    private void renderMenu(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, I18n.get("games.blockphone.name"), x + 4, y + 4, 0xFFFFFFFF, true);
        // Ton an/aus
        int sx = right() - 18, sy = y + 1;
        boolean hoverSound = inside(mouseX, mouseY, sx, sy, 14, 14);
        GameGfx.button(g, sx, sy, 14, 14, "", hoverSound, true);
        GameGfx.Rects r = new GameGfx.Rects(g);
        GameGfx.pixels(r, new String[]{
                "...w....",
                "..ww....",
                "wwww.w..",
                "wwww..w.",
                "wwww..w.",
                "wwww.w..",
                "..ww....",
                "...w...."}, sx + 3, sy + 3, 1, "w", 0xFFFFFFFF);
        if (!soundOn()) {
            for (int i = 0; i < 9; i++) r.rect(sx + 2 + i, sy + 2 + i, sx + 3 + i, sy + 3 + i, 0xFFFF5555);
        }
        r.draw();
        buttons.add(new Btn(sx, sy, 14, 14, () -> {
            PhoneSettings.setBool(SOUND_KEY, !soundOn());
            click();
        }));
        button(g, sx - 42, sy, 40, 14, "Top 10", mouseX, mouseY, () -> {
            show(Page.BOARD);
            click();
        });

        int cy = y + 20;
        int cardH = 70;
        for (GameKind k : GameKind.values()) {
            renderCard(g, k, x + 3, cy, width - 6, cardH - 4, mouseX, mouseY);
            cy += cardH;
        }
    }

    private void renderCard(GuiGraphics g, GameKind k, int cx, int cy, int cw, int ch, int mouseX, int mouseY) {
        boolean hover = inside(mouseX, mouseY, cx, cy, cw, ch);
        GameGfx.panel(g, cx, cy, cw, ch);
        if (hover) PhoneUi.roundedRect(g, cx + 2, cy + 2, cx + cw - 2, cy + ch - 2, 2, 0x22FFFFFF);
        // Bild des Spiels in einem vertieften Platz
        int ix = cx + 6, iy = cy + (ch - 44) / 2;
        GameGfx.Rects r = new GameGfx.Rects(g);
        GameGfx.slot(r, ix, iy, 44, 44);
        r.draw();
        preview(g, k, ix + 2, iy + 2);

        int tx = ix + 50, tw = cx + cw - 6 - tx;
        g.drawString(font, PhoneUi.fit(k.title(), tw), tx, cy + 6, GameGfx.LABEL, false);
        GameGfx.smallWrapped(g, k.blurb(), tx, cy + 17, tw, 0xFF5A5A5A, false);
        int best = GameScores.best(k);
        Game game = games[k.ordinal()];
        String status = game != null && (game.state == Game.State.PAUSED || game.state == Game.State.RUNNING)
                ? I18n.get("games.blockphone.paused_score", game.score) : best > 0 ? I18n.get("games.blockphone.record_colon", best) : I18n.get("games.blockphone.no_record");
        GameGfx.small(g, status, tx, cy + ch - 12, game != null && game.state == Game.State.PAUSED ? 0xFF2E7D32 : 0xFF6B4F00, false);
        buttons.add(new Btn(cx, cy, cw, ch, () -> play(k)));
    }

    /** Kleines Bild (40 x 40) fuer die Startseite. */
    private void preview(GuiGraphics g, GameKind k, int px, int py) {
        GameGfx.Tiles t = new GameGfx.Tiles(g);
        GameGfx.Rects r;
        switch (k) {
            case FALLING -> {
                GameGfx.Rects bg = new GameGfx.Rects(g);
                bg.rect(px, py, px + 40, py + 40, 0xFF0E0E12);
                bg.draw();
                String[] tex = {"diamond_block", "gold_block", "emerald_block", "redstone_block", "lapis_block", "amethyst_block"};
                int[][] cells = {{0, 4, 0}, {1, 4, 1}, {2, 4, 1}, {3, 4, 2}, {4, 4, 3}, {0, 3, 4}, {3, 3, 2}, {4, 3, 3}, {4, 2, 3},
                        {1, 0, 5}, {1, 1, 5}, {2, 1, 5}, {0, 1, 5}};
                for (int[] c : cells) t.cell(GameGfx.block(tex[c[2]]), px + c[0] * 8, py + c[1] * 8, 8, 0xFFFFFFFF);
                t.draw();
                r = new GameGfx.Rects(g);
                for (int[] c : cells) r.bevel(px + c[0] * 8, py + c[1] * 8, 8, 0x55FFFFFF, 0x66000000);
                r.draw();
            }
            case SNAKE -> {
                TextureAtlasSprite grass = GameGfx.block("grass_block_top");
                for (int j = 0; j < 5; j++)
                    for (int i = 0; i < 5; i++)
                        t.part(grass, px + i * 8, py + j * 8, 8, 8, (i % 2) * 8, (j % 2) * 8, 8, 8, (i + j) % 2 == 0 ? 0xFF3F7128 : 0xFF386624);
                TextureAtlasSprite moss = GameGfx.block("lime_concrete_powder");
                int[][] body = {{0, 3}, {1, 3}, {2, 3}, {2, 2}};
                for (int[] b : body) t.part(moss, px + b[0] * 8, py + b[1] * 8, 8, 8, 4, 4, 8, 8, 0xFF9ADB8E);
                t.draw();
                r = new GameGfx.Rects(g);
                for (int[] b : body) r.bevel(px + b[0] * 8, py + b[1] * 8, 8, 0x33FFFFFF, 0x55000000);
                GameGfx.pixels(r, new String[]{
                        "GgGGgGgG", "gBBGgBBG", "GBBgGBBg", "gGgBBGgG", "GgBBBBGg", "gGBBBBgG", "GgBGgBGg", "gGGgGGgG"},
                        px + 16, py + 8, 1, "G", 0xFF5DC74C, "g", 0xFF3E9E36, "B", 0xFF0B1A0B);
                GameGfx.pixels(r, new String[]{
                        "....s...", "....sL..", ".RRsRR..", "RRRRRWR.", "RRRRRRR.", "RRRRRRr.", ".RRRRr..", "..R.R..."},
                        px + 32, py + 8, 1, "R", 0xFFD8262B, "r", 0xFF9C1A1F, "W", 0xFFFFA0A0, "s", 0xFF6B4423, "L", 0xFF4FA83A);
                r.draw();
            }
            case PUZZLE -> {
                r = new GameGfx.Rects(g);
                r.rect(px, py, px + 40, py + 40, GameGfx.PANEL);
                for (int j = 0; j < 4; j++) for (int i = 0; i < 4; i++) GameGfx.slot(r, px + i * 10, py + j * 10, 10, 10);
                r.draw();
                String[] tex = {"red_wool", "yellow_wool", "light_blue_wool", "lime_concrete"};
                int[][] cells = {{0, 3, 0}, {1, 3, 0}, {2, 3, 0}, {0, 2, 0}, {3, 0, 1}, {3, 1, 1}, {2, 1, 1}, {1, 1, 2}, {1, 2, 2}, {3, 3, 3}};
                for (int[] c : cells) t.cell(GameGfx.block(tex[c[2]]), px + c[0] * 10, py + c[1] * 10, 10, 0xFFFFFFFF);
                t.draw();
                r = new GameGfx.Rects(g);
                for (int[] c : cells) r.bevel(px + c[0] * 10, py + c[1] * 10, 10, 0x55FFFFFF, 0x66000000);
                r.draw();
            }
        }
    }

    // ---- Spiel

    private void renderPlay(GuiGraphics g, int mouseX, int mouseY) {
        Game game = playing();
        if (game == null) {
            show(Page.MENU);
            return;
        }
        int top = topBar(g, game.kind.title(), mouseX, mouseY, this::back);
        // Pause-Knopf oben rechts
        int pbx = right() - 18, pby = y + 1;
        if (game.state == Game.State.RUNNING) {
            boolean hover = inside(mouseX, mouseY, pbx, pby, 14, 14);
            GameGfx.button(g, pbx, pby, 14, 14, "", hover, true);
            GameGfx.Rects r = new GameGfx.Rects(g);
            r.rect(pbx + 4, pby + 4, pbx + 6, pby + 10, 0xFFFFFFFF).rect(pbx + 8, pby + 4, pbx + 10, pby + 10, 0xFFFFFFFF);
            r.draw();
            buttons.add(new Btn(pbx, pby, 14, 14, () -> {
                game.pause();
                click();
            }));
        }

        int gx = x, gy = top, gw = width, gh = bottom() - top;
        game.render(g, gx, gy, gw, gh, mouseX, mouseY);

        if (game.state != Game.State.RUNNING && !(game.state == Game.State.OVER && game.overTicks < 12)) {
            g.pose().pushPose();
//? if >=26.4 {
/*            g.nextStratum();
*///?} else {
            g.pose().translate(0, 0, 50);
//?}
            g.fill(gx, gy, gx + gw, gy + gh, 0xB0000000);
            overlay(g, game, gx, gy, gw, gh, mouseX, mouseY);
            g.pose().popPose();
        }
    }

    private void overlay(GuiGraphics g, Game game, int gx, int gy, int gw, int gh, int mouseX, int mouseY) {
        int pw = gw - 20, px = gx + 10;
        List<String> lines = new ArrayList<>();
        String title;
        int titleColor = GameGfx.LABEL;
        switch (game.state) {
            case READY -> {
                title = game.kind.title();
                lines.addAll(List.of(game.controls()));
            }
            case PAUSED -> {
                title = "Pause";
                lines.add(I18n.get("games.blockphone.score_colon", game.score));
                lines.add(game.kind.countName() + ": " + game.count());
            }
            default -> {
                title = game.newRecord ? I18n.get("games.blockphone.new_record") : "Game Over";
                titleColor = game.newRecord ? 0xFF2E7D32 : 0xFFAA2222;
                lines.add(I18n.get("games.blockphone.score_colon", game.score));
                lines.add(game.kind.countName() + ": " + game.count());
                lines.add(I18n.get("games.blockphone.your_record", GameScores.best(game.kind)));
                var board = GameScores.board(game.kind);
                if (board != null && board.myRank() > 0) lines.add(I18n.get("games.blockphone.rank", board.myRank(), board.players()));
            }
        }
        int btnCount = game.state == Game.State.READY ? 1 : 3;
        int lineH = 9;
        int ph = 8 + 12 + lines.size() * lineH + 6 + btnCount * 17 + 4;
        int py = gy + Math.max(6, (gh - ph) / 2 - 6);
        GameGfx.panel(g, px, py, pw, ph);
        int cx = px + pw / 2;
        g.drawString(font, title, cx - font.width(title) / 2, py + 7, titleColor, false);
        int ly = py + 21;
        for (String l : lines) {
            GameGfx.smallCentered(g, l, cx, ly, GameGfx.LABEL, false);
            ly += lineH;
        }
        int by = ly + 5, bw = pw - 16, bx = px + 8;
        switch (game.state) {
            case READY -> button(g, bx, by, bw, 15, I18n.get("games.blockphone.go"), mouseX, mouseY, () -> {
                game.start();
                click();
            });
            case PAUSED -> {
                button(g, bx, by, bw, 15, I18n.get("games.blockphone.resume"), mouseX, mouseY, () -> {
                    game.resume();
                    click();
                });
                button(g, bx, by + 17, bw, 15, I18n.get("games.blockphone.restart"), mouseX, mouseY, this::restart);
                button(g, bx, by + 34, bw, 15, I18n.get("games.blockphone.menu"), mouseX, mouseY, () -> {
                    show(Page.MENU);
                    click();
                });
            }
            default -> {
                button(g, bx, by, bw, 15, I18n.get("games.blockphone.again"), mouseX, mouseY, this::restart);
                button(g, bx, by + 17, bw, 15, I18n.get("games.blockphone.leaderboard"), mouseX, mouseY, () -> {
                    boardKind = game.kind;
                    show(Page.BOARD);
                    click();
                });
                button(g, bx, by + 34, bw, 15, I18n.get("games.blockphone.menu"), mouseX, mouseY, () -> {
                    show(Page.MENU);
                    click();
                });
            }
        }
    }

    // ---- Bestenliste

    private void renderBoard(GuiGraphics g, int mouseX, int mouseY) {
        int top = topBar(g, I18n.get("games.blockphone.leaderboard"), mouseX, mouseY, () -> show(Page.MENU));
        GameKind[] all = GameKind.values();
        String[] tabs = {GameKind.FALLING.title(), GameKind.SNAKE.title(), GameKind.PUZZLE.title()};
        int tw = (width - 8) / 3;
        for (int i = 0; i < all.length; i++) {
            GameKind k = all[i];
            int tx = x + 4 + i * tw;
            boolean sel = k == boardKind;
            boolean hover = !sel && inside(mouseX, mouseY, tx, top, tw - 1, 15);
            GameGfx.button(g, tx, top, tw - 1, 15, "", hover, !sel);
            int color = sel ? 0xFFFFFF80 : hover ? 0xFFFFFFA0 : 0xFFFFFFFF;
            GameGfx.smallCentered(g, tabs[i], tx + (tw - 1) / 2, top + 5, color, true);
            if (!sel) buttons.add(new Btn(tx, top, tw - 1, 15, () -> {
                boardKind = k;
                GameScores.request(k);
                click();
            }));
        }
        int ly = top + 20;
        int listH = GamesPayloads.TOP * 15 + 10;
        GameGfx.panel(g, x + 3, ly, width - 6, listH);

        var board = GameScores.board(boardKind);
        int rx = x + 9, rr = right() - 9;
        if (!GameScores.serverSupports()) {
            GameGfx.smallWrapped(g, I18n.get("games.blockphone.no_board"),
                    rx, ly + 10, rr - rx, GameGfx.LABEL, false);
        } else if (board == null) {
            GameGfx.small(g, I18n.get("games.blockphone.loading"), rx, ly + 10, GameGfx.LABEL, false);
        } else if (board.rows().isEmpty()) {
            GameGfx.smallWrapped(g, I18n.get("games.blockphone.empty_board"), rx, ly + 10, rr - rx, GameGfx.LABEL, false);
        } else {
            int ry = ly + 6;
            java.util.UUID me = minecraft.player != null ? minecraft.player.getUUID() : null;
            for (int i = 0; i < board.rows().size(); i++) {
                GamesPayloads.Row row = board.rows().get(i);
                boolean mine = row.player().equals(me);
                if (mine) PhoneUi.roundedRect(g, rx - 3, ry - 1, rr + 3, ry + 14, 2, 0xFFB5D9A8);
                int rankColor = i == 0 ? 0xFFB8860B : i == 1 ? 0xFF7A7A7A : i == 2 ? 0xFF8B5A2B : GameGfx.LABEL;
                String rank = (i + 1) + ".";
                g.drawString(font, rank, rx + 12 - font.width(rank), ry + 3, rankColor, false);
                PlayerFaceRenderer.draw(g, dev.blockphone.client.PlayerHeads.skin(row.player()), rx + 15, ry + 2, 8);
                String score = String.valueOf(row.score());
                int sw = font.width(score);
                g.drawString(font, PhoneUi.fit(row.name(), rr - sw - 4 - (rx + 26)), rx + 26, ry + 3, GameGfx.LABEL, false);
                g.drawString(font, score, rr - sw, ry + 3, mine ? 0xFF1B5E20 : 0xFF303030, false);
                ry += 15;
            }
        }
        int by = ly + listH + 4;
        int best = GameScores.best(boardKind);
        String mineLine = best > 0 ? I18n.get("games.blockphone.your_record", best) : I18n.get("games.blockphone.no_own_record");
        if (board != null && board.myRank() > 0) mineLine += "  (" + I18n.get("games.blockphone.rank", board.myRank(), board.players()) + ")";
        GameGfx.smallCentered(g, mineLine, x + width / 2, by + 2, GameGfx.GOLD, true);
        button(g, x + 20, by + 12, width - 40, 15, I18n.get("games.blockphone.play"), mouseX, mouseY, () -> play(boardKind));
    }

    // ------------------------------------------------------------ Symbol

    /** Symbol: vier Bloecke wie ein fallendes Teil auf dunklem Grund. */
    private static void icon(GuiGraphics g, int ix, int iy, int size, boolean hovered) {
        PhoneUi.roundedRect(g, ix, iy, ix + size, iy + size, size / 5, hovered ? PhoneUi.brighter(COLOR) : COLOR);
        int c = Math.max(2, Math.round(size * 6 / 28f));
        int ox = ix + (size - 3 * c) / 2, oy = iy + (size - 3 * c) / 2;
        int[][] cells = {{0, 2, 0}, {1, 2, 1}, {2, 2, 2}, {1, 1, 3}, {2, 0, 2}};
        String[] tex = {"diamond_block", "gold_block", "emerald_block", "redstone_block"};
        GameGfx.Tiles t = new GameGfx.Tiles(g);
        for (int[] cell : cells) t.cell(GameGfx.block(tex[cell[2]]), ox + cell[0] * c, oy + cell[1] * c, c, 0xFFFFFFFF);
        t.draw();
        GameGfx.Rects r = new GameGfx.Rects(g);
        for (int[] cell : cells) r.bevel(ox + cell[0] * c, oy + cell[1] * c, c, 0x55FFFFFF, 0x66000000);
        r.draw();
    }

    // @dev
    // ------------------------------------------------------------ fuer den Testlauf

    Page debugPage() {
        return page;
    }

    void debugShowBoard(GameKind k) {
        boardKind = k;
        show(Page.BOARD);
    }

    void debugMenu() {
        show(Page.MENU);
    }

    static Game debugGame() {
        return current != null ? games[current.ordinal()] : null;
    }
    // @end-dev
}
