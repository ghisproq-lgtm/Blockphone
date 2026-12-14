package dev.mchandy.client.games;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

/**
 * "Baufeld": Formen mit der Maus auf ein 8 x 8-Feld ziehen. Volle Reihen und Spalten verschwinden.
 * Es gibt immer drei Formen zur Auswahl; passt keine mehr, ist das Spiel vorbei.
 * Das Feld sieht aus wie ein Minecraft-Inventar, die Formen sind Woll- und Beton-Bloecke.
 */
final class BlockPuzzle extends Game {
    static final int N = 8, CELL = 15, TRAY_CELL = 8;
    private static final int CLEAR_TICKS = 8;

    private static final String[] TEXTURES = {
            "red_wool", "orange_concrete", "yellow_wool", "lime_concrete",
            "light_blue_wool", "purple_concrete", "magenta_wool", "cyan_concrete"};

    /** Formen als Zeilen, '#' = Block. */
    private static final String[][] SHAPES = {
            {"#"},
            {"##"}, {"#", "#"},
            {"###"}, {"#", "#", "#"},
            {"####"}, {"#", "#", "#", "#"},
            {"#####"}, {"#", "#", "#", "#", "#"},
            {"##", "##"},
            {"###", "###", "###"},
            {"##", "#."}, {"##", ".#"}, {"#.", "##"}, {".#", "##"},
            {"###", "#..", "#.."}, {"###", "..#", "..#"}, {"#..", "#..", "###"}, {"..#", "..#", "###"},
            {"###", ".#."}, {".#.", "###"}, {"#.", "##", "#."}, {".#", "##", ".#"},
            {"##.", ".##"}, {".##", "##."}, {"#.", "##", ".#"}, {".#", "##", "#."},
            {"#..", "###"}, {"###", "..#"}, {"##", "#.", "#."}, {"##", ".#", ".#"},
            {"###", "###"}, {"##", "##", "##"},
    };

    /** Eine Form im Vorrat. */
    static final class Piece {
        final boolean[][] cells; // [zeile][spalte]
        final int texture;
        final int w, h, size;

        Piece(String[] rows, int texture) {
            this.h = rows.length;
            this.w = rows[0].length();
            this.cells = new boolean[h][w];
            int n = 0;
            for (int j = 0; j < h; j++) {
                for (int i = 0; i < w; i++) {
                    cells[j][i] = rows[j].charAt(i) == '#';
                    if (cells[j][i]) n++;
                }
            }
            this.size = n;
            this.texture = texture;
        }
    }

    /** Feld: -1 = leer, sonst Textur-Nummer. */
    final int[][] board = new int[N][N];
    final Piece[] tray = new Piece[3];
    int placed;
    int streak;
    /** Gerade verschwindende Felder (fuer kurzes Aufblitzen): zeile * N + spalte -> Textur. */
    private final java.util.Map<Integer, Integer> clearing = new java.util.HashMap<>();
    private int clearTimer;
    private int noMoveTimer = -1;

    // Ziehen mit der Maus
    int dragging = -1;
    private double dragX, dragY;
    // Lage von Feld und Vorrat (aus dem letzten Zeichnen, fuer die Maus)
    private int bx, by, trayY, trayX0, slotW;

    BlockPuzzle() {
        super(GameKind.PUZZLE);
    }

    @Override
    void reset() {
        for (int[] row : board) java.util.Arrays.fill(row, -1);
        placed = 0;
        streak = 0;
        clearing.clear();
        clearTimer = 0;
        noMoveTimer = -1;
        dragging = -1;
        refill();
    }

    @Override
    int count() {
        return placed;
    }

    private void refill() {
        for (int i = 0; i < 3; i++) tray[i] = randomPiece();
    }

    private Piece randomPiece() {
        // kleine Formen etwas haeufiger, grosse seltener
        int idx;
        do {
            idx = random.nextInt(SHAPES.length);
        } while ((idx == 10 || idx == 7 || idx == 8) && random.nextInt(3) != 0);
        return new Piece(SHAPES[idx], random.nextInt(TEXTURES.length));
    }

    boolean fits(Piece p, int col, int row) {
        if (p == null) return false;
        for (int j = 0; j < p.h; j++) {
            for (int i = 0; i < p.w; i++) {
                if (!p.cells[j][i]) continue;
                int c = col + i, r = row + j;
                if (c < 0 || c >= N || r < 0 || r >= N || board[r][c] >= 0) return false;
            }
        }
        return true;
    }

    private boolean fitsAnywhere(Piece p) {
        for (int r = 0; r < N; r++) for (int c = 0; c < N; c++) if (fits(p, c, r)) return true;
        return false;
    }

    /** Form aus dem Vorrat an (col, row) legen. */
    boolean place(int index, int col, int row) {
        Piece p = tray[index];
        if (!fits(p, col, row)) return false;
        for (int j = 0; j < p.h; j++) for (int i = 0; i < p.w; i++) if (p.cells[j][i]) board[row + j][col + i] = p.texture;
        tray[index] = null;
        placed++;
        score += p.size;

        // volle Reihen und Spalten
        List<Integer> rows = new ArrayList<>(), cols = new ArrayList<>();
        for (int r = 0; r < N; r++) {
            boolean full = true;
            for (int c = 0; c < N; c++) full &= board[r][c] >= 0;
            if (full) rows.add(r);
        }
        for (int c = 0; c < N; c++) {
            boolean full = true;
            for (int r = 0; r < N; r++) full &= board[r][c] >= 0;
            if (full) cols.add(c);
        }
        int lines = rows.size() + cols.size();
        if (lines > 0) {
            clearing.clear();
            for (int r : rows) for (int c = 0; c < N; c++) clearing.put(r * N + c, board[r][c]);
            for (int c : cols) for (int r = 0; r < N; r++) clearing.put(r * N + c, board[r][c]);
            for (int key : clearing.keySet()) board[key / N][key % N] = -1;
            clearTimer = CLEAR_TICKS;
            streak++;
            score += 10 * lines * lines + Math.min(5, streak - 1) * 10;
            for (int i = 0; i < Math.min(4, lines); i++) Sounds.later(1 + i * 2, SoundEvents.NOTE_BLOCK_BELL, 1.0f + i * 0.2f, 0.5f);
        } else {
            streak = 0;
            Sounds.play(SoundEvents.NOTE_BLOCK_SNARE, 1.3f, 0.35f);
        }

        if (tray[0] == null && tray[1] == null && tray[2] == null) refill();
        checkMoves();
        return true;
    }

    private void checkMoves() {
        boolean any = false;
        for (Piece p : tray) any |= p != null && fitsAnywhere(p);
        noMoveTimer = any ? -1 : 20; // kurz zeigen, dass nichts mehr passt, dann vorbei
    }

    @Override
    void step() {
        if (clearTimer > 0) clearTimer--;
        if (noMoveTimer > 0 && --noMoveTimer == 0) {
            dragging = -1;
            gameOver();
        }
    }

    @Override
    String[] controls() {
        return new String[]{"Formen mit der Maus", "ins Feld ziehen.", "Volle Reihen und Spalten",
                "verschwinden.", "Esc: Pause"};
    }

    // ------------------------------------------------------------ Maus

    /** Oben links der gezogenen Form (Handy-Pixel), so dass die Maus in ihrer Mitte ist. */
    private int dragLeft() {
        Piece p = tray[dragging];
        return (int) Math.round(dragX - p.w * CELL / 2.0);
    }

    private int dragTop() {
        Piece p = tray[dragging];
        return (int) Math.round(dragY - p.h * CELL / 2.0);
    }

    /** Feld-Spalte/Zeile, an die die gezogene Form einrasten wuerde. */
    private int snapCol() {
        return Math.floorDiv(dragLeft() - bx + CELL / 2, CELL);
    }

    private int snapRow() {
        return Math.floorDiv(dragTop() - by + CELL / 2, CELL);
    }

    @Override
    boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || noMoveTimer > 0) return false;
        for (int i = 0; i < 3; i++) {
            if (tray[i] != null && mx >= trayX0 + i * slotW && mx < trayX0 + (i + 1) * slotW
                    && my >= trayY && my < trayY + 5 * TRAY_CELL + 8) {
                dragging = i;
                dragX = mx;
                dragY = my;
                Sounds.play(SoundEvents.NOTE_BLOCK_HAT, 1.6f, 0.3f);
                return true;
            }
        }
        return false;
    }

    @Override
    boolean mouseDragged(double mx, double my) {
        if (dragging < 0) return false;
        dragX = mx;
        dragY = my;
        return true;
    }

    @Override
    boolean mouseReleased(double mx, double my) {
        if (dragging < 0) return false;
        dragX = mx;
        dragY = my;
        int i = dragging;
        dragging = -1;
        if (!place(i, snapColFor(i), snapRowFor(i))) Sounds.play(SoundEvents.NOTE_BLOCK_BASS, 0.8f, 0.3f);
        return true;
    }

    private int snapColFor(int i) {
        int d = dragging;
        dragging = i;
        int c = snapCol();
        dragging = d;
        return c;
    }

    private int snapRowFor(int i) {
        int d = dragging;
        dragging = i;
        int r = snapRow();
        dragging = d;
        return r;
    }

    // ------------------------------------------------------------ Zeichnen

    @Override
    void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
        var font = Minecraft.getInstance().font;
        TextureAtlasSprite[] tex = new TextureAtlasSprite[TEXTURES.length];
        for (int i = 0; i < tex.length; i++) tex[i] = GameGfx.block(TEXTURES[i]);

        int bw = N * CELL;
        bx = x + (w - bw) / 2;
        by = y + 18;

        // Punkte-Zeile
        g.drawString(font, String.valueOf(score), bx - 4, y + 1, 0xFFFFFFFF, true);
        GameGfx.smallRight(g, "Rekord " + Math.max(GameScores.best(kind), score), bx + bw + 4, y + 2, GameGfx.GOLD, true);

        // Inventar-Flaeche mit 8 x 8 Plaetzen
        GameGfx.panel(g, bx - 5, by - 5, bw + 10, bw + 10);
        GameGfx.Rects r = new GameGfx.Rects(g);
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) GameGfx.slot(r, bx + i * CELL, by + j * CELL, CELL, CELL);
        r.draw();

        // Vorschau beim Ziehen: wohin die Form kaeme, und welche Reihen/Spalten dann verschwinden
        int sc = -99, sr = -99;
        boolean ok = false;
        java.util.Set<Integer> wouldClear = new java.util.HashSet<>();
        if (dragging >= 0) {
            sc = snapCol();
            sr = snapRow();
            ok = fits(tray[dragging], sc, sr);
            if (ok) wouldClear = clearsIf(tray[dragging], sc, sr);
        }

        GameGfx.Tiles t = new GameGfx.Tiles(g);
        for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
                int v = board[j][i];
                if (v >= 0) t.cell(tex[v], bx + i * CELL, by + j * CELL, CELL, wouldClear.contains(j * N + i) ? 0xFFFFF4C0 : 0xFFFFFFFF);
            }
        }
        if (clearTimer > 0) {
            int a = 0x30 + clearTimer * 0x18;
            for (var e : clearing.entrySet()) {
                int k = e.getKey();
                t.cell(tex[e.getValue()], bx + (k % N) * CELL, by + (k / N) * CELL, CELL, (Math.min(255, a) << 24) | 0xFFFFFF);
            }
        }
        if (ok) {
            Piece p = tray[dragging];
            for (int j = 0; j < p.h; j++)
                for (int i = 0; i < p.w; i++)
                    if (p.cells[j][i]) t.cell(tex[p.texture], bx + (sc + i) * CELL, by + (sr + j) * CELL, CELL, 0x66FFFFFF);
        }
        t.draw();

        r = new GameGfx.Rects(g);
        for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
                if (board[j][i] >= 0) {
                    r.bevel(bx + i * CELL, by + j * CELL, CELL, 0x55FFFFFF, 0x66000000);
                    if (wouldClear.contains(j * N + i)) r.rect(bx + i * CELL, by + j * CELL, bx + (i + 1) * CELL, by + (j + 1) * CELL, 0x40FFFFFF);
                }
            }
        }
        if (clearTimer > 0) {
            int a = Math.min(255, clearTimer * 0x1C);
            for (int k : clearing.keySet()) r.rect(bx + (k % N) * CELL, by + (k / N) * CELL, bx + (k % N + 1) * CELL, by + (k / N + 1) * CELL, (a << 24) | 0xFFFFFF);
        }
        r.draw();

        // Vorrat: drei Formen
        trayY = by + bw + 12;
        slotW = (w - 8) / 3;
        trayX0 = x + 4;
        GameGfx.Rects tr = new GameGfx.Rects(g);
        for (int i = 0; i < 3; i++) {
            int sx = trayX0 + i * slotW;
            boolean hover = tray[i] != null && dragging < 0 && mouseX >= sx && mouseX < sx + slotW
                    && mouseY >= trayY && mouseY < trayY + 5 * TRAY_CELL + 8;
            if (hover) tr.rect(sx + 1, trayY, sx + slotW - 1, trayY + 5 * TRAY_CELL + 8, 0x22FFFFFF);
        }
        tr.draw();
        t = new GameGfx.Tiles(g);
        for (int i = 0; i < 3; i++) {
            Piece p = tray[i];
            if (p == null || i == dragging) continue;
            boolean usable = fitsAnywhere(p);
            int ox = trayX0 + i * slotW + (slotW - p.w * TRAY_CELL) / 2;
            int oy = trayY + 4 + (5 * TRAY_CELL - p.h * TRAY_CELL) / 2;
            for (int j = 0; j < p.h; j++)
                for (int k = 0; k < p.w; k++)
                    if (p.cells[j][k]) t.cell(tex[p.texture], ox + k * TRAY_CELL, oy + j * TRAY_CELL, TRAY_CELL, usable ? 0xFFFFFFFF : 0x66808080);
        }
        // gezogene Form in voller Groesse unter der Maus
        if (dragging >= 0) {
            Piece p = tray[dragging];
            int lx = dragLeft(), ly = dragTop();
            for (int j = 0; j < p.h; j++)
                for (int k = 0; k < p.w; k++)
                    if (p.cells[j][k]) t.cell(tex[p.texture], lx + k * CELL, ly + j * CELL, CELL, 0xEEFFFFFF);
        }
        t.draw();
        r = new GameGfx.Rects(g);
        for (int i = 0; i < 3; i++) {
            Piece p = tray[i];
            if (p == null || i == dragging) continue;
            int ox = trayX0 + i * slotW + (slotW - p.w * TRAY_CELL) / 2;
            int oy = trayY + 4 + (5 * TRAY_CELL - p.h * TRAY_CELL) / 2;
            for (int j = 0; j < p.h; j++)
                for (int k = 0; k < p.w; k++)
                    if (p.cells[j][k]) r.bevel(ox + k * TRAY_CELL, oy + j * TRAY_CELL, TRAY_CELL, 0x55FFFFFF, 0x66000000);
        }
        if (dragging >= 0) {
            Piece p = tray[dragging];
            int lx = dragLeft(), ly = dragTop();
            for (int j = 0; j < p.h; j++)
                for (int k = 0; k < p.w; k++)
                    if (p.cells[j][k]) r.bevel(lx + k * CELL, ly + j * CELL, CELL, 0x55FFFFFF, 0x66000000);
        }
        r.draw();

        int hy = trayY + 5 * TRAY_CELL + 12;
        if (noMoveTimer > 0) GameGfx.smallCentered(g, "Keine Form passt mehr!", x + w / 2, hy, 0xFFFF6B6B, true);
        else GameGfx.smallCentered(g, "Formen ins Feld ziehen   Esc: Pause", x + w / 2, hy, 0xFF8E8E99, false);
    }

    private java.util.Set<Integer> clearsIf(Piece p, int col, int row) {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        boolean[][] filled = new boolean[N][N];
        for (int r = 0; r < N; r++) for (int c = 0; c < N; c++) filled[r][c] = board[r][c] >= 0;
        for (int j = 0; j < p.h; j++) for (int i = 0; i < p.w; i++) if (p.cells[j][i]) filled[row + j][col + i] = true;
        for (int r = 0; r < N; r++) {
            boolean full = true;
            for (int c = 0; c < N; c++) full &= filled[r][c];
            if (full) for (int c = 0; c < N; c++) out.add(r * N + c);
        }
        for (int c = 0; c < N; c++) {
            boolean full = true;
            for (int r = 0; r < N; r++) full &= filled[r][c];
            if (full) for (int r = 0; r < N; r++) out.add(r * N + c);
        }
        return out;
    }

    // ------------------------------------------------------------ fuer den Testlauf

    /** Reihe 7 fast voll machen und eine lange Form in den Vorrat legen. */
    void debugSetup() {
        for (int c = 0; c < N - 4; c++) board[7][c] = c % TEXTURES.length;
        for (int r = 3; r < 7; r++) board[r][0] = 4;
        board[6][1] = 2;
        board[5][1] = 6;
        tray[0] = new Piece(new String[]{"####"}, 1);
        tray[1] = new Piece(new String[]{"##", "##"}, 4);
        tray[2] = new Piece(new String[]{"###", "#..", "#.."}, 6);
    }

    /** Mitte der Form i im Vorrat (Handy-Pixel), zum Anfassen. */
    int[] debugTrayCenter(int i) {
        return new int[]{trayX0 + i * slotW + slotW / 2, trayY + 4 + 5 * TRAY_CELL / 2};
    }

    /** Mitte des Feldes (col, row) fuer eine Form der Groesse w x h, damit sie dort einrastet. */
    int[] debugBoardPoint(int i, int col, int row) {
        Piece p = tray[i];
        return new int[]{bx + col * CELL + p.w * CELL / 2, by + row * CELL + p.h * CELL / 2};
    }

    /** Feld fast voll machen, so dass nichts mehr passt. */
    void debugFillUp() {
        for (int r = 0; r < N; r++) for (int c = 0; c < N; c++) if ((r + c) % 2 == 0 || r % 3 == 0 && c % 3 != 2) board[r][c] = (r + c) % TEXTURES.length;
        for (int r = 0; r < N; r++) board[r][(r * 3) % N] = -1;
        tray[0] = new Piece(new String[]{"###", "###", "###"}, 0);
        tray[1] = new Piece(new String[]{"#####"}, 3);
        tray[2] = null;
        checkMoves();
    }
}
