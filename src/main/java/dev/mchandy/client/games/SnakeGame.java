package dev.mchandy.client.games;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * "Creeper-Schlange": Eine Schlange mit Creeper-Kopf frisst Aepfel und wird laenger. Ab und zu
 * liegt ein goldener Apfel da (mehr Punkte, verschwindet wieder). Wand oder eigener Koerper = vorbei.
 */
final class SnakeGame extends Game {
    static final int COLS = 16, ROWS = 24, CELL = 8;
    private static final int GOLD_EVERY = 6, GOLD_TICKS = 120;

    /** Koerper, Kopf zuerst. Jeder Eintrag: x + y * COLS. */
    final List<Integer> body = new ArrayList<>();
    int dx = 1, dy = 0;
    private final ArrayDeque<int[]> turns = new ArrayDeque<>();
    int apple = -1, goldApple = -1;
    private int goldTimer;
    int apples;
    private int grow;
    private int moveTimer;
    private int eatFlash;

    SnakeGame() {
        super(GameKind.SNAKE);
    }

    @Override
    void reset() {
        body.clear();
        int cx = COLS / 2 - 2, cy = ROWS / 2;
        for (int i = 0; i < 3; i++) body.add((cx - i) + cy * COLS);
        dx = 1;
        dy = 0;
        turns.clear();
        apples = 0;
        grow = 0;
        moveTimer = 0;
        goldApple = -1;
        goldTimer = 0;
        eatFlash = 0;
        apple = freeCell();
    }

    @Override
    int count() {
        return apples;
    }

    /** Ticks pro Schritt: schneller, je mehr Aepfel (5 -> 2). */
    int interval() {
        return Math.max(2, 5 - apples / 6);
    }

    private int freeCell() {
        int free = COLS * ROWS - body.size() - (apple >= 0 ? 1 : 0) - (goldApple >= 0 ? 1 : 0);
        if (free <= 0) return -1;
        for (int tries = 0; tries < 500; tries++) {
            int c = random.nextInt(COLS * ROWS);
            if (!body.contains(c) && c != apple && c != goldApple) return c;
        }
        for (int c = 0; c < COLS * ROWS; c++) if (!body.contains(c) && c != apple && c != goldApple) return c;
        return -1;
    }

    @Override
    void step() {
        if (eatFlash > 0) eatFlash--;
        if (goldApple >= 0 && --goldTimer <= 0) goldApple = -1;
        if (++moveTimer < interval()) return;
        moveTimer = 0;
        int[] turn = turns.poll();
        if (turn != null) {
            dx = turn[0];
            dy = turn[1];
        }
        int head = body.get(0);
        int nx = head % COLS + dx, ny = head / COLS + dy;
        if (nx < 0 || nx >= COLS || ny < 0 || ny >= ROWS) {
            die();
            return;
        }
        int nh = nx + ny * COLS;
        // in den eigenen Schwanz laufen geht, wenn er gerade weiterrueckt
        int tailIndex = body.size() - 1;
        if (body.contains(nh) && !(nh == body.get(tailIndex) && grow == 0)) {
            die();
            return;
        }
        body.add(0, nh);
        if (nh == apple) {
            apples++;
            score += 10;
            grow += 1;
            eatFlash = 4;
            apple = freeCell();
            Sounds.play(SoundEvents.NOTE_BLOCK_PLING, 0.8f + Math.min(1.0f, apples * 0.03f), 0.45f);
            if (apples % GOLD_EVERY == 0 && goldApple < 0) {
                goldApple = freeCell();
                goldTimer = GOLD_TICKS;
            }
        } else if (nh == goldApple) {
            apples++;
            score += 50;
            grow += 2;
            eatFlash = 6;
            goldApple = -1;
            Sounds.play(SoundEvents.NOTE_BLOCK_CHIME, 1.2f, 0.5f);
            Sounds.later(3, SoundEvents.NOTE_BLOCK_CHIME, 1.6f, 0.5f);
        }
        if (grow > 0) grow--;
        else body.remove(body.size() - 1);
        if (apple < 0 && goldApple < 0) gameOver(); // ganzes Feld voll: geschafft
    }

    private void die() {
        Sounds.play(SoundEvents.CREEPER_PRIMED, 1.0f, 0.5f);
        gameOver();
    }

    private static boolean isUp(int k) { return k == GLFW.GLFW_KEY_UP || k == GLFW.GLFW_KEY_W; }
    private static boolean isDown(int k) { return k == GLFW.GLFW_KEY_DOWN || k == GLFW.GLFW_KEY_S; }
    private static boolean isLeft(int k) { return k == GLFW.GLFW_KEY_LEFT || k == GLFW.GLFW_KEY_A; }
    private static boolean isRight(int k) { return k == GLFW.GLFW_KEY_RIGHT || k == GLFW.GLFW_KEY_D; }

    @Override
    boolean isControlKey(int k) {
        return isUp(k) || isDown(k) || isLeft(k) || isRight(k);
    }

    @Override
    boolean key(int k) {
        int nx, ny;
        if (isUp(k)) { nx = 0; ny = -1; }
        else if (isDown(k)) { nx = 0; ny = 1; }
        else if (isLeft(k)) { nx = -1; ny = 0; }
        else if (isRight(k)) { nx = 1; ny = 0; }
        else return false;
        turn(nx, ny);
        return true;
    }

    /** Richtung wechseln (bis zu zwei Wechsel vormerken, damit schnelle Kurven klappen). */
    void turn(int nx, int ny) {
        int[] last = turns.peekLast();
        int lx = last != null ? last[0] : dx, ly = last != null ? last[1] : dy;
        if (nx == lx && ny == ly) return;
        if (nx == -lx && ny == -ly) return; // nicht umdrehen
        if (turns.size() < 2) turns.add(new int[]{nx, ny});
    }

    @Override
    String[] controls() {
        return new String[]{"W A S D / Pfeile: lenken", "Apfel: 10 Punkte", "Goldapfel: 50 Punkte",
                "Nicht an die Wand stoßen!", "Esc: Pause"};
    }

    // ------------------------------------------------------------ Zeichnen

    private static final String[] CREEPER = {
            "GgGGgGgG",
            "gBBGgBBG",
            "GBBgGBBg",
            "gGgBBGgG",
            "GgBBBBGg",
            "gGBBBBgG",
            "GgBGgBGg",
            "gGGgGGgG"};
    private static final String[] APPLE = {
            "....s...",
            "....sL..",
            ".RRsRR..",
            "RRRRRWR.",
            "RRRRRRR.",
            "RRRRRRr.",
            ".RRRRr..",
            "..R.R..."};

    @Override
    void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
        int bw = COLS * CELL, bh = ROWS * CELL;
        int bx = x + (w - bw) / 2, by = y + 12;

        // Punkte-Zeile
        g.drawString(Minecraft.getInstance().font, String.valueOf(score), bx, y + 1, 0xFFFFFFFF, true);
        String rec = "Rekord " + Math.max(GameScores.best(kind), score);
        GameGfx.smallRight(g, rec, bx + bw, y + 2, GameGfx.GOLD, true);

        GameGfx.Rects r = new GameGfx.Rects(g);
        r.rect(bx - 2, by - 2, bx + bw + 2, by + bh + 2, 0xFF000000);
        r.rect(bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF3B2A1A);
        r.draw();

        // Wiese: Gras-Textur aus Minecraft, schachbrettartig etwas heller/dunkler gefaerbt
        TextureAtlasSprite grass = GameGfx.block("grass_block_top");
        TextureAtlasSprite skin = GameGfx.block("lime_concrete_powder");
        GameGfx.Tiles t = new GameGfx.Tiles(g);
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                int u = (i % 2) * 8, v = (j % 2) * 8;
                t.part(grass, bx + i * CELL, by + j * CELL, CELL, CELL, u, v, CELL, CELL,
                        (i + j) % 2 == 0 ? 0xFF3F7128 : 0xFF386624);
            }
        }
        // Koerper: Moos-Textur, Kopf kommt als Pixel-Bild darueber
        for (int k = 1; k < body.size(); k++) {
            int c = body.get(k);
            int i = c % COLS, j = c / COLS;
            t.part(skin, bx + i * CELL, by + j * CELL, CELL, CELL, (k * 3) % 8, (k * 5) % 8, CELL, CELL,
                    k % 2 == 0 ? 0xFFA6E09A : 0xFF8FCF84);
        }
        t.draw();

        r = new GameGfx.Rects(g);
        for (int k = 1; k < body.size(); k++) {
            int c = body.get(k);
            r.bevel(bx + (c % COLS) * CELL, by + (c / COLS) * CELL, CELL, 0x33FFFFFF, 0x55000000);
        }
        if (apple >= 0) {
            GameGfx.pixels(r, APPLE, bx + (apple % COLS) * CELL, by + (apple / COLS) * CELL, 1,
                    "R", 0xFFD8262B, "r", 0xFF9C1A1F, "W", 0xFFFFA0A0, "s", 0xFF6B4423, "L", 0xFF4FA83A);
        }
        if (goldApple >= 0 && (goldTimer > 30 || (goldTimer / 3) % 2 == 0)) {
            GameGfx.pixels(r, APPLE, bx + (goldApple % COLS) * CELL, by + (goldApple / COLS) * CELL, 1,
                    "R", 0xFFF2C12E, "r", 0xFFB8860B, "W", 0xFFFFF7B0, "s", 0xFF6B4423, "L", 0xFF4FA83A);
        }
        if (!body.isEmpty()) {
            int c = body.get(0);
            boolean dead = state == State.OVER;
            boolean white = dead && (overTicks / 3) % 2 == 0 && overTicks < 24; // blinkt wie ein Creeper kurz vorm Knall
            GameGfx.pixels(r, CREEPER, bx + (c % COLS) * CELL, by + (c / COLS) * CELL, 1,
                    "G", white ? 0xFFFFFFFF : eatFlash > 0 ? 0xFF8CF07A : 0xFF5DC74C,
                    "g", white ? 0xFFE0E0E0 : 0xFF3E9E36,
                    "B", white ? 0xFF606060 : 0xFF0B1A0B);
        }
        r.draw();

        GameGfx.small(g, "W A S D / Pfeile: lenken   Esc: Pause", bx, by + bh + 5, 0xFF8E8E99, false);
    }

    // ------------------------------------------------------------ fuer den Testlauf

    /** Apfel zwei Felder vor den Kopf legen. */
    void debugAppleAhead() {
        int head = body.get(0);
        int nx = head % COLS + 2 * dx, ny = head / COLS + 2 * dy;
        if (nx >= 0 && nx < COLS && ny >= 0 && ny < ROWS) apple = nx + ny * COLS;
    }

    /** Lange Schlange fuer das Testbild. */
    void debugLong(int extra) {
        grow += extra;
        apples += extra / 2;
        score += extra * 5;
    }
}
