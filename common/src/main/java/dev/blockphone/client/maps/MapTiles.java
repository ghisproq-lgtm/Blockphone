package dev.blockphone.client.maps;

import dev.blockphone.client.PhoneImageTexture;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.blockphone.Blockphone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Die Karte der Umgebung als Kacheln (128 x 128 Bloecke = 8 x 8 Chunks, ein Pixel pro Block).
 * Ein Chunk wird nur berechnet, wenn er neu ist oder eine Weile nicht mehr (nahe beim Spieler
 * oefter, weiter weg selten), und nur solange die Karte offen ist, mit festem Zeitbudget pro Tick.
 * Was einmal berechnet wurde, bleibt bis zum Verlassen der Welt/des Servers im Speicher,
 * auch wenn der Chunk nicht mehr geladen ist.
 */
public final class MapTiles {
    private MapTiles() {}

    static final int REGION = 128;                     // Bloecke pro Kachel
    private static final int CHUNKS = REGION / 16;
    private static final long BUDGET_NS = 1_500_000;    // normal hoechstens 1,5 ms pro Tick
    private static final long BUDGET_NEW_NS = 3_000_000; // 3 ms, solange noch nie gesehene Chunks sichtbar sind
    private static final int MAX_REGIONS = 160;         // ~10 MB Bilder
    private static final int NO_CEILING = Integer.MIN_VALUE;
    static final int UNKNOWN_HEIGHT = Integer.MIN_VALUE;
    private static final int VOID_COLOR = 0xFF282220;   // ABGR, fuer Stellen ohne Bloecke (Ende)

    private static final class Region {
        final ResourceKey<Level> dim;
        final int rx, rz;
        final ResourceLocation id;
        final NativeImage image;
        final PhoneImageTexture texture;
        final long[] chunkTime = new long[CHUNKS * CHUNKS]; // 0 = noch nie berechnet
        final short[] heights = new short[REGION * REGION];
        boolean dirty;
        long lastUsed;

        Region(ResourceKey<Level> dim, int rx, int rz) {
            this.dim = dim;
            this.rx = rx;
            this.rz = rz;
            this.image = new NativeImage(NativeImage.Format.RGBA, REGION, REGION, true);
            String d = dim.location().toString().replaceAll("[^a-z0-9_.-]", "_");
            this.id = ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID,
                    ("map/" + d + "/" + rx + "_" + rz).toLowerCase(Locale.ROOT).replace('-', 'm'));
            this.texture = PhoneImageTexture.register(id, image);
            java.util.Arrays.fill(heights, Short.MIN_VALUE);
        }
    }

    private static final Map<ResourceKey<Level>, Map<Long, Region>> REGIONS = new HashMap<>();
    private static int lastCeilingY = NO_CEILING;
    private static int regionCount;

    private static long key(int rx, int rz) {
        return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
    }

    private static Map<Long, Region> regions(ResourceKey<Level> dim) {
        return REGIONS.computeIfAbsent(dim, d -> new HashMap<>());
    }

    // ------------------------------------------------------------ Berechnen

    /**
     * Rechnet die Chunks im sichtbaren Bereich (Blockkoordinaten), die neu oder veraltet sind.
     * Nur waehrend die Karte offen ist (20 mal pro Sekunde).
     */
    static void update(double minX, double minZ, double maxX, double maxZ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) return;
        ResourceKey<Level> dim = level.dimension();
        Map<Long, Region> regs = regions(dim);

        // Nether usw.: Dach aus Grundgestein, darum ab Hoehe des Spielers nach unten schauen
        int startY = NO_CEILING;
        if (level.dimensionType().hasCeiling()) {
            startY = Mth.clamp(player.getBlockY() + 2, level.getMinBuildHeight() + 1, level.getMaxBuildHeight());
            if (lastCeilingY != NO_CEILING && Math.abs(startY - lastCeilingY) > 3) {
                // andere Hoehe: alles neu, aber das alte Bild bleibt, bis es ersetzt ist
                for (Region r : regs.values()) java.util.Arrays.fill(r.chunkTime, 1L);
            }
            if (lastCeilingY == NO_CEILING || Math.abs(startY - lastCeilingY) > 3) lastCeilingY = startY;
            startY = lastCeilingY;
        }

        int pcx = player.getBlockX() >> 4, pcz = player.getBlockZ() >> 4;
        int rd = mc.options.getEffectiveRenderDistance() + 1;
        int cx0 = Math.max((Mth.floor(minX) >> 4) - 1, pcx - rd);
        int cx1 = Math.min((Mth.floor(maxX) >> 4) + 1, pcx + rd);
        int cz0 = Math.max((Mth.floor(minZ) >> 4) - 1, pcz - rd);
        int cz1 = Math.min((Mth.floor(maxZ) >> 4) + 1, pcz + rd);
        if (cx0 > cx1 || cz0 > cz1) return;

        double midX = (minX + maxX) / 32.0, midZ = (minZ + maxZ) / 32.0;
        long now = System.currentTimeMillis();
        List<long[]> todo = new ArrayList<>();
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                Region r = regs.get(key(cx >> 3, cz >> 3));
                long t = r == null ? 0 : r.chunkTime[(cz & 7) * CHUNKS + (cx & 7)];
                int near = Math.max(Math.abs(cx - pcx), Math.abs(cz - pcz));
                long maxAge = near <= 1 ? 1_000 : near <= 4 ? 5_000 : 20_000;
                if (t != 0 && now - t < maxAge) continue;
                double dx = cx + 0.5 - midX, dz = cz + 0.5 - midZ;
                long score = (t == 0 ? 0 : 1_000_000_000L) + (long) (dx * dx + dz * dz);
                todo.add(new long[]{score, cx, cz});
            }
        }
        if (todo.isEmpty()) return;
        todo.sort((a, b) -> Long.compare(a[0], b[0]));

        long deadline = System.nanoTime() + (todo.get(0)[0] < 1_000_000_000L ? BUDGET_NEW_NS : BUDGET_NS);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (long[] c : todo) {
            int cx = (int) c[1], cz = (int) c[2];
            LevelChunk chunk = loaded(level, cx, cz);
            if (chunk != null) {
                Region r = regs.get(key(cx >> 3, cz >> 3));
                if (r == null) {
                    r = new Region(dim, cx >> 3, cz >> 3);
                    regs.put(key(r.rx, r.rz), r);
                    regionCount++;
                    r.lastUsed = now;
                }
                computeChunk(level, chunk, r, pos, startY);
                r.chunkTime[(cz & 7) * CHUNKS + (cx & 7)] = now;
            }
            if (System.nanoTime() > deadline) break;
        }
        if (regionCount > MAX_REGIONS) evict();
    }

    private static LevelChunk loaded(ClientLevel level, int cx, int cz) {
        return (LevelChunk) level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
    }

    private static void computeChunk(ClientLevel level, LevelChunk chunk, Region r, BlockPos.MutableBlockPos pos, int startY) {
        int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
        int minY = level.getMinBuildHeight();
        // Hoehen der Reihe noerdlich davon (fuer die Schattierung wie bei echten Karten)
        int[] north = new int[16];
        LevelChunk northChunk = loaded(level, chunk.getPos().x, chunk.getPos().z - 1);
        int[] tmp = new int[2];
        for (int lx = 0; lx < 16; lx++) {
            if (northChunk != null) {
                column(level, northChunk, pos, bx + lx, bz - 1, startY, minY, tmp);
                north[lx] = tmp[0];
            } else {
                north[lx] = UNKNOWN_HEIGHT;
            }
        }
        int px0 = (chunk.getPos().x & 7) * 16, pz0 = (chunk.getPos().z & 7) * 16;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int wx = bx + lx, wz = bz + lz;
                int color = column(level, chunk, pos, wx, wz, startY, minY, tmp);
                int h = tmp[0], depth = tmp[1];
                int hn = north[lx] == UNKNOWN_HEIGHT ? h : north[lx];
                north[lx] = h;
                int odd = (wx + wz) & 1;
                MapColor.Brightness b;
                if (depth > 0) {
                    double d = depth * 0.1 + odd * 0.2;
                    b = d < 0.5 ? MapColor.Brightness.HIGH : d > 0.9 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                } else {
                    double d = (h - hn) * 4.0 / 5.0 + (odd - 0.5) * 0.4;
                    b = d > 0.6 ? MapColor.Brightness.HIGH : d < -0.6 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                }
//? if >=26.4 {
/*                int abgr = color < 0 ? VOID_COLOR : net.minecraft.util.ARGB.toABGR(MapColor.byId(color).calculateARGBColor(b));
*///?} else {
                int abgr = color < 0 ? VOID_COLOR : MapColor.byId(color).calculateRGBColor(b);
//?}
                PhoneImageTexture.putAbgr(r.image, px0 + lx, pz0 + lz, abgr);
                r.heights[(pz0 + lz) * REGION + px0 + lx] = (short) Mth.clamp(h, Short.MIN_VALUE + 1, Short.MAX_VALUE);
            }
        }
        r.dirty = true;
    }

    /**
     * Oberster sichtbarer Block einer Spalte wie bei Minecraft-Karten.
     * Gibt die Kartenfarbe (ID) zurueck, -1 = nichts da. out[0] = Hoehe, out[1] = Wassertiefe.
     */
    private static int column(ClientLevel level, LevelChunk c, BlockPos.MutableBlockPos pos, int wx, int wz,
                              int startY, int minY, int[] out) {
        int y = startY == NO_CEILING ? c.getHeight(Heightmap.Types.WORLD_SURFACE, wx & 15, wz & 15) + 1 : startY;
        BlockState state = null;
        MapColor color = MapColor.NONE;
        if (y > minY + 1) {
            do {
                pos.set(wx, --y, wz);
                state = c.getBlockState(pos);
                color = state.getMapColor(level, pos);
            } while (color == MapColor.NONE && y > minY);
        }
        int depth = 0;
        if (state != null && color != MapColor.NONE && y > minY && !state.getFluidState().isEmpty()) {
            int y2 = y - 1;
            BlockState below;
            do {
                pos.set(wx, y2--, wz);
                below = c.getBlockState(pos);
                depth++;
            } while (y2 > minY && depth < 12 && !below.getFluidState().isEmpty());
        }
        out[0] = y;
        out[1] = depth;
        return color == MapColor.NONE ? -1 : color.id;
    }

    // ------------------------------------------------------------ Zeichnen

    /**
     * Zeichnet alle bekannten Kacheln. (scx, scy) = Bildschirmpunkt der Kartenmitte (centerX, centerZ),
     * zoom = Pixel pro Block. Vorher die Schere auf die Kartenflaeche setzen.
     */
    static void draw(GuiGraphics g, double centerX, double centerZ, float zoom, float scx, float scy,
                     int x0, int y0, int x1, int y1) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Map<Long, Region> regs = regions(level.dimension());
        if (regs.isEmpty()) return;
        double minX = centerX + (x0 - scx) / zoom, maxX = centerX + (x1 - scx) / zoom;
        double minZ = centerZ + (y0 - scy) / zoom, maxZ = centerZ + (y1 - scy) / zoom;
        int rx0 = Mth.floor(minX) >> 7, rx1 = Mth.floor(maxX) >> 7;
        int rz0 = Mth.floor(minZ) >> 7, rz1 = Mth.floor(maxZ) >> 7;
        int baseX = Mth.floor(centerX), baseZ = Mth.floor(centerZ);
        long now = System.currentTimeMillis();

        g.flush();
//? if <26.4 {
        RenderSystem.enableBlend();
//?}
//? if <26.4 {
        RenderSystem.defaultBlendFunc();
//?}
        g.pose().pushPose();
        // ein gemeinsamer Ursprung, damit zwischen den Kacheln keine Fugen entstehen
//? if >=26.4 {
/*        g.pose().translate(scx - (float) ((centerX - baseX) * zoom), scy - (float) ((centerZ - baseZ) * zoom));
*///?} else {
        g.pose().translate(scx - (float) ((centerX - baseX) * zoom), scy - (float) ((centerZ - baseZ) * zoom), 0);
//?}
//? if >=26.4 {
/*        g.pose().scale(zoom, zoom);
*///?} else {
        g.pose().scale(zoom, zoom, 1f);
//?}
        for (int rz = rz0; rz <= rz1; rz++) {
            for (int rx = rx0; rx <= rx1; rx++) {
                Region r = regs.get(key(rx, rz));
                if (r == null) continue;
                if (r.dirty) {
                    r.texture.upload();
                    r.dirty = false;
                }
                r.lastUsed = now;
                dev.blockphone.client.PhoneTextures.blit(g, r.id, rx * REGION - baseX, rz * REGION - baseZ, 0f, 0f, REGION, REGION, REGION, REGION);
            }
        }
        g.pose().popPose();
//? if <26.4 {
        RenderSystem.disableBlend();
//?}
    }

    /** Hoehe des obersten Blocks an dieser Stelle, wenn schon berechnet, sonst {@link #UNKNOWN_HEIGHT}. */
    static int heightAt(ResourceKey<Level> dim, int x, int z) {
        Map<Long, Region> regs = REGIONS.get(dim);
        if (regs == null) return UNKNOWN_HEIGHT;
        Region r = regs.get(key(x >> 7, z >> 7));
        if (r == null) return UNKNOWN_HEIGHT;
        short h = r.heights[(z & 127) * REGION + (x & 127)];
        return h == Short.MIN_VALUE ? UNKNOWN_HEIGHT : h;
    }

    // ------------------------------------------------------------ Aufraeumen

    /** Zu viele Kacheln: die am laengsten nicht gezeigten weg. */
    private static void evict() {
        List<Region> all = new ArrayList<>();
        for (Map<Long, Region> m : REGIONS.values()) all.addAll(m.values());
        all.sort((a, b) -> Long.compare(a.lastUsed, b.lastUsed));
        int remove = all.size() - MAX_REGIONS * 3 / 4;
        for (int i = 0; i < remove; i++) {
            Region r = all.get(i);
            REGIONS.get(r.dim).remove(key(r.rx, r.rz));
            release(r);
        }
        regionCount = all.size() - Math.max(0, remove);
    }

    private static void release(Region r) {
        PhoneImageTexture.release(r.id); // schliesst auch das Bild
    }

    /** Beim Verlassen der Welt / des Servers. */
    public static void clear() {
        for (Map<Long, Region> m : REGIONS.values()) {
            for (Iterator<Region> it = m.values().iterator(); it.hasNext(); ) {
                release(it.next());
                it.remove();
            }
        }
        REGIONS.clear();
        regionCount = 0;
        lastCeilingY = NO_CEILING;
    }
}
