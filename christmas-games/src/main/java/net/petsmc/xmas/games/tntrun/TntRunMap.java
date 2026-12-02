package net.petsmc.xmas.games.tntrun;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Decor;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Pos;
import net.petsmc.xmas.build.Shapes;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * "North Pole Plaza": the TNT Run map, built purely from code (no World access here, so it can
 * run on the blueprint thread).
 * <p>Layout (centre 0,0):
 * <ul>
 *   <li>4 floors 12 blocks apart, each with TNT under every block: y 100 snowflake (snow with
 *       red/green border rings and ice-blue snowflake lines), y 88 peppermint disc (red/white
 *       candy swirl), y 76 rounded-square gingerbread cookie (icing lattice, gumdrops),
 *       y 64 flower-shaped wrapped present (red/green paper, gold ribbon). Short icicles hang
 *       under the floor edges (they vanish with the block above them).</li>
 *   <li>Around the floors (from radius 38 out) a crater of snow cliffs in terraces: T1 y 70,
 *       T2 y 86, T3 y 102, then mountains up to ~150. Gingerbread houses, Christmas trees,
 *       snowmen, candy canes and lamp posts with string lights on the terraces; a giant tree
 *       in a clearing on the south side; six candy pillars carry string lights across the sky
 *       above the arena.</li>
 *   <li>Lobby: a rock tower on the north side (deck at y 110, players stand at y 111) with a
 *       log cabin and a railed balcony looking over the arena.</li>
 * </ul>
 */
final class TntRunMap {

    private TntRunMap() {
    }

    // ---------------------------------------------------------------- layout constants

    /** Floor top-block heights, top floor first. TNT is at y - 1. */
    static final int[] FLOOR_Y = {100, 88, 76, 64};
    static final int FLOORS = FLOOR_Y.length;
    /** Alive players below this are out. */
    static final double DEATH_Y = 55;
    /** Floors never reach past this radius (grid half-size for floor shapes). */
    static final int FLOOR_GRID = 33;
    /**
     * Alive players further than this from the centre are out. The biggest floor (the bottom one)
     * ends by r 31.6; everything else on the map (crater, lobby tower and its decor) is at r 35.7+.
     */
    static final double BOUNDS_R = 34;

    static final int T1 = 70, T2 = 86, T3 = 102, T4 = 116;
    /** Lobby deck block level (players stand on y + 1). */
    static final int DECK = 110;
    static final int LOBBY_X1 = -11, LOBBY_X2 = 11, LOBBY_Z1 = -66, LOBBY_Z2 = -36;
    /** The giant tree's clearing on the south side. */
    static final int GIANT_X = 0, GIANT_Z = 62, GIANT_H = 64;
    static final double CLEARING_R = 26;

    private static final long SEED = 0x7A7E2026L;

    // =====================================================================================
    // Floors
    // =====================================================================================

    /** Floor data: the floors blueprint (tops + TNT + icicles) and the top positions. */
    static final class Floors {
        final Blueprint bp = new Blueprint(20_000);
        /** Packed positions of every floor top block. */
        final LongOpenHashSet tops = new LongOpenHashSet();
        /** Per floor: top positions sorted by distance from the centre, farthest first. */
        final long[][] byRing = new long[FLOORS][];
        final double[][] dist = new double[FLOORS][];
        final int[] counts = new int[FLOORS];
        /** Per floor: blocks of its own shape left out because nothing was under them. */
        int[] clipped = new int[FLOORS];
    }

    private static Floors floorsCache;

    /** The floors (computed once; pure computation, safe on any thread). */
    static synchronized Floors floors() {
        if (floorsCache == null) floorsCache = buildFloors();
        return floorsCache;
    }

    /** True when (x, z) is part of floor {@code f}'s own shape (0 = top), before nesting. */
    static boolean inFloor(int f, int x, int z) {
        return shape(f, x, z, true);
    }

    /** Floor f's shape; {@code holes} false gives its outline without the cut-outs. */
    private static boolean shape(int f, int x, int z, boolean holes) {
        return switch (f) {
            case 0 -> snowflake(x, z);
            case 1 -> peppermint(x, z, holes);
            case 2 -> cookie(x, z, holes);
            default -> flower(x, z, holes);
        };
    }

    /** Arm angles of the snowflake: one arm points north at the lobby. */
    private static final double FLAKE_ROT = -Math.PI / 2;

    /** Local (u along the nearest arm, v across it) coordinates for the snowflake. */
    private static double[] armLocal(double x, double z) {
        double a = Math.atan2(z, x);
        double seg = Math.PI / 3;
        double ak = Math.round((a - FLAKE_ROT) / seg) * seg + FLAKE_ROT;
        double c = Math.cos(ak), s = Math.sin(ak);
        return new double[]{x * c + z * s, -x * s + z * c};
    }

    /** Distance outward from the hexagon centre along the 3 side normals (apothem test). */
    private static double hexApothem(double x, double z) {
        double m = 0;
        for (int k = 0; k < 3; k++) {
            double a = FLAKE_ROT + Math.PI / 6 + k * Math.PI / 3;
            m = Math.max(m, Math.abs(x * Math.cos(a) + z * Math.sin(a)));
        }
        return m;
    }

    // Floor sizes nest like Hypixel's layers: every floor sits inside the outline of the floor
    // under it (buildFloors also clips any leftover overhang), so a block vanishing under you drops
    // you onto the next floor, except over the deliberate cut-outs.
    private static final double FLAKE_HEX = 11, FLAKE_ARM = 23.4, FLAKE_TAPER = 20.3, FLAKE_HALF = 4.7,
            FLAKE_BRANCH_AT = 13, FLAKE_BRANCH_LEN = 9.4, FLAKE_BRANCH_HALF = 2.3;
    private static final double PEPPER_R = 23.5, COOKIE_HALF = 24, COOKIE_CORNER = 10,
            FLOWER_DISC = 26.8, FLOWER_LOBE_AT = 24.5, FLOWER_LOBE_R = 7;

    /** Top floor: a six-armed snowflake (hexagon core, arms with side branches). */
    static boolean snowflake(double x, double z) {
        if (hexApothem(x, z) <= FLAKE_HEX) return true;
        double r = Math.hypot(x, z);
        if (r > FLAKE_ARM + 0.6) return false;
        double[] uv = armLocal(x, z);
        double u = uv[0], v = Math.abs(uv[1]);
        if (u < 0) return false;
        double half = u > FLAKE_TAPER ? FLAKE_HALF - (u - FLAKE_TAPER) * 0.9 : FLAKE_HALF;
        if (u <= FLAKE_ARM && v <= half) return true;
        // two side branches per arm, leaning outward at 50 degrees
        double ca = Math.cos(Math.toRadians(50)), sa = Math.sin(Math.toRadians(50));
        double du = u - FLAKE_BRANCH_AT;
        double t = du * ca + v * sa, perp = Math.abs(-du * sa + v * ca);
        return t >= 0 && t <= FLAKE_BRANCH_LEN && perp <= FLAKE_BRANCH_HALF;
    }

    /** Snowflake drawing lines (ice-blue) inside the top floor. */
    private static boolean flakeLine(double x, double z) {
        double[] uv = armLocal(x, z);
        double u = uv[0], v = Math.abs(uv[1]);
        if (u > 3.5 && u < FLAKE_ARM - 2.4 && v < 0.55) return true;
        double du = u - FLAKE_BRANCH_AT, ca = Math.cos(Math.toRadians(50)), sa = Math.sin(Math.toRadians(50));
        double t = du * ca + v * sa, perp = Math.abs(-du * sa + v * ca);
        if (t > 0.8 && t < FLAKE_BRANCH_LEN - 1.8 && perp < 0.55) return true;
        double h = hexApothem(x, z);
        return h >= 5.6 && h < 6.6;
    }

    /** Second floor: a round peppermint with three round cut-outs. */
    static boolean peppermint(double x, double z, boolean holes) {
        if (!Shapes.inCircle(x, z, PEPPER_R)) return false;
        if (!holes) return true;
        // holes between the snowflake's arms (never right under a spawn point)
        for (int k = 0; k < 3; k++) {
            double a = Math.toRadians(k * 120);
            double hx = Math.cos(a) * 14.5, hz = Math.sin(a) * 14.5;
            if (Shapes.inCircle(x - hx, z - hz, 3.2)) return false;
        }
        return true;
    }

    /** Third floor: a rounded-square gingerbread cookie with four round cut-outs. */
    static boolean cookie(double x, double z, boolean holes) {
        double half = COOKIE_HALF, corner = COOKIE_CORNER, inner = half - corner;
        if (Math.abs(x) > half || Math.abs(z) > half) return false;
        double ex = Math.max(0, Math.abs(x) - inner), ez = Math.max(0, Math.abs(z) - inner);
        if (ex * ex + ez * ez > corner * corner + corner * 0.6) return false;
        if (!holes) return true;
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2)
                if (Shapes.inCircle(x - sx * 12, z - sz * 12, 2.8)) return false;
        return true;
    }

    /** Bottom floor: a flower-shaped present (disc + 8 lobes under the cookie's corners and sides). */
    static boolean flower(double x, double z, boolean holes) {
        boolean in = Shapes.inCircle(x, z, FLOWER_DISC);
        for (int k = 0; k < 8 && !in; k++) {
            double a = Math.toRadians(k * 45);
            if (Shapes.inCircle(x - Math.cos(a) * FLOWER_LOBE_AT, z - Math.sin(a) * FLOWER_LOBE_AT, FLOWER_LOBE_R)) in = true;
        }
        if (!in) return false;
        if (!holes) return true;
        // holes placed away from the spawn columns and from the holes of the floors above
        for (int k = 0; k < 4; k++) {
            double a = Math.toRadians(22.5 + k * 90);
            if (Shapes.inCircle(x - Math.cos(a) * 12, z - Math.sin(a) * 12, 2.6)) return false;
        }
        return true;
    }

    private static final BlockData RED = Palette.RED, RED_W = Palette.RED_WOOL, WHITE = Palette.WHITE,
            WHITE_W = Palette.WHITE_WOOL, SNOW = Palette.SNOW_BLOCK, GREEN = Palette.GREEN,
            GREEN_W = Palette.of(Material.GREEN_WOOL), ICE_BLUE = Palette.of(Material.LIGHT_BLUE_CONCRETE),
            ICE_BLUE_W = Palette.of(Material.LIGHT_BLUE_WOOL), BROWN = Palette.BROWN_TERRACOTTA,
            BROWN_DARK = Palette.of(Material.BROWN_CONCRETE), YELLOW = Palette.of(Material.YELLOW_CONCRETE),
            GOLD = Palette.GOLD, TNT = Palette.of(Material.TNT), WHITE_T = Palette.WHITE_TERRACOTTA,
            LIME = Palette.LIME;

    private static BlockData mix(int x, int y, int z, BlockData a, BlockData b, double chance) {
        return Shapes.rand01(SEED + 77, x, y, z) < chance ? b : a;
    }

    /** The block of floor f at (x, z) given its distance (in steps) to the floor's edge. */
    private static BlockData floorBlock(int f, int x, int y, int z, int edge) {
        switch (f) {
            case 0 -> { // snow + red/green border rings + ice-blue snowflake lines
                if (edge == 0) return mix(x, y, z, RED, RED_W, 0.25);
                if (edge == 1) return mix(x, y, z, GREEN, GREEN_W, 0.25);
                if (edge == 2) return mix(x, y, z, YELLOW, GOLD, 0.25);
                if (flakeLine(x, z)) return mix(x, y, z, ICE_BLUE, ICE_BLUE_W, 0.15);
                return SNOW;
            }
            case 1 -> { // peppermint swirl
                if (edge == 0) return mix(x, y, z, RED, RED_W, 0.08);
                if (edge == 1) return mix(x, y, z, WHITE, WHITE_W, 0.08);
                double r = Math.hypot(x, z);
                if (r < 2.6) return RED;
                double a = Math.atan2(z, x) + r * 0.085;
                int sector = (int) Math.floor((a + Math.PI * 4) / (2 * Math.PI / 14));
                return (sector & 1) == 0 ? mix(x, y, z, RED, RED_W, 0.08) : mix(x, y, z, WHITE, WHITE_W, 0.08);
            }
            case 2 -> { // gingerbread cookie with an icing lattice and gumdrops
                if (edge == 0) return WHITE;
                if (edge == 2 && Math.floorMod(x + z, 2) == 0) return WHITE;
                boolean a = Math.floorMod(x + z, 8) == 0, b = Math.floorMod(x - z, 8) == 0;
                if (edge >= 3 && a && b) {
                    int k = Math.floorMod(Math.floorDiv(x + z, 8) + Math.floorDiv(x - z, 8) * 3, 3);
                    return k == 0 ? RED : k == 1 ? GREEN : YELLOW;
                }
                if (edge >= 3 && (a || b)) return WHITE;
                return mix(x, y, z, BROWN, BROWN_DARK, 0.08);
            }
            default -> { // wrapped present: red/green paper with white dots, gold ribbon cross
                if (edge == 0) return Math.floorMod(x + z, 2) == 0 ? GOLD : YELLOW;
                if (Math.abs(x) <= 1 && Math.abs(z) <= 1) return GOLD;
                if (x == 0 || z == 0) return GOLD;
                if (Math.abs(x) == 1 || Math.abs(z) == 1) return YELLOW;
                boolean red = (x > 0) == (z > 0);
                boolean dot = Math.floorMod(x, 4) == 2 && Math.floorMod(z, 4) == 2
                        || Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0;
                if (dot) return red ? WHITE_W : LIME;
                return red ? mix(x, y, z, RED, RED_W, 0.15) : mix(x, y, z, GREEN, GREEN_W, 0.15);
            }
        }
    }

    /** The icicle tip: a downward end rod (it glows a little under the floors). */
    static final BlockData ICICLE_TIP = Palette.of("end_rod[facing=down]");

    private static Floors buildFloors() {
        Floors fl = new Floors();
        int g = FLOOR_GRID, n = 2 * g + 1;
        // nesting: from the bottom up, every floor is clipped to the outline (no cut-outs) of the
        // floor under it, so no top ever hangs over nothing but a deliberate hole
        boolean[][][] cells = new boolean[FLOORS][n][n];
        boolean[][] below = null;
        int[] clipped = new int[FLOORS];
        for (int f = FLOORS - 1; f >= 0; f--) {
            boolean[][] outline = new boolean[n][n];
            for (int x = -g; x <= g; x++)
                for (int z = -g; z <= g; z++) {
                    boolean under = below == null || below[x + g][z + g];
                    outline[x + g][z + g] = under && shape(f, x, z, false);
                    boolean in = shape(f, x, z, true);
                    if (in && !under) clipped[f]++;
                    cells[f][x + g][z + g] = in && under;
                }
            below = outline;
        }
        fl.clipped = clipped;
        for (int f = 0; f < FLOORS; f++) {
            int y = FLOOR_Y[f];
            boolean[][] in = cells[f];
            int[][] edge = edgeDistance(in, 8);
            List<long[]> list = new ArrayList<>();
            for (int x = -g; x <= g; x++)
                for (int z = -g; z <= g; z++) {
                    if (!in[x + g][z + g]) continue;
                    int e = edge[x + g][z + g];
                    fl.bp.set(x, y, z, floorBlock(f, x, y, z, e));
                    fl.bp.set(x, y - 1, z, TNT);
                    // icicles under the edge (only directly under a floor block: they go with it):
                    // packed ice, a thinner ice step on longer ones, and a glowing end-rod tip
                    int len = 0;
                    double r = Shapes.rand01(SEED + 31 + f, x, 0, z);
                    if (e == 0 && r < (f == FLOORS - 1 ? 0.35 : 0.25)) {
                        double r2 = Shapes.rand01(SEED + 32 + f, x, 0, z);
                        len = 1 + (int) (r2 * r2 * (f == FLOORS - 1 ? 5 : 3));
                    }
                    for (int i = 0; i < len; i++) {
                        BlockData ice = i == len - 1 && len >= 3 ? Palette.ICE : Palette.PACKED_ICE;
                        fl.bp.set(x, y - 2 - i, z, ice);
                    }
                    if (len > 0) fl.bp.set(x, y - 2 - len, z, ICICLE_TIP);
                    long p = Blueprint.pack(x, y, z);
                    fl.tops.add(p);
                    list.add(new long[]{p, Double.doubleToLongBits(Math.hypot(x, z))});
                }
            list.sort((a, b) -> Double.compare(Double.longBitsToDouble(b[1]), Double.longBitsToDouble(a[1])));
            fl.byRing[f] = new long[list.size()];
            fl.dist[f] = new double[list.size()];
            for (int i = 0; i < list.size(); i++) {
                fl.byRing[f][i] = list.get(i)[0];
                fl.dist[f][i] = Double.longBitsToDouble(list.get(i)[1]);
            }
            fl.counts[f] = list.size();
        }
        return fl;
    }

    /** 4-neighbour distance (in steps) from each inside cell to the nearest outside cell, capped. */
    private static int[][] edgeDistance(boolean[][] in, int cap) {
        int n = in.length;
        int[][] d = new int[n][n];
        for (int[] row : d) java.util.Arrays.fill(row, cap);
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        for (int x = 0; x < n; x++)
            for (int z = 0; z < n; z++) {
                if (!in[x][z]) continue;
                boolean edge = x == 0 || z == 0 || x == n - 1 || z == n - 1
                        || !in[x - 1][z] || !in[x + 1][z] || !in[x][z - 1] || !in[x][z + 1];
                if (edge) {
                    d[x][z] = 0;
                    q.add(new int[]{x, z});
                }
            }
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            int cd = d[c[0]][c[1]];
            if (cd + 1 >= cap) continue;
            for (int[] s : steps) {
                int x = c[0] + s[0], z = c[1] + s[1];
                if (x < 0 || z < 0 || x >= n || z >= n || !in[x][z]) continue;
                if (d[x][z] > cd + 1) {
                    d[x][z] = cd + 1;
                    q.add(new int[]{x, z});
                }
            }
        }
        return d;
    }

    // =====================================================================================
    // Spots
    // =====================================================================================

    /** Round start spots on the top floor: {x, z, yaw}. 16 spots, every one facing the middle. */
    static List<double[]> spawnSpots() {
        List<double[]> out = new ArrayList<>();
        for (int k = 0; k < 6; k++) { // on the arms
            double a = FLAKE_ROT + k * Math.PI / 3;
            out.add(spot(Math.cos(a) * 16, Math.sin(a) * 16, a));
        }
        for (int k = 0; k < 6; k++) { // between the arms, inside the hexagon
            double a = FLAKE_ROT + Math.PI / 6 + k * Math.PI / 3;
            out.add(spot(Math.cos(a) * 9, Math.sin(a) * 9, a));
        }
        for (int k = 0; k < 4; k++) { // near the middle
            double a = FLAKE_ROT + Math.PI / 4 + k * Math.PI / 2;
            out.add(spot(Math.cos(a) * 4, Math.sin(a) * 4, a));
        }
        return out;
    }

    private static double[] spot(double x, double z, double outwardRad) {
        double bx = Math.floor(x) + 0.5, bz = Math.floor(z) + 0.5;
        // face the middle of the floor: direction (-cos, -sin); yaw of (dx, dz) = atan2(-dx, dz)
        float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(outwardRad), -Math.sin(outwardRad)));
        return new double[]{bx, bz, yaw};
    }

    // =====================================================================================
    // Terrain
    // =====================================================================================

    /** Smooth periodic noise around the crater (0..1) for angle a. */
    private static double ring(long salt, double a) {
        return Shapes.noise2(SEED + salt, 40 * Math.cos(a) + 100, 40 * Math.sin(a) + 100, 9.0);
    }

    /** Radii of the terrace boundaries at angle a: {inner, T1|T2, T2|T3, T3|T4, outer}. */
    static double[] bands(double a) {
        return new double[]{
                38.3 + 2.2 * ring(1, a),
                52.5 + 3 * ring(2, a),
                66.5 + 3 * ring(3, a),
                84 + 3 * ring(4, a),
                95 + 4 * ring(5, a)};
    }

    static boolean inLobbyTower(int x, int z) {
        return x >= LOBBY_X1 && x <= LOBBY_X2 && z >= LOBBY_Z1 && z <= LOBBY_Z2 - 2;
    }

    /** Terrain top y at (x, z) or Integer.MIN_VALUE when there is no ground. */
    static int top(int x, int z) {
        double r = Math.hypot(x, z), a = Math.atan2(z, x);
        double[] b = bands(a);
        if (inLobbyTower(x, z)) return DECK;
        if (r < b[0] || r > b[4]) return Integer.MIN_VALUE;
        int t;
        if (r < b[1]) t = T1;
        else if (r < b[2]) t = T2;
        else if (r < b[3]) t = T3;
        else {
            double peak = Math.pow(Shapes.noise2(SEED + 9, x, z, 11.0), 1.5);
            t = T4 + (int) ((r - b[3]) * 1.2) + (int) (24 * peak);
        }
        double dg = Math.hypot(x - GIANT_X, z - GIANT_Z);
        if (dg < CLEARING_R && t > T2) t = T2;
        return t;
    }

    /** Bottom y of the terrain column at (x, z) (its top must exist). */
    private static int bottom(int x, int z) {
        double r = Math.hypot(x, z), a = Math.atan2(z, x);
        double[] b = bands(a);
        if (r < b[1]) {
            double k = Math.max(0, Math.min(1, (47 - r) / 9));
            return T1 - 8 - (int) Math.round(26 * k * (0.8 + 0.4 * Shapes.noise2(SEED + 12, x, z, 5)));
        }
        if (r < b[2]) return T1 - 3;
        if (r < b[3]) return T2 - 3;
        return T3 - 3;
    }

    private static final BlockData CALCITE = Palette.of(Material.CALCITE),
            DIORITE = Palette.of(Material.POLISHED_DIORITE);

    /** Snow-cliff strata. */
    private static BlockData cliff(int x, int y, int z) {
        // gently undulating horizontal strata: snow, calcite, a packed-ice vein, white concrete
        double w = Shapes.noise2(SEED + 3, x, z, 16.0);
        int band = Math.floorMod(y + (int) Math.round(w * 6), 13);
        double r = Shapes.rand01(SEED + 4, x, y, z);
        return switch (band) {
            case 0 -> r < 0.85 ? Palette.PACKED_ICE : Palette.BLUE_ICE;
            case 1 -> r < 0.35 ? Palette.PACKED_ICE : SNOW;
            case 4, 5 -> r < 0.8 ? CALCITE : SNOW;
            case 8 -> r < 0.7 ? WHITE : SNOW;
            case 10 -> r < 0.25 ? DIORITE : CALCITE;
            default -> SNOW;
        };
    }

    // =====================================================================================
    // Whole map
    // =====================================================================================

    /** The whole map: terrain, decor, lobby, lights and the floors. Pure computation. */
    static Blueprint build() {
        Blueprint bp = new Blueprint(900_000);
        terrain(bp);
        cliffLights(bp);
        cliffFeatures(bp);
        Random rnd = new Random(SEED);
        giantTree(bp);
        terraceDecor(bp, rnd);
        skyLights(bp);
        lobby(bp);
        betweenFloorLights(bp);
        bp.merge(floors().bp, 0, 0, 0);
        return bp;
    }

    private static void terrain(Blueprint bp) {
        int R = 100;
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                int t = top(x, z);
                if (t == Integer.MIN_VALUE) continue;
                int b = bottom(x, z);
                for (int y = b; y <= t; y++) {
                    bp.set(x, y, z, y >= t - 1 ? SNOW : cliff(x, y, z));
                }
                // soft drifts of snow on top (not on the lobby deck)
                if (inLobbyTower(x, z)) continue;
                double n = Shapes.noise2(SEED + 21, x, z, 6.0);
                if (n > 0.42) bp.set(x, t + 1, z, Palette.snowLayer(1 + (int) ((n - 0.42) * 5)));
            }
        // stalactites under the crater's inner rim
        for (int k = 0; k < 64; k++) {
            double a = k * 2 * Math.PI / 64 + Shapes.rand01(SEED, k, 1, 1) * 0.05;
            double[] b = bands(a);
            double r = b[0] + 1.5 + Shapes.rand01(SEED, k, 2, 1) * 3;
            int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
            if (top(x, z) == Integer.MIN_VALUE) continue;
            int by = lowestSolid(bp, x, z, 20, T1);
            if (by == Integer.MIN_VALUE) continue;
            int len = 6 + (int) (Shapes.rand01(SEED, k, 3, 1) * 12);
            Decor.iceSpike(bp, x, by - 1, z, len, true, SEED + k);
        }
    }

    /** Lowest solid y in the column between lo and hi, or MIN_VALUE. */
    private static int lowestSolid(Blueprint bp, int x, int z, int lo, int hi) {
        for (int y = lo; y <= hi; y++) if (bp.solid(x, y, z)) return y;
        return Integer.MIN_VALUE;
    }

    /** Lanterns on fence brackets along each cliff face, a few blocks under the rim. */
    private static void cliffLights(Blueprint bp) {
        int[][] faces = {{T1, 0, 72}, {T2, 1, 52}, {T3, 2, 60}};
        for (int[] fc : faces) {
            int y = fc[0] - 4, band = fc[1], count = fc[2];
            for (int k = 0; k < count; k++) {
                double a = k * 2 * Math.PI / count + 0.03 * band;
                double r0 = bands(a)[band] - 3;
                int px = Integer.MIN_VALUE, pz = 0;
                for (double r = r0; r < r0 + 9; r += 0.5) {
                    int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
                    if (bp.solid(x, y, z)) break;
                    px = x;
                    pz = z;
                }
                if (px == Integer.MIN_VALUE || inLobbyTower(px, pz)) continue;
                bp.set(px, y + 1, pz, Palette.SPRUCE_FENCE);
                bp.set(px, y, pz, Palette.HANGING_LANTERN);
            }
        }
    }

    /** The cell (x, z) at radius r along angle a, shifted w blocks sideways. */
    private static int[] along(double a, double r, double w) {
        double c = Math.cos(a), s = Math.sin(a);
        return new int[]{(int) Math.round(c * r - s * w), (int) Math.round(s * r + c * w)};
    }

    /** The first terrain (cliff) cell at height y walking outward along angle a from r0 (or null). */
    private static int[] faceCell(Blueprint bp, double a, double r0, double w, int y, double maxR) {
        for (double r = r0; r <= maxR; r += 0.5) {
            int[] c = along(a, r, w);
            int t = top(c[0], c[1]);
            if (t == Integer.MIN_VALUE || y > t || y < bottom(c[0], c[1]) || inLobbyTower(c[0], c[1])) continue;
            return bp.solid(c[0], y, c[1]) ? c : null;
        }
        return null;
    }

    /**
     * Breaks up the white crater walls: frozen waterfalls (blue/packed ice, 3 wide) down each cliff
     * face every ~24 degrees with a frozen pool at the foot, and small snowy ledges with spruce tufts.
     */
    private static void cliffFeatures(Blueprint bp) {
        int[] rim = {T1, T2, T3};
        int[] foot = {T1 - 40, T1, T2};
        // ---- frozen waterfalls
        for (int k = 0; k < 15; k++) {
            double deg = k * 24 + 7 + Shapes.rand01(SEED + 61, k, 0, 0) * 8;
            if (nearAngle(deg, 270, 30)) continue; // the lobby tower
            double a = Math.toRadians(deg);
            for (int i = 0; i < 3; i++) {
                if (i == 0 && k % 2 == 1) continue; // the inner wall gets every other one
                double[] b = bands(a);
                int bottomY = Integer.MIN_VALUE;
                for (int y = rim[i]; y > foot[i]; y--) {
                    boolean any = false;
                    for (int w = -1; w <= 1; w++) {
                        int[] c = faceCell(bp, a, b[i] - 3, w, y, b[i] + 6);
                        if (c == null || inLobbyTower(c[0], c[1])) continue;
                        any = true;
                        boolean blue = Shapes.rand01(SEED + 62, c[0], y, c[1]) < (w == 0 ? 0.7 : 0.35);
                        bp.set(c[0], y, c[1], blue ? Palette.BLUE_ICE : Palette.PACKED_ICE);
                        // frozen bulges stand out of the face here and there
                        if (w == 0 && y < rim[i] - 1 && Shapes.rand01(SEED + 63, c[0], y, c[1]) < 0.15) {
                            int[] in = along(a, Math.hypot(c[0], c[1]) - 1, 0);
                            if (bp.get(in[0], y, in[1]) == null) bp.set(in[0], y, in[1], Palette.PACKED_ICE);
                        }
                    }
                    if (!any) break;
                    bottomY = y;
                }
                // a frozen pool where it meets the terrace below
                if (i > 0 && bottomY != Integer.MIN_VALUE) {
                    for (double r = b[i] - 4; r <= b[i]; r += 0.5)
                        for (int w = -2; w <= 2; w++) {
                            int[] c = along(a, r, w);
                            if (top(c[0], c[1]) != foot[i]) continue;
                            if (bp.get(c[0], foot[i] + 1, c[1]) != null
                                    && bp.get(c[0], foot[i] + 1, c[1]).getMaterial() != Material.SNOW) continue;
                            bp.remove(c[0], foot[i] + 1, c[1]);
                            bp.set(c[0], foot[i], c[1], Math.abs(w) == 2 ? Palette.PACKED_ICE : Palette.BLUE_ICE);
                        }
                }
            }
        }
        // ---- snowy ledges with spruce tufts on the faces
        int[] count = {110, 120, 130};
        for (int i = 0; i < 3; i++) {
            for (int k = 0; k < count[i]; k++) {
                double deg = (k + Shapes.rand01(SEED + 64, k, i, 0) * 0.6) * 360.0 / count[i];
                if (nearAngle(deg, 270, 26)) continue;
                double a = Math.toRadians(deg);
                double[] b = bands(a);
                int lowY = i == 0 ? T1 - 22 : foot[i] + 3;
                for (int y = rim[i] - 3 - (int) (Shapes.rand01(SEED + 65, k, i, 1) * 4); y > lowY; y -= 5) {
                    if (Shapes.rand01(SEED + 66, k, y, i) > 0.4) continue;
                    // a ledge 3 wide along the face: snow shelf, snow layers, a spruce tuft in the middle
                    int[][] cellsIn = new int[3][];
                    boolean ok = true;
                    for (int w = -1; w <= 1 && ok; w++) {
                        int[] c = faceCell(bp, a, b[i] - 3, w, y, b[i] + 6);
                        if (c == null) {
                            ok = false;
                            break;
                        }
                        Material m = bp.get(c[0], y, c[1]).getMaterial();
                        if (m == Material.BLUE_ICE || m == Material.PACKED_ICE) ok = false; // a waterfall
                        int[] in = along(a, Math.hypot(c[0], c[1]) - 0.8, w);
                        if (bp.get(in[0], y, in[1]) != null || bp.get(in[0], y + 1, in[1]) != null) ok = false;
                        cellsIn[w + 1] = in;
                    }
                    if (!ok) continue;
                    for (int w = 0; w < 3; w++) {
                        int[] in = cellsIn[w];
                        bp.set(in[0], y, in[1], Palette.SNOW_BLOCK);
                        double t = Shapes.rand01(SEED + 67, in[0], y, in[1]);
                        if (w == 1 && t < 0.6) {
                            bp.set(in[0], y + 1, in[1], Palette.SPRUCE_LEAVES);
                            if (t < 0.25 && bp.get(in[0], y + 2, in[1]) == null) bp.set(in[0], y + 2, in[1], Palette.SNOW);
                        } else {
                            bp.set(in[0], y + 1, in[1], Palette.snowLayer(1 + (int) (t * 3)));
                        }
                    }
                }
            }
        }
    }

    /** Invisible light blocks in the gaps between the floors, so lower floors aren't dark. */
    private static void betweenFloorLights(Blueprint bp) {
        for (int f = 1; f < FLOORS; f++) {
            int y = FLOOR_Y[f] + 5;
            for (int x = -28; x <= 28; x += 7)
                for (int z = -28; z <= 28; z += 7)
                    if (inFloor(f, x, z)) bp.set(x, y, z, Palette.LIGHT);
        }
    }

    // ---------------------------------------------------------------- decor

    private static int[] polar(double r, double deg) {
        double a = Math.toRadians(deg);
        return new int[]{(int) Math.round(Math.cos(a) * r), (int) Math.round(Math.sin(a) * r)};
    }

    private static boolean nearAngle(double deg, double centre, double half) {
        double d = Math.abs(((deg - centre) % 360 + 540) % 360 - 180);
        return d < half;
    }

    private static Dir facingCentre(int x, int z) {
        return Dir.toward(x, z, 0, 0);
    }

    private static void giantTree(Blueprint bp) {
        Decor.christmasTree(bp, GIANT_X, T2 + 1, GIANT_Z, GIANT_H, SEED + 999);
        presentsOnGround(bp, GIANT_X, GIANT_Z, 9, 17, 22, SEED + 998);
    }

    /**
     * Presents in a ring (radius rMin..rMax) around (cx, cz), each standing on the terrain where
     * its whole footprint is flat ground (skipped otherwise).
     */
    private static void presentsOnGround(Blueprint bp, int cx, int cz, double rMin, double rMax, int count, long seed) {
        Random r = new Random(seed);
        for (int i = 0; i < count; i++) {
            double a = i * 2 * Math.PI / count + r.nextDouble() * 0.4;
            double d = rMin + r.nextDouble() * (rMax - rMin);
            int w = 2 + r.nextInt(3), dd = 2 + r.nextInt(3), h = 1 + r.nextInt(3);
            int px = cx + (int) Math.round(Math.cos(a) * d) - w / 2, pz = cz + (int) Math.round(Math.sin(a) * d) - dd / 2;
            int g = flat(px, pz, w, dd);
            if (g == Integer.MIN_VALUE) continue;
            if (bp.solid(px, g + 1, pz) || bp.solid(px + w - 1, g + 1, pz + dd - 1)) continue;
            Decor.present(bp, px, g + 1, pz, w, h, dd, r);
        }
    }

    /** The common ground height of a w x d footprint, or MIN_VALUE when it is not flat ground. */
    private static int flat(int x, int z, int w, int d) {
        int g = top(x, z);
        if (g == Integer.MIN_VALUE) return g;
        for (int xx = x; xx < x + w; xx++)
            for (int zz = z; zz < z + d; zz++)
                if (top(xx, zz) != g) return Integer.MIN_VALUE;
        return g;
    }

    private static void terraceDecor(Blueprint bp, Random rnd) {
        // ---- T1 (y 70): gingerbread houses alternating with small trees
        int slot = 0;
        for (int deg = 0; deg < 360; deg += 30, slot++) {
            if (nearAngle(deg, 270, 25)) continue;      // lobby tower
            int[] c = polar(47, deg);
            if (slot % 2 == 0) {
                int w = 7, d = 7, h = 5 + (slot / 2) % 2;
                Decor.gingerbreadHouse(bp, c[0] - w / 2, T1, c[1] - d / 2, w, d, h, facingCentre(c[0], c[1]), SEED + deg);
            } else {
                int h = 11 + rnd.nextInt(3);
                Decor.christmasTree(bp, c[0], T1 + 1, c[1], h, SEED + deg);
                presentsOnGround(bp, c[0], c[1], 5, 6.5, 5, SEED + deg + 1);
            }
        }
        // ---- T2 (y 86): bigger houses, trees and snowmen
        slot = 0;
        for (int deg = 12; deg < 372; deg += 24, slot++) {
            if (nearAngle(deg, 270, 22) || nearAngle(deg, 90, 30)) continue;
            int[] c = polar(60.5, deg);
            Dir f = facingCentre(c[0], c[1]);
            switch (slot % 3) {
                case 0 -> {
                    boolean wide = f.alongX();
                    int w = wide ? 7 : 9, d = wide ? 9 : 7;
                    Decor.gingerbreadHouse(bp, c[0] - w / 2, T2, c[1] - d / 2, w, d, 6, f, SEED + 500 + deg);
                }
                case 1 -> {
                    Decor.christmasTree(bp, c[0], T2 + 1, c[1], 16 + rnd.nextInt(4), SEED + 600 + deg);
                    presentsOnGround(bp, c[0], c[1], 6, 8, 6, SEED + 601 + deg);
                }
                default -> {
                    Decor.snowman(bp, c[0], T2 + 1, c[1], 1, f);
                    int[] l = polar(60.5, deg - 5), r = polar(60.5, deg + 5);
                    Decor.candyCane(bp, l[0], T2 + 1, l[1], 9, f.right(), 1);
                    Decor.candyCane(bp, r[0], T2 + 1, r[1], 9, f.left(), 1);
                }
            }
        }
        // ---- T3 (y 102): a ring of tall trees
        for (int deg = 15; deg < 375; deg += 30) {
            int[] c = polar(76, deg);
            if (Math.hypot(c[0] - GIANT_X, c[1] - GIANT_Z) < CLEARING_R + 8) continue;
            if (top(c[0], c[1]) != T3) continue;
            int h = 24 + rnd.nextInt(5);
            Decor.christmasTree(bp, c[0], T3 + 1, c[1], h, SEED + 700 + deg);
            presentsOnGround(bp, c[0], c[1], 9, 12, 6, SEED + 701 + deg);
        }
        // big candy canes between the T3 trees (not by the lobby or the giant tree)
        for (int deg = 30; deg < 360; deg += 60) {
            if (nearAngle(deg, 90, 40) || nearAngle(deg, 270, 30)) continue;
            int[] c = polar(78, deg);
            if (top(c[0], c[1]) != T3) continue;
            Dir f = facingCentre(c[0], c[1]);
            Decor.candyCane(bp, c[0], T3 + 1, c[1], 16, f, 2);
        }
        // ---- mountains: sparse snowy trees and ice spikes
        Random mr = new Random(SEED + 42);
        for (int i = 0; i < 26; i++) {
            double deg = mr.nextDouble() * 360;
            if (nearAngle(deg, 90, 20)) continue;
            double rr = 88 + mr.nextDouble() * 6;
            int[] c = polar(rr, deg);
            int t = top(c[0], c[1]);
            if (t == Integer.MIN_VALUE) continue;
            Decor.christmasTree(bp, c[0], t + 1, c[1], 9 + mr.nextInt(6), SEED + 800 + i);
        }
        for (int i = 0; i < 9; i++) {
            double deg = i * 40 + 20;
            int[] c = polar(90, deg);
            int t = top(c[0], c[1]);
            if (t == Integer.MIN_VALUE) continue;
            Decor.iceSpikes(bp, c[0], t + 1, c[1], 3, 3, 9, false, SEED + 900 + i);
        }
        // ---- lamp posts along each terrace rim, joined by string lights
        rimLamps(bp, 0, T1, 9);
        rimLamps(bp, 1, T2, 8);
        rimLamps(bp, 2, T3, 7);
    }

    /** Lamp posts every {@code step} degrees just inside a terrace's inner rim, with lights between. */
    private static void rimLamps(Blueprint bp, int band, int ground, int step) {
        List<int[]> posts = new ArrayList<>();
        for (int deg = 0; deg < 360; deg += step) {
            double a = Math.toRadians(deg + band * 2.5);
            double r = bands(a)[band] + 2.2;
            int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
            if (inLobbyTower(x, z) || inLobbyTower(x + 2, z) || inLobbyTower(x - 2, z)
                    || inLobbyTower(x, z + 2) || inLobbyTower(x, z - 2)) {
                posts.add(null);
                continue;
            }
            if (top(x, z) != ground) {
                posts.add(null);
                continue;
            }
            boolean blocked = false;
            for (int dy = 1; dy <= 6 && !blocked; dy++)
                for (int dx = -1; dx <= 1 && !blocked; dx++)
                    for (int dz = -1; dz <= 1 && !blocked; dz++) {
                        BlockData d = bp.get(x + dx, ground + dy, z + dz);
                        if (d != null && !d.getMaterial().isAir() && d.getMaterial() != Material.SNOW) blocked = true;
                    }
            if (blocked) {
                posts.add(null);
                continue;
            }
            Decor.lampPost(bp, x, ground + 1, z, 5);
            posts.add(new int[]{x, z});
        }
        for (int i = 0; i < posts.size(); i++) {
            int[] a = posts.get(i), b = posts.get((i + 1) % posts.size());
            if (a == null || b == null) continue;
            Decor.stringLights(bp, new Pos(a[0], ground + 4, a[1]), new Pos(b[0], ground + 4, b[1]), 1.5, a[0] * 31L + a[1]);
            // the lamp's own lantern sits at ground + 5; the gold cap at ground + 4 stays
            bp.set(a[0], ground + 4, a[1], Palette.GOLD);
            bp.set(b[0], ground + 4, b[1], Palette.GOLD);
        }
    }

    /** Six candy pillars on the T3 rim carrying strings of lights across the sky. */
    private static void skyLights(Blueprint bp) {
        int[][] tops = new int[6][];
        for (int k = 0; k < 6; k++) {
            int[] c = polar(71, k * 60);
            int base = top(c[0], c[1]);
            if (base == Integer.MIN_VALUE) base = T3;
            // tall enough that the strings hang well above the top floor's view (lowest bulb ~y 126)
            int h = 134 - base;
            candyPillar(bp, c[0], base + 1, c[1], h, k);
            tops[k] = new int[]{c[0], base + h, c[1]};
        }
        for (int k = 0; k < 3; k++) {
            int[] a = tops[k], b = tops[k + 3];
            Decor.stringLights(bp, new Pos(a[0], a[1] - 2, a[2]), new Pos(b[0], b[1] - 2, b[2]), 4, 1000 + k, 3);
        }
        for (int k = 0; k < 6; k++) {
            if (k == 4) continue; // the 240 -> 300 degree string would run through the lobby cabin
            int[] a = tops[k], b = tops[(k + 1) % 6];
            Decor.stringLights(bp, new Pos(a[0], a[1] - 4, a[2]), new Pos(b[0], b[1] - 4, b[2]), 3, 2000 + k, 3);
        }
    }

    /** A plus-shaped red/white spiral pillar with a gold cap, a lantern and a small star. */
    private static void candyPillar(Blueprint bp, int x, int y, int z, int h, int seed) {
        int[][] cells = {{0, 0}, {1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int i = 0; i < h; i++) {
            int yy = y + i;
            for (int c = 0; c < cells.length; c++) {
                int idx = c == 0 ? 0 : c - 1;
                boolean red = Math.floorMod(yy + idx * 2 + seed, 8) < 4;
                bp.set(x + cells[c][0], yy, z + cells[c][1], c == 0 ? Palette.WHITE : red ? Palette.RED : Palette.WHITE);
            }
        }
        int top = y + h;
        Shapes.disc(bp, x, top, z, 1.6, Palette.GOLD);
        bp.set(x, top + 1, z, Palette.SEA_LANTERN);
        Decor.star(bp, x, top + 2, z, new String[]{"..X..", "XXOXX", ".XOX.", "X...X"});
        // holly ring
        for (Dir d : Dir.values()) {
            bp.set(x + d.dx * 2, top - 1, z + d.dz * 2, Palette.SPRUCE_LEAVES);
            bp.set(x + d.dx * 2, top - 2, z + d.dz * 2, Palette.RED_WOOL);
        }
    }

    // ---------------------------------------------------------------- lobby

    private static void lobby(Blueprint bp) {
        int y = DECK;
        // deck: spruce planks with stripped-log beams, overhanging the tower front by two blocks
        for (int x = LOBBY_X1; x <= LOBBY_X2; x++)
            for (int z = -56; z <= LOBBY_Z2; z++) {
                boolean beam = Math.floorMod(x, 5) == 0;
                bp.set(x, y, z, beam ? Palette.axis("stripped_spruce_log", 'z') : Palette.SPRUCE_PLANKS);
            }
        for (int x = LOBBY_X1; x <= LOBBY_X2; x += 3)
            bp.set(x, y - 1, LOBBY_Z2 - 1, Palette.stairs("spruce_stairs", Dir.NORTH, true));
        for (int x = LOBBY_X1; x <= LOBBY_X2; x++) {
            bp.set(x, y - 1, LOBBY_Z2, Palette.stairs("spruce_stairs", Dir.NORTH, true));
            bp.remove(x, y + 1, LOBBY_Z2 - 1);
        }
        // the cabin at the back
        Decor.cabin(bp, -6, y, -65, 13, 9, 6, Dir.SOUTH, SEED + 77);
        // railing: fence, posts with lanterns, coloured bulbs on the front rail, barrier above
        BlockData barrier = Palette.of(Material.BARRIER);
        for (int x = LOBBY_X1; x <= LOBBY_X2; x++) {
            rail(bp, x, y + 1, LOBBY_Z2, x - LOBBY_X1, true, barrier);
            rail(bp, x, y + 1, LOBBY_Z1, x - LOBBY_X1, false, barrier);
        }
        for (int z = LOBBY_Z1; z <= LOBBY_Z2; z++) {
            rail(bp, LOBBY_X1, y + 1, z, z - LOBBY_Z1, false, barrier);
            rail(bp, LOBBY_X2, y + 1, z, z - LOBBY_Z1, false, barrier);
        }
        // string lights along both side rails, well above eye level
        for (int z = LOBBY_Z1 + 10; z + 5 <= LOBBY_Z2; z += 5) {
            Decor.stringLights(bp, new Pos(LOBBY_X1, y + 4, z), new Pos(LOBBY_X1, y + 4, z + 5), 1.2, z * 7L, 1);
            Decor.stringLights(bp, new Pos(LOBBY_X2, y + 4, z), new Pos(LOBBY_X2, y + 4, z + 5), 1.2, z * 11L, 1);
        }
        // a tree and presents on the deck, benches along the sides, a snowman
        Decor.christmasTree(bp, -7, y + 1, -50, 10, SEED + 5);
        presentsRing(bp, -7, y + 1, -50, 4.6, 4, SEED + 6);
        Decor.snowman(bp, 7, y + 1, -50, 1, Dir.SOUTH);
        for (int z = -45; z <= -40; z++) {
            if (z == -43) continue;
            bp.set(-9, y + 1, z, Palette.stairs("spruce_stairs", Dir.WEST, false));
            bp.set(9, y + 1, z, Palette.stairs("spruce_stairs", Dir.EAST, false));
        }
        bp.set(-9, y + 1, -43, Palette.LANTERN);
        bp.set(9, y + 1, -43, Palette.LANTERN);
        Decor.present(bp, -10, y + 1, -38, 2, 1, 2, Material.RED_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(bp, 9, y + 1, -38, 2, 2, 1, Material.GREEN_CONCRETE, Material.WHITE_WOOL);
        // red carpet path from the cabin door to the front rail
        for (int z = -56; z <= -41; z++) {
            bp.set(0, y + 1, z, Palette.of(Material.RED_CARPET));
            if (z % 3 == 0) {
                bp.set(-1, y + 1, z, Palette.of(Material.WHITE_CARPET));
                bp.set(1, y + 1, z, Palette.of(Material.WHITE_CARPET));
            }
        }
        // small parcels along the front rail (out of the middle of the view) and snow drifts
        Material[][] parcels = {{Material.RED_CONCRETE, Material.GOLD_BLOCK}, {Material.GREEN_CONCRETE, Material.RED_WOOL},
                {Material.WHITE_CONCRETE, Material.RED_WOOL}, {Material.RED_CONCRETE, Material.WHITE_WOOL}};
        int[] px = {-7, -6, 6, 7};
        for (int i = 0; i < px.length; i++)
            Decor.present(bp, px[i], y + 1, LOBBY_Z2 - 1, 1, 1, 1, parcels[i][0], parcels[i][1]);
        for (int x = LOBBY_X1 + 1; x <= LOBBY_X2 - 1; x++) {
            if (Math.abs(x) <= 3) continue; // keep the view straight ahead clear
            double n = Shapes.rand01(SEED + 88, x, 0, 0);
            if (n < 0.55 && bp.get(x, y + 1, LOBBY_Z2 - 1) == null)
                bp.set(x, y + 1, LOBBY_Z2 - 1, Palette.snowLayer(1 + (int) (n * 4)));
        }
        for (int z = LOBBY_Z1 + 10; z <= LOBBY_Z2 - 1; z++)
            for (int x : new int[]{LOBBY_X1 + 1, LOBBY_X2 - 1}) {
                double n = Shapes.rand01(SEED + 89, x, 0, z);
                if (n < 0.5 && bp.get(x, y + 1, z) == null) bp.set(x, y + 1, z, Palette.snowLayer(1 + (int) (n * 4)));
            }
        // light the deck (invisible light blocks)
        for (int x = -9; x <= 9; x += 6)
            for (int z = -55; z <= -38; z += 6) bp.set(x, y + 4, z, Palette.LIGHT);
        // wreaths, lanterns and lights on the tower's front face
        Decor.wreath(bp, -6, y - 9, LOBBY_Z2 - 1, Dir.SOUTH);
        Decor.wreath(bp, 6, y - 9, LOBBY_Z2 - 1, Dir.SOUTH);
        Decor.stringLights(bp, new Pos(LOBBY_X1, y - 3, LOBBY_Z2 - 1), new Pos(LOBBY_X2, y - 3, LOBBY_Z2 - 1), 3, 77);
        // the tower face seen from the lower floors: garlands, wreaths and lanterns at each floor's eye level
        int face = LOBBY_Z2 - 1;
        for (int k = 0; k < TntRunMap.FLOORS - 1; k++) {
            int gy = FLOOR_Y[k + 1] + 6;
            garland(bp, new Pos(LOBBY_X1, gy, face), new Pos(LOBBY_X2, gy, face), 3.5);
            Decor.wreath(bp, 0, gy - 7, face, Dir.SOUTH);
            for (int x = LOBBY_X1 + 2; x <= LOBBY_X2 - 2; x += 5) {
                if (Math.abs(x) <= 3) continue;
                bp.set(x, gy - 6, face, Palette.SPRUCE_FENCE);
                bp.set(x, gy - 7, face, Palette.HANGING_LANTERN);
            }
        }
    }

    /** A sagging garland of spruce/dark-oak leaves with a light bulb every third block. */
    private static void garland(Blueprint bp, Pos a, Pos b, double sag) {
        List<Pos> pts = Shapes.catenary(a, b, sag);
        List<BlockData> lights = Palette.LIGHTS;
        for (int i = 0; i < pts.size(); i++) {
            Pos p = pts.get(i);
            BlockData d = i % 3 == 1 ? lights.get((i / 3) % lights.size())
                    : i % 2 == 0 ? Palette.SPRUCE_LEAVES : Palette.DARK_OAK_LEAVES;
            bp.set(p.x(), p.y(), p.z(), d);
        }
    }

    /** A few presents in a ring on a flat deck (no ground check). */
    private static void presentsRing(Blueprint bp, int cx, int y, int cz, double r, int count, long seed) {
        Random rr = new Random(seed);
        for (int i = 0; i < count; i++) {
            double a = Math.PI / 4 + i * 2 * Math.PI / count;
            int w = 2, d = 2, h = 1 + rr.nextInt(2);
            int px = cx + (int) Math.round(Math.cos(a) * r) - 1, pz = cz + (int) Math.round(Math.sin(a) * r) - 1;
            Decor.present(bp, px, y, pz, w, h, d, rr);
        }
    }

    private static void rail(Blueprint bp, int x, int y, int z, int i, boolean front, BlockData barrier) {
        boolean corner = (x == LOBBY_X1 || x == LOBBY_X2) && (z == LOBBY_Z1 || z == LOBBY_Z2);
        if (front && corner) {
            // the front rail is fence only (open view over the arena), lantern posts at the corners
            bp.set(x, y, z, Palette.STRIPPED_SPRUCE_LOG);
            bp.set(x, y + 1, z, Palette.LANTERN);
            bp.set(x, y + 2, z, barrier);
            bp.set(x, y + 3, z, barrier);
            return;
        }
        if (front) {
            bp.set(x, y, z, Palette.SPRUCE_FENCE);
            bp.set(x, y + 1, z, barrier);
            bp.set(x, y + 2, z, barrier);
            bp.set(x, y + 3, z, barrier);
            return;
        }
        if (i % 5 == 0 || corner) {
            bp.set(x, y, z, Palette.STRIPPED_SPRUCE_LOG);
            bp.set(x, y + 1, z, Palette.STRIPPED_SPRUCE_LOG);
            bp.set(x, y + 2, z, Palette.LANTERN);
            bp.set(x, y + 3, z, barrier);
            return;
        }
        bp.set(x, y, z, Palette.SPRUCE_FENCE);
        bp.set(x, y + 1, z, barrier);
        bp.set(x, y + 2, z, barrier);
        bp.set(x, y + 3, z, barrier);
    }
}
