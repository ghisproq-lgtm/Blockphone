package dev.blockphone.client.games;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * "Blocksturz": Teile aus vier Bloecken fallen in ein 10 x 20-Feld. Volle Reihen verschwinden,
 * das Tempo steigt mit den Reihen und mit der Zeit. Die Bloecke tragen Texturen von Erz-Bloecken.
 */
final class FallingBlocks extends Game {
    static final int COLS = 10, ROWS = 20, CELL = 9;
    private static final int LOCK_DELAY = 12, MAX_LOCK_RESETS = 15, CLEAR_TICKS = 7;
    private static final int DAS = 5, ARR = 2; // Taste gehalten: erst nach 5 Ticks, dann alle 2 Ticks ein Schritt

    /** Die sieben Formen, je vier Drehungen als (x, y)-Paare in einem 4 x 4-Kasten. */
    private static final int[][][] SHAPES = new int[7][][];
    /** Block-Texturen der sieben Formen. */
    private static final String[] TEXTURES = {
            "diamond_block", "gold_block", "amethyst_block", "emerald_block",
            "redstone_block", "lapis_block", "copper_block"};

    static {
        String[] base = {
                "....|####|....|....", // lange Stange
                ".##.|.##.|....|....", // Quadrat
                ".#..|###.|....|....", // T
                ".##.|##..|....|....", // S
                "##..|.##.|....|....", // Z
                "#...|###.|....|....", // J
                "..#.|###.|....|...."  // L
        };
        for (int s = 0; s < 7; s++) {
            int size = s == 0 ? 4 : s == 1 ? 4 : 3;
            String[] rows = base[s].split("\\|");
            int[][] rot = new int[4][8];
            int[] cells = new int[8];
            int n = 0;
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    if (rows[y].charAt(x) == '#') {
                        cells[n++] = x;
                        cells[n++] = y;
                    }
                }
            }
            rot[0] = cells.clone();
            for (int r = 1; r < 4; r++) {
                int[] prev = rot[r - 1];
                int[] next = new int[8];
                for (int i = 0; i < 8; i += 2) {
                    // im Uhrzeigersinn drehen: (x, y) -> (size-1-y, x)
                    next[i] = size - 1 - prev[i + 1];
                    next[i + 1] = prev[i];
                }
                rot[r] = s == 1 ? rot[0].clone() : next; // Quadrat dreht sich nicht
            }
            SHAPES[s] = rot;
        }
    }

    /** Feld: 0 = leer, sonst Form + 1. */
    final int[][] board = new int[ROWS][COLS];
    int piece, rot, px, py;
    int next;
    int lines;
    private final List<Integer> bag = new ArrayList<>();
    private int fallTimer, lockTimer, lockResets;
    private final List<Integer> clearing = new ArrayList<>();
    private int clearTimer;
    /** Gehaltene Tasten: Taste -> Ticks gehalten. */
    private final java.util.Map<Integer, Integer> held = new java.util.HashMap<>();

    FallingBlocks() {
        super(GameKind.FALLING);
    }

    @Override
    void reset() {
        for (int[] row : board) java.util.Arrays.fill(row, 0);
        bag.clear();
        lines = 0;
        clearing.clear();
        clearTimer = 0;
        held.clear();
        next = draw();
        spawn();
    }

    @Override
    int count() {
        return lines;
    }

    /** Stufe: alle 10 Reihen eine mehr, und spaetestens alle 90 Sekunden. */
    int level() {
        return Math.min(19, Math.max(lines / 10, ticks / 1800));
    }

    /** Ticks pro Reihe nach unten. */
    private int gravity() {
        int[] speed = {20, 17, 14, 12, 10, 8, 7, 6, 5, 4, 4, 3, 3, 3, 2, 2, 2, 2, 1, 1};
        return speed[level()];
    }

    /** Zufall wie bei einem Beutel: jede Form kommt in sieben Teilen genau einmal. */
    private int draw() {
        if (bag.isEmpty()) {
            for (int i = 0; i < 7; i++) bag.add(i);
            java.util.Collections.shuffle(bag, new java.util.Random(random.nextLong()));
        }
        return bag.remove(bag.size() - 1);
    }

    private void spawn() {
        piece = next;
        next = draw();
        rot = 0;
        px = 3;
        py = piece == 0 ? -1 : 0;
        fallTimer = 0;
        lockTimer = 0;
        lockResets = 0;
        if (!fits(piece, rot, px, py)) gameOver();
    }

    boolean fits(int p, int r, int x, int y) {
        int[] c = SHAPES[p][r];
        for (int i = 0; i < 8; i += 2) {
            int cx = x + c[i], cy = y + c[i + 1];
            if (cx < 0 || cx >= COLS || cy >= ROWS) return false;
            if (cy >= 0 && board[cy][cx] != 0) return false;
        }
        return true;
    }

    private boolean onGround() {
        return !fits(piece, rot, px, py + 1);
    }

    private void moved() {
        if (onGround() && lockResets < MAX_LOCK_RESETS) {
            lockTimer = 0;
            lockResets++;
        }
    }

    boolean move(int dx) {
        if (clearTimer > 0 || !fits(piece, rot, px + dx, py)) return false;
        px += dx;
        moved();
        Sounds.play(SoundEvents.NOTE_BLOCK_HAT, 1.4f, 0.25f);
        return true;
    }

    /** Drehen mit kleinen Ausweich-Schritten an Waenden (dir 1 = rechts herum, -1 = links herum). */
    boolean rotate(int dir) {
        if (clearTimer > 0 || piece == 1) return false;
        int r = (rot + dir + 4) % 4;
        int[][] kicks = {{0, 0}, {-1, 0}, {1, 0}, {-2, 0}, {2, 0}, {0, -1}, {-1, -1}, {1, -1}};
        for (int[] k : kicks) {
            if (fits(piece, r, px + k[0], py + k[1])) {
                rot = r;
                px += k[0];
                py += k[1];
                moved();
                Sounds.play(SoundEvents.NOTE_BLOCK_HAT, 1.8f, 0.3f);
                return true;
            }
        }
        return false;
    }

    boolean softDrop() {
        if (clearTimer > 0 || !fits(piece, rot, px, py + 1)) return false;
        py++;
        fallTimer = 0;
        score += 1;
        return true;
    }

    void hardDrop() {
        if (clearTimer > 0) return;
        int n = 0;
        while (fits(piece, rot, px, py + 1)) {
            py++;
            n++;
        }
        score += 2 * n;
        lock();
    }

    /** Wo das Teil landen wuerde (fuer den Schatten). */
    int ghostY() {
        int y = py;
        while (fits(piece, rot, px, y + 1)) y++;
        return y;
    }

    private void lock() {
        int[] c = SHAPES[piece][rot];
        boolean above = false;
        for (int i = 0; i < 8; i += 2) {
            int cx = px + c[i], cy = py + c[i + 1];
            if (cy < 0) {
                above = true;
                continue;
            }
            board[cy][cx] = piece + 1;
        }
        Sounds.play(SoundEvents.NOTE_BLOCK_BASEDRUM, 1.0f, 0.4f);
        if (above) {
            gameOver();
            return;
        }
        clearing.clear();
        for (int y = 0; y < ROWS; y++) {
            boolean full = true;
            for (int x = 0; x < COLS; x++) full &= board[y][x] != 0;
            if (full) clearing.add(y);
        }
        if (!clearing.isEmpty()) {
            int n = clearing.size();
            int[] points = {0, 40, 100, 300, 1200};
            score += points[n] * (level() + 1);
            clearTimer = CLEAR_TICKS;
            // Notenblock-Glocke, je mehr Reihen desto hoeher und mehr Toene
            for (int i = 0; i < n; i++) Sounds.later(1 + i * 2, SoundEvents.NOTE_BLOCK_BELL, 0.9f + i * 0.25f, 0.5f);
            piece = -1;
        } else {
            spawn();
        }
    }

    private void finishClear() {
        int n = clearing.size();
        int dst = ROWS - 1;
        for (int y = ROWS - 1; y >= 0; y--) {
            if (clearing.contains(y)) continue;
            if (dst != y) board[dst] = board[y].clone();
            dst--;
        }
        for (; dst >= 0; dst--) board[dst] = new int[COLS];
        lines += n;
        clearing.clear();
        spawn();
    }

    @Override
    void step() {
        if (clearTimer > 0) {
            if (--clearTimer == 0) finishClear();
            return;
        }
        if (piece < 0) return;
        heldKeys();
        if (state != State.RUNNING || piece < 0) return;
        if (onGround()) {
            if (++lockTimer >= LOCK_DELAY) lock();
            return;
        }
        lockTimer = 0;
        if (++fallTimer >= gravity()) {
            fallTimer = 0;
            py++;
        }
    }

    /** Gehaltene Tasten wiederholen (eigene Wiederholung statt der vom System, gleichmaessiger). */
    private void heldKeys() {
//? if >=26.4 {
/*        var it = held.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            int key = e.getKey();
            if (!InputConstants.isKeyDown(key)) {
*///?} else {
        long window = Minecraft.getInstance().getWindow().getWindow();
        var it = held.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            int key = e.getKey();
            if (!InputConstants.isKeyDown(window, key)) {
//?}
                it.remove();
                continue;
            }
            int t = e.getValue() + 1;
            e.setValue(t);
            if (isDown(key)) {
                softDrop();
            } else if (t >= DAS && (t - DAS) % ARR == 0) {
                if (isLeft(key)) move(-1);
                else if (isRight(key)) move(1);
            }
        }
    }

    private static boolean isLeft(int k) { return k == GLFW.GLFW_KEY_LEFT || k == GLFW.GLFW_KEY_A; }
    private static boolean isRight(int k) { return k == GLFW.GLFW_KEY_RIGHT || k == GLFW.GLFW_KEY_D; }
    private static boolean isDown(int k) { return k == GLFW.GLFW_KEY_DOWN || k == GLFW.GLFW_KEY_S; }
    private static boolean isRotate(int k) { return k == GLFW.GLFW_KEY_UP || k == GLFW.GLFW_KEY_W || k == GLFW.GLFW_KEY_X; }
    private static boolean isRotateBack(int k) { return k == GLFW.GLFW_KEY_Q || k == GLFW.GLFW_KEY_Z; }

    @Override
    boolean isControlKey(int k) {
        return isLeft(k) || isRight(k) || isDown(k) || isRotate(k) || isRotateBack(k) || k == GLFW.GLFW_KEY_SPACE;
    }

    @Override
    boolean key(int k) {
        if (!isControlKey(k)) return false;
        if (held.containsKey(k)) return true; // Wiederholung vom System: macht heldKeys()
        if (piece < 0) return true;
        if (isLeft(k)) move(-1);
        else if (isRight(k)) move(1);
        else if (isDown(k)) softDrop();
        else if (isRotate(k)) rotate(1);
        else if (isRotateBack(k)) rotate(-1);
        else if (k == GLFW.GLFW_KEY_SPACE) hardDrop();
        if (isLeft(k) || isRight(k) || isDown(k)) held.put(k, 0);
        return true;
    }

    @Override
    String[] controls() {
        return new String[]{I18n.get("games.blockphone.falling.help1"), I18n.get("games.blockphone.falling.help2"),
                I18n.get("games.blockphone.falling.help3"), I18n.get("games.blockphone.falling.help4"), "Esc: Pause"};
    }

    // ------------------------------------------------------------ Zeichnen

    @Override
    void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
        TextureAtlasSprite[] tex = new TextureAtlasSprite[7];
        for (int i = 0; i < 7; i++) tex[i] = GameGfx.block(TEXTURES[i]);

        int fx = x + 4, fy = y + 4;
        int fw = COLS * CELL, fh = ROWS * CELL;
        // Rahmen und Hintergrund des Feldes
        GameGfx.Rects r = new GameGfx.Rects(g);
        r.rect(fx - 2, fy - 2, fx + fw + 2, fy + fh + 2, 0xFF000000);
        r.rect(fx - 1, fy - 1, fx + fw + 1, fy + fh + 1, 0xFF5A5A63);
        r.rect(fx, fy, fx + fw, fy + fh, 0xFF0E0E12);
        for (int i = 1; i < COLS; i++) r.rect(fx + i * CELL, fy, fx + i * CELL + 1, fy + fh, 0xFF15151B);
        for (int j = 1; j < ROWS; j++) r.rect(fx, fy + j * CELL, fx + fw, fy + j * CELL + 1, 0xFF15151B);
        r.draw();

        boolean flash = clearTimer > 0 && (clearTimer / 2) % 2 == 0;
        GameGfx.Tiles t = new GameGfx.Tiles(g);
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                int v = board[j][i];
                if (v == 0) continue;
                boolean clear = clearing.contains(j);
                t.cell(tex[v - 1], fx + i * CELL, fy + j * CELL, CELL, clear && flash ? 0xFFFFFFFF : clear ? 0xFFB0B0B0 : 0xFFFFFFFF);
            }
        }
        if (piece >= 0 && state != State.OVER) {
            int[] c = SHAPES[piece][rot];
            int gy = ghostY();
            for (int i = 0; i < 8; i += 2) {
                int cx = px + c[i], cy = gy + c[i + 1];
                if (cy >= 0 && gy != py) t.cell(tex[piece], fx + cx * CELL, fy + cy * CELL, CELL, 0x44FFFFFF);
            }
            for (int i = 0; i < 8; i += 2) {
                int cx = px + c[i], cy = py + c[i + 1];
                if (cy >= 0) t.cell(tex[piece], fx + cx * CELL, fy + cy * CELL, CELL, 0xFFFFFFFF);
            }
        }
        t.draw();

        // Kanten: jeder Block wirkt wie ein kleiner Minecraft-Block
        r = new GameGfx.Rects(g);
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                if (board[j][i] == 0) continue;
                if (clearing.contains(j) && flash) r.rect(fx + i * CELL, fy + j * CELL, fx + (i + 1) * CELL, fy + (j + 1) * CELL, 0xB0FFFFFF);
                else r.bevel(fx + i * CELL, fy + j * CELL, CELL, 0x55FFFFFF, 0x66000000);
            }
        }
        if (piece >= 0 && state != State.OVER) {
            int[] c = SHAPES[piece][rot];
            for (int i = 0; i < 8; i += 2) {
                int cx = px + c[i], cy = py + c[i + 1];
                if (cy >= 0) r.bevel(fx + cx * CELL, fy + cy * CELL, CELL, 0x55FFFFFF, 0x66000000);
            }
        }
        r.draw();

        // Seitenleiste: naechstes Teil und Zahlen
        int sx = fx + fw + 6, sw = x + w - sx - 2;
        int sy = y + 2;
        GameGfx.small(g, I18n.get("games.blockphone.falling.next"), sx, sy, 0xFFBDBDC6, false);
        sy += 8;
        int boxH = 22;
        GameGfx.Rects box = new GameGfx.Rects(g);
        GameGfx.slot(box, sx, sy, sw, boxH);
        box.draw();
        int pc = 6;
        int[] nc = SHAPES[next][0];
        int minX = 9, maxX = -1, minY = 9, maxY = -1;
        for (int i = 0; i < 8; i += 2) {
            minX = Math.min(minX, nc[i]);
            maxX = Math.max(maxX, nc[i]);
            minY = Math.min(minY, nc[i + 1]);
            maxY = Math.max(maxY, nc[i + 1]);
        }
        int ox = sx + (sw - (maxX - minX + 1) * pc) / 2, oy = sy + (boxH - (maxY - minY + 1) * pc) / 2;
        t = new GameGfx.Tiles(g);
        for (int i = 0; i < 8; i += 2) t.cell(tex[next], ox + (nc[i] - minX) * pc, oy + (nc[i + 1] - minY) * pc, pc, 0xFFFFFFFF);
        t.draw();
        r = new GameGfx.Rects(g);
        for (int i = 0; i < 8; i += 2) r.bevel(ox + (nc[i] - minX) * pc, oy + (nc[i + 1] - minY) * pc, pc, 0x55FFFFFF, 0x66000000);
        r.draw();

        sy += boxH + 6;
        sy = stat(g, I18n.get("games.blockphone.score"), String.valueOf(score), sx, sy, 0xFFFFFFFF);
        sy = stat(g, kind.countName(), String.valueOf(lines), sx, sy, 0xFFFFFFFF);
        sy = stat(g, I18n.get("games.blockphone.falling.level"), String.valueOf(level() + 1), sx, sy, 0xFFFFFFFF);
        stat(g, I18n.get("games.blockphone.best"), String.valueOf(Math.max(GameScores.best(kind), score)), sx, sy, GameGfx.GOLD);

        // Steuerung unten
        int hy = fy + fh + 5;
        GameGfx.small(g, I18n.get("games.blockphone.falling.hint1"), x + 4, hy, 0xFF8E8E99, false);
        GameGfx.small(g, I18n.get("games.blockphone.falling.hint2"), x + 4, hy + 7, 0xFF8E8E99, false);
    }

    private static int stat(GuiGraphics g, String label, String value, int x, int y, int color) {
        GameGfx.small(g, label, x, y, 0xFFBDBDC6, false);
        g.drawString(Minecraft.getInstance().font, value, x, y + 7, color, true);
        return y + 20;
    }

    // @dev
    // ------------------------------------------------------------ fuer den Testlauf

    /** Untere Reihen fuellen, nur die rechte Spalte frei, und eine lange Stange senkrecht darueber. */
    void debugSetupTetrisChance() {
        for (int j = ROWS - 4; j < ROWS; j++) {
            for (int i = 0; i < COLS - 1; i++) board[j][i] = 1 + ((i + j) % 7);
        }
        board[ROWS - 5][0] = 3;
        board[ROWS - 5][1] = 3;
        board[ROWS - 6][0] = 6;
        piece = 0;
        rot = 1;
        px = COLS - 3; // Teil 0 in Drehung 1 steht in Spalte 2 des Kastens
        py = 2;
        while (fits(piece, rot, px + 1, py)) px++;
    }

    /** Feld bis oben vollmachen, damit das naechste Teil nicht mehr passt. */
    void debugTopOut() {
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) if ((i + j) % 4 != 0) board[j][i] = 1 + (i % 7);
        }
        hardDrop();
    }
    // @end-dev
}
