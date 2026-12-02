package net.petsmc.xmas.games.spleef;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Decor;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Pattern;
import net.petsmc.xmas.build.Pos;
import net.petsmc.xmas.build.Shapes;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The "Snow Globe" map, built entirely from code (pure computation: safe off the main thread).
 *
 * <pre>
 *   y 130  top of the glass dome (sphere radius 30 round 0,100,0)
 *   y 120+ hanging gold star + baubles (chandelier)
 *   y 114  lobby balcony: a wooden ring deck r 15.5 .. glass, glass-pane railing on the inner edge
 *   y 106  floor 3 (top)    snow r 11.5 + gold/colour rim to 12.5 (players start here)
 *          (snowflake + rim colour: top light blue, middle red, bottom green)
 *   y  98  floor 2 (middle) snow r 13.5 + rim to 14.5
 *   y  90  floor 1 (bottom) snow r 15.5 + rim to 16.5           (alive players below y 90 are out)
 *   y 77-88 miniature snowy village at the bottom of the globe (nobody ever lands on it)
 *   y 55-75 wooden pedestal with gold bands and a red "MERRY CHRISTMAS" ribbon
 *   y  54  snowy plaza island (r ~60) with giant trees, houses, candy canes, lamps, snowmen
 * </pre>
 */
final class SpleefMap {

    private SpleefMap() {
    }

    // ---- geometry (block coordinates)
    static final int CX = 0, CZ = 0, CY = 100;
    /** Glass sphere radius. */
    static final double R = 30;
    /** Floor block rows, bottom to top. */
    static final int[] FLOOR_Y = {90, 98, 106};
    /** Snow radius of each floor (the rim ring adds one block). */
    static final double[] FLOOR_R = {15.5, 13.5, 11.5};
    static final int BALCONY_Y = 114;
    static final double BALCONY_INNER = 15.5;
    static final int GROUND_Y = 54;
    static final int BASE_Y = 55;
    static final int BASE_TOP = 75;
    static final int VILLAGE_Y = 77;
    static final double ISLAND_R = 58;

    // ---- blocks
    private static final BlockData SNOW = Palette.SNOW_BLOCK;
    private static final BlockData LIGHT_BLUE = Palette.of(Material.LIGHT_BLUE_CONCRETE);
    /** Snowflake + rim colour per floor (bottom holly green, middle peppermint red, top ice blue). */
    private static final BlockData[] MOTIF = {Palette.of(Material.GREEN_CONCRETE), Palette.of(Material.RED_CONCRETE), LIGHT_BLUE};
    private static final BlockData GOLD = Palette.GOLD;
    private static final BlockData SEA_LANTERN = Palette.SEA_LANTERN;
    private static final BlockData PACKED_ICE = Palette.PACKED_ICE;
    private static final BlockData QUARTZ = Palette.QUARTZ;
    private static final BlockData DARK_OAK_PLANKS = Palette.DARK_OAK_PLANKS;
    private static final BlockData DARK_OAK_LOG = Palette.axis("dark_oak_log", 'y');
    private static final BlockData STRIPPED_DARK_OAK = Palette.axis("stripped_dark_oak_log", 'y');
    private static final BlockData RED = Palette.RED;
    private static final BlockData RED_NETHER = Palette.of(Material.RED_NETHER_BRICKS);

    // =====================================================================================
    // Floors (the reset blueprint) + the per-block melt rings
    // =====================================================================================

    /** One breakable floor block: position, original block and its melt ring (0 = outermost). */
    record FloorBlock(int x, int y, int z, BlockData data, int ring) {
    }

    /** Every floor block of the three floors (rims included). */
    static List<FloorBlock> floorBlocks() {
        List<FloorBlock> out = new ArrayList<>();
        for (int f = 0; f < FLOOR_Y.length; f++) {
            int y = FLOOR_Y[f];
            double r = FLOOR_R[f];
            double rot = f * Math.PI / 6 + 0.26;
            Set<Long> motif = snowflake(r, rot, f < FLOOR_Y.length - 1);
            int ir = (int) Math.ceil(r + 1) + 1;
            for (int dx = -ir; dx <= ir; dx++)
                for (int dz = -ir; dz <= ir; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    int x = CX + dx, z = CZ + dz;
                    BlockData b;
                    if (Shapes.inCircle(dx, dz, r)) {
                        b = motif.contains(key(dx, dz)) ? MOTIF[f] : SNOW;
                    } else if (Shapes.inCircle(dx, dz, r + 1)) {
                        b = rim(dx, dz, r, MOTIF[f]);
                    } else {
                        continue;
                    }
                    int ring = Math.max(0, (int) Math.floor(r + 1.2 - d));
                    out.add(new FloorBlock(x, y, z, b, ring));
                }
        }
        return out;
    }

    /** The floors only (pasted on every reset). */
    static Blueprint floors(List<FloorBlock> blocks) {
        Blueprint bp = new Blueprint(blocks.size() + 16);
        for (FloorBlock fb : blocks) bp.set(fb.x(), fb.y(), fb.z(), fb.data());
        return bp;
    }

    private static long key(int dx, int dz) {
        return ((long) dx << 32) ^ (dz & 0xffffffffL);
    }

    /**
     * Six-armed snowflake (arms + one or two pairs of branches + hexagon centre) as a set of cells.
     * The small top floor gets one pair only, so it reads as a snowflake and not as blobs.
     */
    private static Set<Long> snowflake(double r, double rot, boolean twoBranches) {
        Set<Long> s = new HashSet<>();
        double len = r - 2.5;
        for (int k = 0; k < 6; k++) {
            double a = rot + k * Math.PI / 3;
            double ca = Math.cos(a), sa = Math.sin(a);
            for (double t = 2.0; t <= len; t += 0.25) s.add(key((int) Math.round(ca * t), (int) Math.round(sa * t)));
            for (double at : twoBranches ? new double[]{0.48, 0.74} : new double[]{0.55}) {
                double bx = ca * len * at, bz = sa * len * at;
                double bl = len * (at < 0.6 ? 0.30 : 0.20);
                for (int sg = -1; sg <= 1; sg += 2) {
                    double b = a + sg * Math.PI / 3;
                    for (double t = 0; t <= bl; t += 0.25)
                        s.add(key((int) Math.round(bx + Math.cos(b) * t), (int) Math.round(bz + Math.sin(b) * t)));
                }
            }
        }
        // hexagon ring round the centre
        for (double a = 0; a < 2 * Math.PI; a += 0.05) s.add(key((int) Math.round(Math.cos(a) * 1.6), (int) Math.round(Math.sin(a) * 1.6)));
        return s;
    }

    /**
     * Gold / floor-colour rim with a sea-lantern gem every few blocks. No ice: the rim is walked
     * on, and a slippery edge would slide players off the floor.
     */
    private static BlockData rim(int dx, int dz, double r, BlockData accent) {
        double a = Math.atan2(dz, dx) + Math.PI;
        int idx = (int) Math.floor(a * (r + 1) / 2.0);
        return switch (Math.floorMod(idx, 4)) {
            case 0 -> GOLD;
            case 2 -> Math.floorMod(idx / 4, 2) == 0 ? SEA_LANTERN : GOLD;
            default -> accent;
        };
    }

    // =====================================================================================
    // The whole map
    // =====================================================================================

    static Blueprint full() {
        Blueprint bp = new Blueprint(400_000);
        island(bp);
        plaza(bp);
        pedestal(bp);
        globeInterior(bp);
        village(bp);
        for (FloorBlock fb : floorBlocks()) bp.set(fb.x(), fb.y(), fb.z(), fb.data());
        underFloorLights(bp);
        balcony(bp);
        chandelier(bp);
        glass(bp); // last: the shell always wins over anything that pokes into it
        return bp;
    }

    // ---------------------------------------------------------------- helpers

    /** Squared distance from the globe centre. */
    private static double d2(int x, int y, int z) {
        double dx = x - CX, dy = y - CY, dz = z - CZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Strictly inside the glass (not the shell). */
    static boolean inside(int x, int y, int z) {
        return d2(x, y, z) < (R - 0.75) * (R - 0.75);
    }

    /** Inside the glass or in the shell itself (fills reach the glass with no gap). */
    private static boolean withinShell(int x, int y, int z) {
        return d2(x, y, z) <= (R + 0.3) * (R + 0.3);
    }

    /** Horizontal radius of the glass interior at height y. */
    private static double innerRadius(int y) {
        double h = y - CY;
        double rr = (R - 0.75) * (R - 0.75) - h * h;
        return rr <= 0 ? 0 : Math.sqrt(rr);
    }

    private static double rad(int x, int z) {
        return Math.sqrt((x - CX) * (x - CX) + (z - CZ) * (z - CZ));
    }

    // ---------------------------------------------------------------- glass

    private static void glass(Blueprint bp) {
        BlockData g = Palette.GLASS;
        BlockData white = Palette.of(Material.WHITE_STAINED_GLASS);
        BlockData blue = Palette.of(Material.LIGHT_BLUE_STAINED_GLASS);
        Pattern p = (x, y, z) -> {
            if (y <= BASE_TOP) return null;
            double r = Shapes.rand01(4242, x, y, z);
            return r < 0.025 ? blue : r < 0.045 ? white : g;
        };
        Shapes.sphere(bp, CX, CY, CZ, R, p, true);
    }

    // ---------------------------------------------------------------- island + plaza ground

    private static double islandEdge(double a) {
        return ISLAND_R + 2.5 * Math.sin(a * 5 + 0.7) + 1.5 * Math.sin(a * 11 + 2.1);
    }

    private static boolean onIsland(int x, int z) {
        double r = rad(x, z);
        return r <= islandEdge(Math.atan2(z - CZ, x - CX));
    }

    /** Path cells: a ring round the pedestal and four radial paths. */
    private static boolean onPath(int x, int z) {
        double r = rad(x, z);
        if (r >= 26.5 && r <= 31.5) return true;
        if (r > 31 && (Math.abs(x - CX) <= 2 || Math.abs(z - CZ) <= 2)) return true;
        return false;
    }

    private static void island(Blueprint bp) {
        BlockData stone = Palette.of(Material.STONE), andesite = Palette.of(Material.ANDESITE);
        BlockData calcite = Palette.of(Material.CALCITE), tuff = Palette.of(Material.TUFF);
        int ir = (int) ISLAND_R + 6;
        Random rnd = new Random(9001);
        List<int[]> spikes = new ArrayList<>();
        for (int x = CX - ir; x <= CX + ir; x++)
            for (int z = CZ - ir; z <= CZ + ir; z++) {
                if (!onIsland(x, z)) continue;
                double r = rad(x, z), edge = islandEdge(Math.atan2(z - CZ, x - CX));
                double t = Math.min(1, r / edge);
                double depth = 4 + (1 - Math.pow(t, 1.6)) * 26 + Shapes.noise2(31, x, z, 7) * 5;
                int bottom = GROUND_Y - (int) depth;
                for (int y = bottom; y < GROUND_Y; y++) {
                    boolean shell = y <= bottom + 2 || y >= GROUND_Y - 3;
                    if (!shell) continue;
                    BlockData b;
                    if (y >= GROUND_Y - 2) b = SNOW;
                    else {
                        double n = Shapes.rand01(55, x, y, z);
                        double band = Shapes.noise2(66, x + y * 3, z, 6);
                        b = band > 0.72 ? PACKED_ICE : n < 0.25 ? andesite : n < 0.35 ? tuff : n < 0.42 ? calcite : stone;
                    }
                    bp.set(x, y, z, b);
                }
                // snowy cliff faces near the edge
                if (edge - r < 2.2) {
                    for (int y = GROUND_Y - 6; y < GROUND_Y; y++)
                        if (bp.solid(x, y, z) && Shapes.rand01(77, x, y, z) < 0.6) bp.set(x, y, z, SNOW);
                }
                if (r > 18 && r < edge - 4 && Shapes.rand01(123, x, 0, z) < 0.004) spikes.add(new int[]{x, bottom - 1, z});
            }
        for (int[] s : spikes) Decor.iceSpike(bp, s[0], s[1], s[2], 5 + rnd.nextInt(9), true, rnd.nextLong());
    }

    private static void plaza(Blueprint bp) {
        BlockData sb = Palette.STONE_BRICKS, cracked = Palette.of(Material.CRACKED_STONE_BRICKS);
        BlockData pand = Palette.of(Material.POLISHED_ANDESITE), cobble = Palette.COBBLESTONE;
        int ir = (int) ISLAND_R + 6;
        Random rnd = new Random(77);
        List<int[]> mounds = new ArrayList<>();
        for (int[] p : Shapes.scatter(rnd, -ir, -ir, ir, ir, 40, 10)) {
            if (rad(p[0], p[1]) > 34 && !onPathNear(p[0], p[1], 5)) mounds.add(p);
        }
        for (int x = CX - ir; x <= CX + ir; x++)
            for (int z = CZ - ir; z <= CZ + ir; z++) {
                if (!onIsland(x, z)) continue;
                double r = rad(x, z);
                if (r < 26) continue; // under the pedestal
                if (onPath(x, z)) {
                    double n = Shapes.rand01(5, x, 0, z);
                    bp.set(x, GROUND_Y, z, n < 0.45 ? sb : n < 0.65 ? pand : n < 0.78 ? cracked : n < 0.88 ? cobble : SNOW);
                    if (Shapes.rand01(6, x, 1, z) < 0.18) bp.set(x, GROUND_Y + 1, z, Palette.snowLayer(1));
                    continue;
                }
                bp.set(x, GROUND_Y, z, SNOW);
                double n = Shapes.noise2(808, x, z, 8.0);
                int eighths = n < 0.35 ? 0 : (int) ((n - 0.35) / 0.65 * 5) + 1;
                for (int[] m : mounds) {
                    double dd = Math.hypot(x - m[0], z - m[1]);
                    double mr = 3.5 + (Math.floorMod(m[0] * 31 + m[1], 3));
                    if (dd < mr) eighths += (int) ((1 - (dd / mr) * (dd / mr)) * 20);
                }
                int full = eighths / 8, rem = eighths % 8;
                for (int k = 1; k <= full; k++) bp.set(x, GROUND_Y + k, z, SNOW);
                if (rem > 0) bp.set(x, GROUND_Y + full + 1, z, Palette.snowLayer(rem));
            }
        decoratePlaza(bp);
    }

    private static boolean onPathNear(int x, int z, int margin) {
        double r = rad(x, z);
        if (r >= 26.5 - margin && r <= 31.5 + margin) return true;
        return Math.abs(x - CX) <= 2 + margin || Math.abs(z - CZ) <= 2 + margin;
    }

    /** Clears the ground decorations (snow layers / mounds) in a box so an object stands flat. */
    private static void flatten(Blueprint bp, int x1, int z1, int x2, int z2) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                for (int y = GROUND_Y + 1; y <= GROUND_Y + 4; y++) {
                    if (bp.has(x, y, z)) bp.remove(x, y, z);
                }
    }

    private static void decoratePlaza(Blueprint bp) {
        int gy = GROUND_Y + 1;
        Random rnd = new Random(2025);

        // ---- four giant trees on the diagonals, presents underneath
        double[] diag = {Math.PI / 4, 3 * Math.PI / 4, 5 * Math.PI / 4, 7 * Math.PI / 4};
        int[] giantH = {42, 38, 44, 40};
        List<int[]> taken = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            int tx = CX + (int) Math.round(Math.cos(diag[i]) * 42), tz = CZ + (int) Math.round(Math.sin(diag[i]) * 42);
            flatten(bp, tx - 3, tz - 3, tx + 3, tz + 3);
            Decor.christmasTree(bp, tx, gy, tz, giantH[i], 500 + i);
            Decor.presentsAround(bp, tx, gy, tz, 8.5, 9, 600 + i);
            taken.add(new int[]{tx, tz, 16});
        }

        // ---- houses round the edge, facing the globe (two per quadrant)
        int h = 0;
        for (int i = 0; i < 4; i++) {
            for (int s = -1; s <= 1; s += 2) {
                double a = diag[i] + s * 0.5;
                int hx = CX + (int) Math.round(Math.cos(a) * 47), hz = CZ + (int) Math.round(Math.sin(a) * 47);
                Dir door = Dir.toward(hx, hz, CX, CZ);
                int w = door.alongX() ? 7 : 9, d = door.alongX() ? 9 : 7;
                int x0 = hx - w / 2, z0 = hz - d / 2;
                flatten(bp, x0 - 2, z0 - 2, x0 + w + 1, z0 + d + 1);
                for (int x = x0 - 1; x <= x0 + w; x++)
                    for (int z = z0 - 1; z <= z0 + d; z++) bp.set(x, GROUND_Y, z, SNOW);
                if ((h++ & 1) == 0) Decor.gingerbreadHouse(bp, x0, gy, z0, w, d, 5, door, 900 + h);
                else Decor.cabin(bp, x0, gy, z0, w, d, 5, door, 900 + h);
                taken.add(new int[]{hx, hz, 9});
            }
        }

        // ---- radial avenues: candy canes at the entrance, hooked lamps + string lights
        for (Dir dir : Dir.values()) {
            Dir side = dir.right();
            // giant candy canes flanking the avenue where it leaves the ring path
            for (int sg = -1; sg <= 1; sg += 2) {
                int cx = CX + dir.dx * 44 + side.dx * sg * 7, cz = CZ + dir.dz * 44 + side.dz * sg * 7;
                flatten(bp, cx - 2, cz - 2, cx + 2, cz + 2);
                Decor.candyCane(bp, cx, gy, cz, 14, sg > 0 ? side : side.opposite(), 2);
                taken.add(new int[]{cx, cz, 5});
            }
            for (int k = 40; k <= 54; k += 7) {
                int ax = CX + dir.dx * k + side.dx * 4, az = CZ + dir.dz * k + side.dz * 4;
                int bx = CX + dir.dx * k - side.dx * 4, bz = CZ + dir.dz * k - side.dz * 4;
                flatten(bp, ax, az, ax, az);
                flatten(bp, bx, bz, bx, bz);
                Decor.lampPost(bp, ax, gy, az, 6, side.opposite());
                Decor.lampPost(bp, bx, gy, bz, 6, side);
                Decor.stringLights(bp, new Pos(ax, gy + 6, az), new Pos(bx, gy + 6, bz), 1.5, k * 7L + dir.ordinal());
                taken.add(new int[]{ax, az, 3});
                taken.add(new int[]{bx, bz, 3});
            }
            // presents piled at the foot of each avenue
            for (int sg = -1; sg <= 1; sg += 2) {
                int px = CX + dir.dx * 33 + side.dx * sg * 5, pz = CZ + dir.dz * 33 + side.dz * sg * 5;
                Decor.present(bp, px - 1, gy, pz - 1, 3, 2, 3, rnd);
                int qx = CX + dir.dx * 36 + side.dx * sg * 4, qz = CZ + dir.dz * 36 + side.dz * sg * 4;
                Decor.present(bp, qx, gy, qz, 2, 1, 2, rnd);
            }
        }

        // ---- snowmen beside the east and west avenues, looking at the globe (never in front of
        // the lettering on the south side)
        for (Dir dir : new Dir[]{Dir.EAST, Dir.WEST}) {
            for (int sg = -1; sg <= 1; sg += 2) {
                int sx = CX + dir.dx * 38, sz = CZ + sg * 10;
                flatten(bp, sx - 4, sz - 4, sx + 4, sz + 4);
                Decor.snowman(bp, sx, gy, sz, sg < 0 ? 2 : 1, dir.opposite());
                taken.add(new int[]{sx, sz, 6});
            }
        }

        // ---- garlands of lights from the giant trees to the globe (seen from inside, too)
        for (int i = 0; i < 4; i++) {
            double ca = Math.cos(diag[i]), sa = Math.sin(diag[i]);
            for (int s = -1; s <= 1; s += 2) {
                double a = diag[i] + s * 0.16;
                Pos from = new Pos(CX + (int) Math.round(ca * 38), gy + giantH[i] - 12, CZ + (int) Math.round(sa * 38));
                Pos to = new Pos(CX + (int) Math.round(Math.cos(a) * 31.2), CY + 2, CZ + (int) Math.round(Math.sin(a) * 31.2));
                Decor.stringLights(bp, from, to, 2.5, 4040 + i * 2 + s, 2);
            }
        }

        // ---- smaller trees scattered round the edge of the plaza
        int placed = 0;
        for (int[] p : Shapes.scatter(rnd, -54, -54, 54, 54, 160, 7)) {
            if (placed >= 34) break;
            double r = rad(p[0], p[1]);
            if (r < 36 || r > ISLAND_R - 4 || onPathNear(p[0], p[1], 3)) continue;
            boolean clash = false;
            for (int[] t : taken) if (Math.hypot(t[0] - p[0], t[1] - p[1]) < t[2] + 3) clash = true;
            if (clash) continue;
            int th = 9 + rnd.nextInt(11);
            flatten(bp, p[0] - 1, p[1] - 1, p[0] + 1, p[1] + 1);
            Decor.christmasTree(bp, p[0], gy, p[1], th, 3000 + placed);
            taken.add(new int[]{p[0], p[1], 4});
            placed++;
        }

        // ---- lanterns round the ring path (on short spruce posts), presents at the pedestal
        for (int k = 0; k < 24; k++) {
            double a = k * Math.PI / 12 + Math.PI / 24;
            int x = CX + (int) Math.round(Math.cos(a) * 31.5), z = CZ + (int) Math.round(Math.sin(a) * 31.5);
            if (Math.abs(x) <= 3 || Math.abs(z) <= 3) continue;
            bp.set(x, gy, z, Palette.SPRUCE_FENCE);
            bp.set(x, gy + 1, z, Palette.SPRUCE_FENCE);
            bp.set(x, gy + 2, z, Palette.LANTERN);
        }
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            int x = CX + (int) Math.round(Math.cos(a) * 28), z = CZ + (int) Math.round(Math.sin(a) * 28);
            Decor.present(bp, x - 1, gy, z - 1, 2 + (k % 2), 1 + (k % 3 == 0 ? 1 : 0), 2, rnd);
        }

        // ---- ice spikes at the island's edge
        for (int k = 0; k < 10; k++) {
            double a = k * 2 * Math.PI / 10 + 0.3;
            if (Math.abs(Math.cos(a)) > 0.97 || Math.abs(Math.sin(a)) > 0.97) continue; // keep the avenues clear
            double er = islandEdge(a) - 3.5;
            int x = CX + (int) Math.round(Math.cos(a) * er), z = CZ + (int) Math.round(Math.sin(a) * er);
            Decor.iceSpikes(bp, x, gy, z, 2, 3, 7, false, 700 + k);
        }
    }

    // ---------------------------------------------------------------- pedestal

    /** Pedestal radius per row (y). */
    private static double baseR(int y) {
        return switch (y - BASE_Y) {
            case 0 -> 26.5;
            case 1 -> 25.6;
            case 2 -> 24.8;
            case 16 -> 24.6; // lip
            case 17 -> 23.6;
            case 18 -> 22.4;
            case 19 -> 21.2;
            case 20 -> 20.2;
            default -> 23.6;   // the drum
        };
    }

    // pixel font, 5 rows
    private static final String[][] GLYPHS = {
            {"M", "X...X", "XX.XX", "X.X.X", "X...X", "X...X"},
            {"E", "XXXX", "X...", "XXX.", "X...", "XXXX"},
            {"R", "XXXX.", "X...X", "XXXX.", "X..X.", "X...X"},
            {"Y", "X...X", ".X.X.", "..X..", "..X..", "..X.."},
            {"C", ".XXX", "X...", "X...", "X...", ".XXX"},
            {"H", "X..X", "X..X", "XXXX", "X..X", "X..X"},
            {"I", "XXX", ".X.", ".X.", ".X.", "XXX"},
            {"S", ".XXX", "X...", ".XX.", "...X", "XXX."},
            {"T", "XXXXX", "..X..", "..X..", "..X..", "..X.."},
            {"A", ".XX.", "X..X", "XXXX", "X..X", "X..X"},
            {"*", "X.X.X", ".XXX.", "XX.XX", ".XXX.", "X.X.X"},
            {" ", "..", "..", "..", "..", ".."},
    };

    /** Rows of lit pixels for a text: result[row] = boolean per column. */
    private static boolean[][] render(String text) {
        List<String[]> gl = new ArrayList<>();
        int w = 0;
        for (int i = 0; i < text.length(); i++) {
            String c = String.valueOf(text.charAt(i));
            for (String[] g : GLYPHS)
                if (g[0].equals(c)) {
                    gl.add(g);
                    w += g[1].length() + 1;
                }
        }
        w = Math.max(0, w - 1);
        boolean[][] out = new boolean[5][w];
        int col = 0;
        for (String[] g : gl) {
            for (int row = 0; row < 5; row++)
                for (int c = 0; c < g[row + 1].length(); c++)
                    if (g[row + 1].charAt(c) == 'X') out[row][col + c] = true;
            col += g[1].length() + 1;
        }
        return out;
    }

    /** Drum rows (y - BASE_Y) of the two lettering lines: MERRY on top, CHRISTMAS under it. */
    private static final int MERRY_TOP = 14, CHRISTMAS_TOP = 8;
    /** Angles (round the drum) of the small white snowflakes between the two lettering panels. */
    private static final double[] FLAKES = {0, 0.36, -0.36, Math.PI, Math.PI - 0.36, Math.PI + 0.36};

    /**
     * Gold lettering on the drum: "MERRY" over "CHRISTMAS", both centred on the south (the visit
     * view) and again on the north, each reading left to right from outside; white snowflakes on
     * the east and west in between. Null = no lettering at this angle / row.
     */
    private static BlockData drumLetter(double a, int row, boolean[][] merry, boolean[][] christmas, boolean[][] flake, double textR) {
        for (double centre : new double[]{Math.PI / 2, -Math.PI / 2}) {
            double diff = centre - a;
            diff = Math.atan2(Math.sin(diff), Math.cos(diff));
            boolean[][] t = row <= MERRY_TOP && row > MERRY_TOP - 5 ? merry
                    : row <= CHRISTMAS_TOP && row > CHRISTMAS_TOP - 5 ? christmas : null;
            if (t == null) continue;
            int pr = (t == merry ? MERRY_TOP : CHRISTMAS_TOP) - row;
            int s = (int) Math.floor(diff * textR + t[0].length / 2.0);
            if (s >= 0 && s < t[0].length) return t[pr][s] ? GOLD : null;
        }
        int fr = 11 - row; // flakes on rows 7..11 (the middle of the ribbon)
        if (fr < 0 || fr > 4) return null;
        for (double fa : FLAKES) {
            double diff = fa - a;
            diff = Math.atan2(Math.sin(diff), Math.cos(diff));
            int s = (int) Math.floor(diff * textR + 2.5);
            if (s >= 0 && s < 5 && flake[fr][s]) return Palette.WHITE;
        }
        return null;
    }

    private static void pedestal(Blueprint bp) {
        boolean[][] merry = render("MERRY"), christmas = render("CHRISTMAS");
        boolean[][] flake = render("*");
        double textR = 23.6;
        BlockData redWool = Palette.RED_WOOL;
        for (int y = BASE_Y; y <= BASE_TOP; y++) {
            double r = baseR(y);
            int row = y - BASE_Y;
            int ir = (int) Math.ceil(r) + 1;
            for (int dx = -ir; dx <= ir; dx++)
                for (int dz = -ir; dz <= ir; dz++) {
                    if (!Shapes.inCircle(dx, dz, r)) continue;
                    boolean outer = !Shapes.inCircle(dx, dz, r - 1.0);
                    boolean shell = !Shapes.inCircle(dx, dz, r - 2.2);
                    if (!shell && y != BASE_Y && y != BASE_TOP && y != BASE_Y + 1) continue; // hidden core
                    int x = CX + dx, z = CZ + dz;
                    double a = Math.atan2(dz, dx);
                    BlockData b = DARK_OAK_PLANKS;
                    if (outer) {
                        int col = (int) Math.floor((a + Math.PI) * r / 1.0);
                        switch (row) {
                            case 0 -> b = Math.floorMod(col, 2) == 0 ? STRIPPED_DARK_OAK : DARK_OAK_LOG;
                            case 1 -> b = DARK_OAK_PLANKS;
                            case 2 -> b = Math.floorMod(col, 10) == 0 ? SEA_LANTERN : GOLD;
                            case 3, 15 -> b = RED_NETHER; // a darker border round the red ribbon
                            case 16 -> b = Math.floorMod(col, 8) == 0 ? SEA_LANTERN : GOLD;
                            case 17 -> b = QUARTZ;
                            case 18 -> b = GOLD;
                            case 19 -> b = QUARTZ;
                            case 20 -> b = GOLD;
                            default -> b = RED; // rows 4..14: the lettering ribbon
                        }
                        // lettering: MERRY on rows 10..14, CHRISTMAS on rows 4..8
                        if (row >= 4 && row <= 14) {
                            BlockData l = drumLetter(a, row, merry, christmas, flake, textR);
                            if (l != null) b = l;
                        }
                    } else if (row == 20) {
                        b = SNOW;
                    }
                    bp.set(x, y, z, b);
                }
        }
        // holly garland on the lip (row 16) + lights, lanterns on the plinth step
        int gy = BASE_Y + 17;
        for (int dx = -26; dx <= 26; dx++)
            for (int dz = -26; dz <= 26; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d < 23.7 || d > 24.7) continue;
                if (bp.solid(CX + dx, gy, CZ + dz)) continue;
                double n = Shapes.rand01(31337, dx, gy, dz);
                BlockData b = n < 0.10 ? redWool : n < 0.17 ? Palette.OCHRE_FROGLIGHT : n < 0.22 ? Palette.PEARLESCENT_FROGLIGHT
                        : n < 0.5 ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES;
                bp.set(CX + dx, gy, CZ + dz, b);
            }
        for (int k = 0; k < 20; k++) {
            double a = k * 2 * Math.PI / 20;
            int x = CX + (int) Math.round(Math.cos(a) * 25.2), z = CZ + (int) Math.round(Math.sin(a) * 25.2);
            bp.set(x, BASE_Y + 2, z, Palette.LANTERN);
        }
        // lanterns on the collar round the foot of the glass
        for (int k = 0; k < 16; k++) {
            double a = k * 2 * Math.PI / 16 + 0.2;
            int x = CX + (int) Math.round(Math.cos(a) * 19.6), z = CZ + (int) Math.round(Math.sin(a) * 19.6);
            if (!inside(x, BASE_TOP + 1, z) && bp.solid(x, BASE_TOP, z)) bp.set(x, BASE_TOP + 1, z, Palette.LANTERN);
        }
    }

    // ---------------------------------------------------------------- inside the globe

    /** Snow at the bottom of the globe, banked up against the glass. */
    private static void globeInterior(Blueprint bp) {
        int ir = (int) R;
        for (int x = CX - ir; x <= CX + ir; x++)
            for (int z = CZ - ir; z <= CZ + ir; z++) {
                double r = rad(x, z);
                // kept low (to VILLAGE_Y + 2) so the village shows through the glass from the plaza
                for (int y = BASE_TOP + 1; y <= VILLAGE_Y + 2; y++) {
                    if (!withinShell(x, y, z)) continue;
                    double bank = 15.5 + (y - VILLAGE_Y) * 1.6 + (Shapes.noise2(9, x, z, 4) - 0.5) * 1.5;
                    if (y <= VILLAGE_Y || r > bank) bp.set(x, y, z, SNOW);
                }
            }
        // snow layers on top of the bank / ground
        for (int x = CX - ir; x <= CX + ir; x++)
            for (int z = CZ - ir; z <= CZ + ir; z++) {
                for (int y = 85; y >= VILLAGE_Y; y--) {
                    if (bp.is(x, y, z, Material.SNOW_BLOCK) && inside(x, y + 1, z) && !bp.has(x, y + 1, z)) {
                        double n = Shapes.rand01(12, x, y, z);
                        if (n < 0.45) bp.set(x, y + 1, z, Palette.snowLayer(1 + (int) (n * 6)));
                        break;
                    }
                }
            }
    }

    private static void village(Blueprint bp) {
        int gy = VILLAGE_Y + 1;
        Random rnd = new Random(4321);
        // town tree in the middle with presents and a stone ring path
        clearAbove(bp, -3, -3, 3, 3);
        Shapes.ring(bp, CX, VILLAGE_Y, CZ, 6.5, 5.0, Pattern.sprinkle(3, Palette.STONE_BRICKS, Palette.of(Material.POLISHED_ANDESITE), 0.35));
        clearRing(bp, 6.5, 5.0);
        Decor.christmasTree(bp, CX, gy, CZ, 9, 8080);
        Decor.presentsAround(bp, CX, gy, CZ, 3.2, 5, 8181);

        // frozen pond
        int px = CX - 9, pz = CZ + 3;
        clearAbove(bp, px - 5, pz - 4, px + 5, pz + 4);
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -4; dz <= 4; dz++) {
                double e = (dx * dx) / 16.0 + (dz * dz) / 9.0;
                if (e <= 1.0) bp.set(px + dx, VILLAGE_Y, pz + dz, Shapes.rand01(5, dx, 0, dz) < 0.3 ? PACKED_ICE : Palette.ICE);
                else if (e <= 1.45) bp.set(px + dx, VILLAGE_Y, pz + dz, SNOW);
            }

        // little houses round the square, facing the tree
        BlockData[][] styles = {
                {Palette.RED, Palette.WHITE},
                {Palette.SPRUCE_PLANKS, Palette.STRIPPED_SPRUCE_LOG},
                {Palette.WHITE, Palette.RED},
                {Palette.BROWN_TERRACOTTA, Palette.WHITE},
                {Palette.of(Material.LIGHT_BLUE_TERRACOTTA), Palette.WHITE},
                {Palette.of(Material.GREEN_TERRACOTTA), Palette.WHITE},
        };
        String[] roofs = {"dark_oak_stairs", "smooth_quartz_stairs", "red_nether_brick_stairs", "spruce_stairs",
                "dark_oak_stairs", "red_nether_brick_stairs"};
        double[] angles = {0.4, 1.45, 2.4, 3.95, 4.95, 5.75};
        List<int[]> houses = new ArrayList<>();
        for (int i = 0; i < angles.length; i++) {
            int hx = CX + (int) Math.round(Math.cos(angles[i]) * 12), hz = CZ + (int) Math.round(Math.sin(angles[i]) * 12);
            Dir door = Dir.toward(hx, hz, CX, CZ);
            int w = door.alongX() ? 4 : 5, d = door.alongX() ? 5 : 4;
            int x0 = hx - w / 2, z0 = hz - d / 2;
            clearAbove(bp, x0 - 1, z0 - 1, x0 + w, z0 + d);
            miniHouse(bp, x0, gy, z0, w, d, 3, door, styles[i][0], styles[i][1], roofs[i], i % 2 == 0);
            houses.add(new int[]{hx, hz});
        }
        // small trees and lamps between the houses
        for (int i = 0; i < angles.length; i++) {
            double a = angles[i] + (angles[(i + 1) % angles.length] - angles[i] + (i == angles.length - 1 ? 2 * Math.PI : 0)) / 2;
            int tx = CX + (int) Math.round(Math.cos(a) * 15.5), tz = CZ + (int) Math.round(Math.sin(a) * 15.5);
            int ty = groundAt(bp, tx, tz) + 1;
            if (ty + 7 < 88) Decor.christmasTree(bp, tx, ty, tz, 6 + (i % 2), 7070 + i);
            int lx = CX + (int) Math.round(Math.cos(a) * 8.5), lz = CZ + (int) Math.round(Math.sin(a) * 8.5);
            if (Math.hypot(lx - px, lz - pz) > 6) Decor.lampPost(bp, lx, gy, lz, 4);
        }
        // tiny snow golems by the pond
        snowGolem(bp, px - 5, gy, pz - 1, Dir.EAST);
        snowGolem(bp, px, gy, pz - 4, Dir.SOUTH);
        // a ring of lanterns on the snow just inside the glass: the scene glows from outside
        for (int k = 0; k < 16; k++) {
            double a = k * 2 * Math.PI / 16 + 0.1;
            int x = CX + (int) Math.round(Math.cos(a) * 19.4), z = CZ + (int) Math.round(Math.sin(a) * 19.4);
            for (int y = VILLAGE_Y + 3; y >= VILLAGE_Y; y--) {
                if (!bp.has(x, y, z)) continue;
                if (bp.is(x, y, z, Material.SNOW)) bp.set(x, y, z, Palette.LANTERN); // replaces a snow layer
                else if (bp.is(x, y, z, Material.SNOW_BLOCK) && inside(x, y + 1, z)) bp.set(x, y + 1, z, Palette.LANTERN);
                break;
            }
        }
        // light the village (the floors above shade it)
        for (int x = -16; x <= 16; x += 5)
            for (int z = -16; z <= 16; z += 5) {
                int y = gy + 5;
                if (inside(x, y, z) && !bp.has(x, y, z)) bp.set(x, y, z, Palette.light(12));
            }
    }

    private static int groundAt(Blueprint bp, int x, int z) {
        for (int y = 88; y >= BASE_TOP; y--) if (bp.solid(x, y, z) && !bp.is(x, y, z, Material.SNOW)) return y;
        return VILLAGE_Y;
    }

    private static void clearAbove(Blueprint bp, int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = VILLAGE_Y + 1; y <= VILLAGE_Y + 3; y++)
                    if (bp.has(x, y, z) && inside(x, y, z)) bp.remove(x, y, z);
    }

    private static void clearRing(Blueprint bp, double ro, double ri) {
        int ir = (int) Math.ceil(ro) + 1;
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++)
                if (Shapes.inCircle(dx, dz, ro) && !Shapes.inCircle(dx, dz, ri)) bp.remove(CX + dx, VILLAGE_Y + 1, CZ + dz);
    }

    /** A tiny house: walls wallH tall from y, gable roof of stairs, lit windows, door, snow on the ridge. */
    static void miniHouse(Blueprint bp, int x, int y, int z, int w, int d, int wallH, Dir door,
                          BlockData wall, BlockData trim, String roofStairs, boolean chimney) {
        int x2 = x + w - 1, z2 = z + d - 1, top = y + wallH - 1;
        bp.fill(x, y - 1, z, x2, y - 1, z2, Palette.SPRUCE_PLANKS);
        for (int yy = y; yy <= top; yy++)
            for (int xx = x; xx <= x2; xx++)
                for (int zz = z; zz <= z2; zz++) {
                    boolean edge = xx == x || xx == x2 || zz == z || zz == z2;
                    boolean corner = (xx == x || xx == x2) && (zz == z || zz == z2);
                    bp.set(xx, yy, zz, !edge ? Palette.AIR : corner ? trim : wall);
                }
        bp.set((x + x2) / 2, y + 1, (z + z2) / 2, Palette.light(14));
        // windows on every side (middle of the wall), door on the door side
        int doorX = door == Dir.WEST ? x : door == Dir.EAST ? x2 : (x + x2) / 2;
        int doorZ = door == Dir.NORTH ? z : door == Dir.SOUTH ? z2 : (z + z2) / 2;
        for (Dir s : Dir.values()) {
            int wx = s == Dir.WEST ? x : s == Dir.EAST ? x2 : (x + x2) / 2;
            int wz = s == Dir.NORTH ? z : s == Dir.SOUTH ? z2 : (z + z2) / 2;
            if (s == door) continue;
            bp.set(wx, y + 1, wz, Palette.YELLOW_GLASS);
        }
        String f = door.opposite().id();
        bp.set(doorX, y, doorZ, Palette.of("spruce_door[facing=" + f + ",half=lower,hinge=left,open=false,powered=false]"));
        bp.set(doorX, y + 1, doorZ, Palette.of("spruce_door[facing=" + f + ",half=upper,hinge=left,open=false,powered=false]"));
        bp.set(doorX + door.dx, y + 2, doorZ + door.dz, Palette.HANGING_LANTERN);
        // gable roof
        boolean alongX = w >= d;
        int span = (alongX ? d : w) + 2;
        int layers = (span + 1) / 2;
        int lo0 = alongX ? z - 1 : x - 1, hi0 = alongX ? z2 + 1 : x2 + 1;
        int a0 = alongX ? x - 1 : z - 1, a1 = alongX ? x2 + 1 : z2 + 1;
        int ridgeY = top + 1;
        for (int i = 0; i < layers; i++) {
            int yy = top + 1 + i;
            int lo = lo0 + i, hi = hi0 - i;
            for (int c = a0; c <= a1; c++) {
                if (lo < hi) {
                    BlockData sa = Palette.stairs(roofStairs, alongX ? Dir.SOUTH : Dir.EAST, false);
                    BlockData sb = Palette.stairs(roofStairs, alongX ? Dir.NORTH : Dir.WEST, false);
                    if (alongX) {
                        bp.set(c, yy, lo, sa);
                        bp.set(c, yy, hi, sb);
                    } else {
                        bp.set(lo, yy, c, sa);
                        bp.set(hi, yy, c, sb);
                    }
                    // gable triangles
                    if (c == a0 + 1 || c == a1 - 1)
                        for (int q = lo + 1; q <= hi - 1; q++) {
                            if (alongX) bp.set(c, yy, q, trim);
                            else bp.set(q, yy, c, trim);
                        }
                } else if (lo == hi) {
                    if (alongX) bp.set(c, yy, lo, Palette.SNOW_BLOCK);
                    else bp.set(lo, yy, c, Palette.SNOW_BLOCK);
                }
            }
            ridgeY = yy;
        }
        // snow on the ridge
        int mid = (lo0 + hi0) / 2;
        for (int c = a0; c <= a1; c++) {
            int[] rows = (hi0 - lo0) % 2 == 0 ? new int[]{mid} : new int[]{mid, mid + 1};
            for (int rr : rows) {
                int bx = alongX ? c : rr, bz = alongX ? rr : c;
                if (bp.solid(bx, ridgeY, bz) && !bp.has(bx, ridgeY + 1, bz)) bp.set(bx, ridgeY + 1, bz, Palette.snowLayer(3));
            }
        }
        if (chimney) {
            int chx = alongX ? x2 - 1 : x2, chz = alongX ? z2 : z2 - 1;
            for (int yy = top + 1; yy <= ridgeY + 1; yy++) bp.set(chx, yy, chz, Palette.BRICKS);
            bp.set(chx, ridgeY + 2, chz, Palette.snowLayer(2));
        }
    }

    /** A 3-block snow golem (two snow blocks and a carved pumpkin). */
    private static void snowGolem(Blueprint bp, int x, int y, int z, Dir facing) {
        bp.set(x, y, z, SNOW);
        bp.set(x, y + 1, z, SNOW);
        bp.set(x, y + 2, z, Palette.of("carved_pumpkin[facing=" + facing.id() + "]"));
    }

    // ---------------------------------------------------------------- light under the floors

    private static void underFloorLights(Blueprint bp) {
        for (int f = 0; f < FLOOR_Y.length; f++) {
            int y = FLOOR_Y[f] - 3;
            double r = FLOOR_R[f] + 4;
            for (int x = -24; x <= 24; x += 6)
                for (int z = -24; z <= 24; z += 6) {
                    if (Math.hypot(x, z) > r || !inside(x, y, z) || bp.has(CX + x, y, CZ + z)) continue;
                    bp.set(CX + x, y, CZ + z, Palette.light(15));
                }
        }
    }

    // ---------------------------------------------------------------- lobby balcony

    private static void balcony(Blueprint bp) {
        int y = BALCONY_Y;
        BlockData spruce = Palette.SPRUCE_PLANKS, darkOak = DARK_OAK_PLANKS;
        BlockData stripped = Palette.axis("stripped_spruce_log", 'y');
        int ir = (int) R;
        // deck: concentric plank rings, a gold + sea-lantern inner edge
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++) {
                int x = CX + dx, z = CZ + dz;
                if (Shapes.inCircle(dx, dz, BALCONY_INNER) || !withinShell(x, y, z)) continue;
                double d = Math.sqrt(dx * dx + dz * dz);
                BlockData b;
                if (d <= BALCONY_INNER + 1.3) b = rimLobby(dx, dz);
                else {
                    int band = (int) Math.floor(d - BALCONY_INNER);
                    b = band % 4 == 1 ? darkOak : Shapes.rand01(8, x, y, z) < 0.12 ? stripped : spruce;
                }
                bp.set(x, y, z, b);
                // the underside: a second layer of dark oak so it looks solid from the floors below
                bp.set(x, y - 1, z, d <= BALCONY_INNER + 1.3 ? GOLD : Shapes.rand01(41, x, y, z) < 0.25 ? Palette.of(Material.WHITE_CONCRETE) : SNOW);
            }
        // red carpet ring walkway
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d >= 18.0 && d < 19.6) bp.set(CX + dx, y + 1, CZ + dz, Palette.of(Material.RED_CARPET));
            }
        // glass-pane railing on the inner edge (4-connected ring), white posts with lanterns
        Set<Long> rail = ring4(BALCONY_INNER + 0.35, BALCONY_INNER + 1.35);
        List<long[]> posts = new ArrayList<>();
        for (int k = 0; k < 16; k++) {
            double a = k * Math.PI / 8 + Math.PI / 16;
            posts.add(new long[]{Math.round(Math.cos(a) * (BALCONY_INNER + 0.85)), Math.round(Math.sin(a) * (BALCONY_INNER + 0.85))});
        }
        Set<Long> postSet = new HashSet<>();
        for (long[] p : posts) {
            long k = key((int) p[0], (int) p[1]);
            if (rail.contains(k)) postSet.add(k);
        }
        for (int yy = y + 1; yy <= y + 2; yy++) {
            for (long k : rail) {
                int dx = (int) (k >> 32), dz = (int) k;
                if (postSet.contains(k)) {
                    bp.set(CX + dx, yy, CZ + dz, Palette.of("quartz_pillar[axis=y]"));
                    continue;
                }
                boolean e = rail.contains(key(dx + 1, dz)), wv = rail.contains(key(dx - 1, dz));
                boolean s = rail.contains(key(dx, dz + 1)), n = rail.contains(key(dx, dz - 1));
                bp.set(CX + dx, yy, CZ + dz, Palette.of("light_blue_stained_glass_pane[east=" + e + ",north=" + n
                        + ",south=" + s + ",west=" + wv + ",waterlogged=false]"));
            }
        }
        for (long k : postSet) {
            int dx = (int) (k >> 32), dz = (int) k;
            bp.set(CX + dx, y + 3, CZ + dz, Palette.LANTERN);
            // a lantern hanging under the deck edge
            bp.set(CX + dx, y - 2, CZ + dz, Palette.CHAIN);
            bp.set(CX + dx, y - 3, CZ + dz, Palette.HANGING_LANTERN);
        }
        // garlands of lights sagging between the hanging lanterns under the deck edge (lowest bulb
        // at y 110: far above anything a player on the top floor can reach)
        List<long[]> ordered = new ArrayList<>();
        for (long k : postSet) ordered.add(new long[]{(int) (k >> 32), (int) k});
        ordered.sort((p, q) -> Double.compare(Math.atan2(p[1], p[0]), Math.atan2(q[1], q[0])));
        for (int i = 0; i < ordered.size(); i++) {
            long[] p = ordered.get(i), q = ordered.get((i + 1) % ordered.size());
            Decor.stringLights(bp, new Pos(CX + (int) p[0], y - 2, CZ + (int) p[1]),
                    new Pos(CX + (int) q[0], y - 2, CZ + (int) q[1]), 2.0, 515 + i, 2);
        }
        for (long[] p : ordered) bp.set(CX + (int) p[0], y - 2, CZ + (int) p[1], Palette.CHAIN);
        // decorations on the deck: trees, presents, lamps, benches, snow drifts by the glass
        Random rnd = new Random(1414);
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            if (Math.abs(a - Math.PI / 2) < 0.3) continue; // keep the spawn (south) open
            int tx = CX + (int) Math.round(Math.cos(a) * 21), tz = CZ + (int) Math.round(Math.sin(a) * 21);
            Decor.christmasTree(bp, tx, y + 1, tz, 6, 1500 + k);
            Decor.presentsAround(bp, tx, y + 1, tz, 2.6, 3, 1600 + k);
        }
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            int lx = CX + (int) Math.round(Math.cos(a) * 20), lz = CZ + (int) Math.round(Math.sin(a) * 20);
            if (k == 2) continue; // spawn
            Decor.lampPost(bp, lx, y + 1, lz, 4);
            // benches facing the middle either side of the lamp
            Dir face = Dir.toward(lx, lz, CX, CZ);
            Dir side = face.right();
            for (int sg = -1; sg <= 1; sg += 2) {
                int bx = lx + side.dx * sg * 2, bz = lz + side.dz * sg * 2;
                bp.set(bx, y + 1, bz, Palette.stairs("spruce_stairs", face.opposite(), false));
            }
        }
        // snow drifts against the glass
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++) {
                int x = CX + dx, z = CZ + dz;
                double d = Math.sqrt(dx * dx + dz * dz);
                double edge = innerRadius(y + 1);
                if (d > edge - 1.8 && inside(x, y + 1, z) && !bp.has(x, y + 1, z) && bp.solid(x, y, z)) {
                    double n = Shapes.rand01(99, x, y, z);
                    bp.set(x, y + 1, z, d > edge - 0.9 ? SNOW : Palette.snowLayer(2 + (int) (n * 5)));
                }
            }
        // light so the deck is never dark under the dome
        for (int x = -24; x <= 24; x += 6)
            for (int z = -24; z <= 24; z += 6) {
                double d = Math.hypot(x, z);
                if (d > BALCONY_INNER + 2 && inside(x, y + 3, z) && !bp.has(CX + x, y + 3, CZ + z)) bp.set(CX + x, y + 3, CZ + z, Palette.light(13));
            }
    }

    private static BlockData rimLobby(int dx, int dz) {
        double a = Math.atan2(dz, dx) + Math.PI;
        int idx = (int) Math.floor(a * 16.5 / 2.0);
        return Math.floorMod(idx, 5) == 0 ? SEA_LANTERN : QUARTZ;
    }

    /** A 4-connected ring of cells between two radii (diagonal steps get an extra corner cell). */
    private static Set<Long> ring4(double rIn, double rOut) {
        Set<Long> s = new HashSet<>();
        int ir = (int) Math.ceil(rOut) + 1;
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d >= rIn && d < rOut) s.add(key(dx, dz));
            }
        List<Long> add = new ArrayList<>();
        for (long k : s) {
            int dx = (int) (k >> 32), dz = (int) k;
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sz = -1; sz <= 1; sz += 2) {
                    if (!s.contains(key(dx + sx, dz + sz))) continue;
                    if (s.contains(key(dx + sx, dz)) || s.contains(key(dx, dz + sz))) continue;
                    // add the corner cell farther from the centre (keeps the ring outside the hole)
                    double d1 = Math.hypot(dx + sx, dz), d2 = Math.hypot(dx, dz + sz);
                    add.add(d1 >= d2 ? key(dx + sx, dz) : key(dx, dz + sz));
                }
        }
        s.addAll(add);
        return s;
    }

    // ---------------------------------------------------------------- chandelier under the dome

    private static void chandelier(Blueprint bp) {
        int topY = CY + (int) Math.floor(R - 1);
        // the big star hangs in the middle
        String[] star = {
                "....X....",
                "...XOX...",
                "XXXXOXXXX",
                ".XXOOOXX.",
                "..XXOXX..",
                ".XXX.XXX.",
                ".XX...XX.",
                "XX.....XX"};
        int starBottom = 119;
        Decor.star(bp, CX, starBottom, CZ, star);
        for (int y = starBottom + star.length + 1; y <= topY; y++) bp.set(CX, y, CZ, Palette.CHAIN);
        // baubles on chains round it: stained-glass shells lit from inside (a sea lantern core),
        // small and high enough to frame the star above the lobby view instead of cutting it
        Material[] cols = {Material.RED_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS, Material.LIME_STAINED_GLASS,
                Material.MAGENTA_STAINED_GLASS, Material.ORANGE_STAINED_GLASS, Material.LIME_STAINED_GLASS};
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + 0.5;
            int bx = CX + (int) Math.round(Math.cos(a) * 8), bz = CZ + (int) Math.round(Math.sin(a) * 8);
            int cy = 124 + (k % 2);
            int hook = Decor.ornamentBall(bp, bx, cy, bz, 1.8, cols[k]);
            for (int y = hook + 1; y < 132; y++) {
                if (!inside(bx, y, bz)) break;
                bp.set(bx, y, bz, Palette.CHAIN);
            }
        }
    }
}
