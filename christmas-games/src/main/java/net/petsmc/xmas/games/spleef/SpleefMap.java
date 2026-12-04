package net.petsmc.xmas.games.spleef;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Connect;
import net.petsmc.xmas.build.Decor;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Pattern;
import net.petsmc.xmas.build.Pos;
import net.petsmc.xmas.build.Shapes;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * "Snow Globe" (v6) — rebuilt Christmas Spleef arena, pure computation off the main thread.
 *
 * <pre>
 *   y 144     apex of the glass dome (sphere R = 40 around 0, 104, 0) with frosted snow-crown
 *   y 132-142 hanging sculpted gold/lantern star + stained-glass baubles
 *   y 126     lobby balcony deck (r = 25.0..glass) with South Winter Arrival Gateway &amp; connected railing
 *   y 114     floor 2 (top)    "Starlight Glade": 40-wide 8-lobed frost medallion with 4 diamond skylights
 *   y 102     floor 1 (middle) "Holly Archipelago": offset (+3,-2) islands &amp; 3-wide chokepoint bridges
 *   y  90     floor 0 (bottom) "Evergreen Crescent": offset (-3,+3) clover-ring with 4 large drop craters
 *             (all floors 12 apart, distinct readable top colours, no ice, BFS melt rings from 0)
 *   y  89-124 perch-free air band inside ARENA_R (28.0) — nothing solid except breakable floor blocks
 *   y  75-87  illuminated miniature alpine village visible through floor gaps &amp; clear eye-level glass
 *   y  52-74  ornate sculpted dark-oak/deepslate/quartz pedestal with recessed panels, pilasters, cornice
 *             and raised MERRY CHRISTMAS lettering (restrained gold)
 *   y  22-52  sculpted rocky island with overhangs, strata, frozen lake &amp; pier, South Welcome Gate
 *   r  76-112 hollow alpine mountain &amp; custom-pine forest backdrop crescent across a frozen moat
 * </pre>
 */
final class SpleefMap {

    private SpleefMap() {
    }

    // ---- geometry (block coordinates)
    static final int CX = 0, CZ = 0, CY = 104;
    /** Glass sphere radius. */
    static final double R = 40.0;
    /** Breakable floor Y levels, bottom to top (12 blocks apart). */
    static final int[] FLOOR_Y = {90, 102, 114};
    /** Reference radii (approx half-widths) per floor, bottom to top. */
    static final double[] FLOOR_R = {19.0, 20.5, 19.5};
    /** Horizontal arena boundary (strictly outside every floor block, well inside the glass dome). */
    static final double ARENA_R = 27.5;
    static final int BALCONY_Y = 126;
    static final double BALCONY_INNER = 25.0;
    static final int GROUND_Y = 52;
    static final int BASE_Y = 53;
    static final int BASE_TOP = 74;
    static final int VILLAGE_Y = 75;
    static final double ISLAND_R = 64.0;

    // ---- blocks (26.2 vanilla only; no ice on walkable floors!)
    private static final BlockData SNOW = Palette.SNOW_BLOCK;
    private static final BlockData WHITE_CONC = Palette.WHITE;
    private static final BlockData CALCITE = Palette.of(Material.CALCITE);
    private static final BlockData QUARTZ = Palette.QUARTZ;
    private static final BlockData SMOOTH_QUARTZ = Palette.of(Material.SMOOTH_QUARTZ);
    private static final BlockData CHISELED_QUARTZ = Palette.of(Material.CHISELED_QUARTZ_BLOCK);
    private static final BlockData LIGHT_BLUE_CONC = Palette.of(Material.LIGHT_BLUE_CONCRETE);
    private static final BlockData LIGHT_BLUE_TERR = Palette.of(Material.LIGHT_BLUE_TERRACOTTA);
    private static final BlockData RED_CONC = Palette.of(Material.RED_CONCRETE);
    private static final BlockData RED_TERR = Palette.of(Material.RED_TERRACOTTA);
    private static final BlockData GREEN_CONC = Palette.of(Material.GREEN_CONCRETE);
    private static final BlockData GREEN_TERR = Palette.of(Material.GREEN_TERRACOTTA);
    private static final BlockData LIME_TERR = Palette.of(Material.LIME_TERRACOTTA);
    /** Primary motif colour per floor (bottom holly green, middle crimson red, top frost blue). */
    private static final BlockData[] MOTIF = {GREEN_CONC, RED_CONC, LIGHT_BLUE_CONC};
    private static final BlockData GOLD = Palette.GOLD;
    private static final BlockData SEA_LANTERN = Palette.SEA_LANTERN;
    private static final BlockData PACKED_ICE = Palette.PACKED_ICE;
    private static final BlockData BLUE_ICE = Palette.BLUE_ICE;
    private static final BlockData DARK_OAK_PLANKS = Palette.DARK_OAK_PLANKS;
    private static final BlockData DARK_OAK_LOG = Palette.axis("dark_oak_log", 'y');
    private static final BlockData STRIPPED_DARK_OAK = Palette.axis("stripped_dark_oak_log", 'y');
    private static final BlockData SPRUCE_PLANKS = Palette.SPRUCE_PLANKS;
    private static final BlockData SPRUCE_LOG = Palette.axis("spruce_log", 'y');
    private static final BlockData STRIPPED_SPRUCE = Palette.axis("stripped_spruce_log", 'y');
    private static final BlockData PALE_OAK = Palette.of(Material.PALE_OAK_PLANKS);
    private static final BlockData RED_NETHER = Palette.of(Material.RED_NETHER_BRICKS);
    private static final BlockData STONE = Palette.of(Material.STONE);
    private static final BlockData ANDESITE = Palette.of(Material.ANDESITE);
    private static final BlockData TUFF = Palette.of(Material.TUFF);
    private static final BlockData TUFF_BRICKS = Palette.of(Material.TUFF_BRICKS);
    private static final BlockData DEEPSLATE = Palette.of(Material.DEEPSLATE);
    private static final BlockData DEEPSLATE_BRICKS = Palette.of(Material.DEEPSLATE_BRICKS);
    private static final BlockData DEEPSLATE_TILES = Palette.of(Material.DEEPSLATE_TILES);
    private static final BlockData POLISHED_DEEPSLATE = Palette.of(Material.POLISHED_DEEPSLATE);
    private static final BlockData COPPER = Palette.of(Material.WAXED_CUT_COPPER);
    private static final BlockData OXIDIZED_COPPER = Palette.of(Material.WAXED_OXIDIZED_CUT_COPPER);
    private static final BlockData OCHRE_FROGLIGHT = Palette.of(Material.OCHRE_FROGLIGHT);
    private static final BlockData PEARLESCENT_FROGLIGHT = Palette.of(Material.PEARLESCENT_FROGLIGHT);

    // =====================================================================================
    // Floors (deterministic breakable blocks + BFS melt rings from 0)
    // =====================================================================================

    /** One breakable floor block: position, original block and its BFS melt ring (0 = edge). */
    record FloorBlock(int x, int y, int z, BlockData data, int ring) {
    }

    private static List<FloorBlock> cachedFloors;

    /** Every breakable floor block of all three floors (deterministic, BFS melt rings from 0). */
    static synchronized List<FloorBlock> floorBlocks() {
        if (cachedFloors != null) return cachedFloors;
        List<FloorBlock> out = new ArrayList<>(6000);
        for (int f = 0; f < FLOOR_Y.length; f++) {
            int y = FLOOR_Y[f];
            Set<Long> cells = buildFloorShape(f);
            Map<Long, Integer> rings = bfsRings(cells);
            // Deterministic iteration order
            int bound = (int) Math.ceil(ARENA_R) + 1;
            for (int dx = -bound; dx <= bound; dx++) {
                for (int dz = -bound; dz <= bound; dz++) {
                    long k = key(dx, dz);
                    Integer ring = rings.get(k);
                    if (ring == null) continue;
                    BlockData b = floorBlockData(f, dx, dz, ring);
                    out.add(new FloorBlock(CX + dx, y, CZ + dz, b, ring));
                }
            }
        }
        cachedFloors = List.copyOf(out);
        return cachedFloors;
    }

    /** The floors only (pasted on every round reset). */
    static Blueprint floors(List<FloorBlock> blocks) {
        Blueprint bp = new Blueprint(blocks.size() + 16);
        for (FloorBlock fb : blocks) bp.set(fb.x(), fb.y(), fb.z(), fb.data());
        return bp;
    }

    /** Verified solid spawn spots on the top floor (for 16+ players). */
    static List<double[]> topFloorSpawnSpots(int maxPlayers) {
        Set<Long> top = buildFloorShape(FLOOR_Y.length - 1);
        List<double[]> out = new ArrayList<>();
        double[] deg = {0, 180, 90, 270, 45, 225, 135, 315,
                22.5, 202.5, 112.5, 292.5, 67.5, 247.5, 157.5, 337.5};
        for (double dg : deg) addSolidSpot(out, top, Math.toRadians(dg), 12.8);
        int extra = Math.max(0, maxPlayers - deg.length);
        int inner = (extra + 1) / 2, outer = extra - inner;
        for (int i = 0; i < inner; i++) addSolidSpot(out, top, 2 * Math.PI * i / Math.max(1, inner) + 0.25, 4.0);
        for (int i = 0; i < outer; i++) addSolidSpot(out, top, 2 * Math.PI * i / Math.max(1, outer) + 0.12, 16.0);
        return out;
    }

    private static void addSolidSpot(List<double[]> out, Set<Long> top, double angle, double targetR) {
        for (double dr = 0; dr <= 8.0; dr += 0.5) {
            for (int sg : (dr == 0 ? new int[]{1} : new int[]{1, -1})) {
                double r = targetR + sg * dr;
                if (r < 1.5 || r > 18.5) continue;
                int dx = (int) Math.round(Math.cos(angle) * r);
                int dz = (int) Math.round(Math.sin(angle) * r);
                // Ensure the cell and its 4 neighbours are solid so no player spawns on a 1-wide precipice
                if (top.contains(key(dx, dz)) && top.contains(key(dx + 1, dz)) && top.contains(key(dx - 1, dz))
                        && top.contains(key(dx, dz + 1)) && top.contains(key(dx, dz - 1))) {
                    out.add(new double[]{CX + dx + 0.5, CZ + dz + 0.5});
                    return;
                }
            }
        }
        out.add(new double[]{CX + 0.5, CZ + 0.5});
    }

    private static Set<Long> buildFloorShape(int f) {
        Set<Long> cells = new HashSet<>();
        int bound = 25;
        for (int dx = -bound; dx <= bound; dx++) {
            for (int dz = -bound; dz <= bound; dz++) {
                // Hard safety clamp well inside ARENA_R so no floor block ever touches the boundary
                if (dx * dx + dz * dz > 24.0 * 24.0) continue;
                boolean in = switch (f) {
                    case 2 -> inTopFloor(dx, dz);
                    case 1 -> inMiddleFloor(dx, dz);
                    case 0 -> inBottomFloor(dx, dz);
                    default -> throw new IllegalArgumentException("Unexpected Spleef floor index: " + f);
                };
                if (in) cells.add(key(dx, dz));
            }
        }
        return cells;
    }

    /**
     * Top floor (y 114, ~40 blocks wide): 8-lobed alpine frost medallion with 4 diamond skylights
     * carved at r = 7.8 on the diagonals (spawn rings at r 4, 12.8, 16 stay completely solid).
     */
    private static boolean inTopFloor(int dx, int dz) {
        double d = Math.hypot(dx, dz);
        double a = Math.atan2(dz, dx);
        double outer = 18.8 + 1.5 * Math.cos(8 * a) + 0.5 * Math.cos(4 * a);
        if (d > outer) return false;
        // Four crisp diamond skylights on the 45-degree diagonals (between hub and spawn ring)
        for (int k = 0; k < 4; k++) {
            double ha = k * Math.PI / 2 + Math.PI / 4;
            double hx = Math.cos(ha) * 7.8, hz = Math.sin(ha) * 7.8;
            if (Math.abs(dx - hx) + Math.abs(dz - hz) < 2.65) return false;
        }
        return true;
    }

    /**
     * Middle floor (y 102, offset +3, -2): "Holly Archipelago" — central octagonal hub + 5 offset
     * outer islands joined by 3-wide chokepoint bridges and partial rim causeways. Upper edges
     * have large open voids below them so falling off the top edge is genuinely dangerous.
     */
    private static boolean inMiddleFloor(int dx, int dz) {
        double ox = dx - 2.5, oz = dz + 2.0;
        // Central octagonal hub (r ~6.8)
        if (Math.hypot(ox, oz) <= 6.8 && Math.abs(ox) + Math.abs(oz) <= 9.2) return true;
        // 5 asymmetric outer islands around the hub
        double[][] islands = {
                {14.2, 0.0, 5.8},
                {4.2, 14.5, 5.6},
                {-12.8, 9.0, 5.9},
                {-13.8, -6.5, 5.5},
                {3.0, -14.2, 5.7}
        };
        for (double[] isl : islands) {
            if (Math.hypot(ox - isl[0], oz - isl[1]) <= isl[2]) return true;
        }
        // Spokes from hub to each island (chokepoint bridges, width ~3.2 tapering to 2.4 in middle)
        for (double[] isl : islands) {
            if (onBridge(ox, oz, 0, 0, isl[0], isl[1], 1.75)) return true;
        }
        // 3 perimeter causeway bridges linking adjacent islands (creating tactical loops, leaving 2 wide gaps)
        int[][] loops = {{0, 1}, {2, 3}, {3, 4}};
        for (int[] e : loops) {
            double[] a = islands[e[0]], b = islands[e[1]];
            if (onBridge(ox, oz, a[0], a[1], b[0], b[1], 1.45)) return true;
        }
        return false;
    }

    /**
     * Bottom floor (y 90, offset -3, +3): "Evergreen Crescent &amp; Craters" — asymmetric sculpted
     * arena with 4 large oval drop craters and a scalloped outer edge offset away from the middle
     * floor's NE islands.
     */
    private static boolean inBottomFloor(int dx, int dz) {
        double ox = dx + 3.0, oz = dz - 3.0;
        double d = Math.hypot(ox, oz);
        double a = Math.atan2(oz, ox);
        double outer = 17.8 + 1.8 * Math.cos(6 * a + 0.4) - 0.9 * Math.sin(3 * a);
        if (d > outer) return false;
        // 4 large drop craters leaving wide curving lanes and a central holly island (r ~5.2)
        double[][] craters = {
                {8.5, 5.5, 3.6},
                {-6.0, 8.8, 3.7},
                {-9.2, -5.0, 3.8},
                {5.5, -8.5, 3.5}
        };
        for (double[] c : craters) {
            if (Math.hypot(ox - c[0], oz - c[1]) <= c[2]) return false;
        }
        return true;
    }

    private static boolean onBridge(double x, double z, double x1, double z1, double x2, double z2, double halfW) {
        double vx = x2 - x1, vz = z2 - z1;
        double len2 = vx * vx + vz * vz;
        if (len2 < 1e-6) return false;
        double t = ((x - x1) * vx + (z - z1) * vz) / len2;
        if (t < 0 || t > 1) return false;
        double px = x1 + t * vx, pz = z1 + t * vz;
        // Subtle hourglass pinch at midpoint (t = 0.5) for crisp chokepoint feel
        double w = halfW * (0.85 + 0.30 * Math.abs(t - 0.5) * 2.0);
        return Math.hypot(x - px, z - pz) <= w;
    }

    /** Multi-source BFS distance from any non-floor 4-neighbour (contiguous rings starting at 0). */
    private static Map<Long, Integer> bfsRings(Set<Long> cells) {
        Map<Long, Integer> dist = new HashMap<>(cells.size() * 2);
        ArrayDeque<Long> q = new ArrayDeque<>();
        int[] ndx = {1, -1, 0, 0};
        int[] ndz = {0, 0, 1, -1};
        for (long k : cells) {
            int dx = (int) (k >> 32), dz = (int) k;
            boolean edge = false;
            for (int i = 0; i < 4; i++) {
                if (!cells.contains(key(dx + ndx[i], dz + ndz[i]))) {
                    edge = true;
                    break;
                }
            }
            if (edge) {
                dist.put(k, 0);
                q.add(k);
            }
        }
        while (!q.isEmpty()) {
            long k = q.poll();
            int dx = (int) (k >> 32), dz = (int) k;
            int d = dist.get(k);
            for (int i = 0; i < 4; i++) {
                long nk = key(dx + ndx[i], dz + ndz[i]);
                if (cells.contains(nk) && !dist.containsKey(nk)) {
                    dist.put(nk, d + 1);
                    q.add(nk);
                }
            }
        }
        return dist;
    }

    /**
     * 100% pure Snow Blocks on every single breakable floor cell (every floor block is crisp snow
     * and breaks instantly in one hit with the Frost Shovel or a snowball).
     */
    private static BlockData floorBlockData(int f, int dx, int dz, int ring) {
        return SNOW;
    }

    private static long key(int dx, int dz) {
        return ((long) dx << 32) ^ (dz & 0xffffffffL);
    }

    /** Signed clustered 2D value noise in [-1, 1] at unit scale. */
    private static double n2(long seed, double x, double z) {
        return Shapes.noise2(seed, x, z, 1.0) * 2.0 - 1.0;
    }

    // =====================================================================================
    // Full Map Blueprint
    // =====================================================================================

    /** Builds the complete Snow Globe v6 map off-thread, finishing all connected states. */
    static Blueprint full() {
        Blueprint bp = new Blueprint(450_000);
        islandAndLake(bp);
        mountainBackdrop(bp);
        pedestal(bp);
        welcomeGate(bp);
        glassGlobe(bp);
        village(bp);
        balconyAndArrivalGateway(bp);
        chandelier(bp);
        underFloorLights(bp);
        for (FloorBlock fb : floorBlocks()) bp.set(fb.x(), fb.y(), fb.z(), fb.data());
        Connect.finish(bp);
        return bp;
    }

    private static boolean inside(double dx, double y, double dz) {
        double h = y - CY;
        return dx * dx + h * h + dz * dz < (R - 1.1) * (R - 1.1);
    }

    private static double innerRadius(int y) {
        double h = y - CY;
        double d2 = (R - 1.05) * (R - 1.05) - h * h;
        return d2 <= 0 ? 0 : Math.sqrt(d2);
    }

    // =====================================================================================
    // 1. Sculpted Rocky Island with Overhangs, Strata, Frozen Lake & Custom Pines
    // =====================================================================================

    private static double islandRadius(double a) {
        // Organic non-symmetric coastline (protrudes slightly SE for the frozen lake, S for the welcome gate)
        double n1 = n2(301, Math.cos(a) * 1.4, Math.sin(a) * 1.4);
        double n2 = n2(302, Math.cos(a) * 3.0, Math.sin(a) * 3.0);
        double seBulge = 6.5 * Math.exp(-Math.pow(wrapAngle(a - 0.65), 2) / 0.55);
        double sGate = 4.5 * Math.exp(-Math.pow(wrapAngle(a - Math.PI / 2), 2) / 0.18);
        return ISLAND_R + n1 * 7.5 + n2 * 3.0 + seBulge + sGate;
    }

    private static double wrapAngle(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    private static boolean inFrozenLake(int x, int z) {
        // Organic kidney-shaped alpine lake on the East / South-East terrace (r ~37..60)
        double lx = (x - 42.0) / 14.5;
        double lz = (z - 22.0) / 19.0;
        double bend = Math.sin((z - 22.0) * 0.10) * 0.28;
        double d = Math.hypot(lx - bend, lz);
        double n = n2(411, x * 0.08, z * 0.08) * 0.20;
        return d + n < 1.0 && Math.hypot(x, z) > 36.8;
    }

    private static void islandAndLake(Blueprint bp) {
        int maxR = 78;
        // 1a. Top terrain surface + frozen lake + rock overhangs (hollow shell underneath to stay fast!)
        for (int dx = -maxR; dx <= maxR; dx++) {
            for (int dz = -maxR; dz <= maxR; dz++) {
                double d = Math.hypot(dx, dz);
                double a = Math.atan2(dz, dx);
                double rim = islandRadius(a);
                if (d > rim + 1.5) continue;

                int x = CX + dx, z = CZ + dz;
                // Gentle ground contour away from the flat pedestal plaza
                int topY = GROUND_Y;
                boolean lake = inFrozenLake(x, z);
                if (d > 37.5 && !lake) {
                    double hill = n2(333, x * 0.045, z * 0.045);
                    double edgeFade = Math.max(0, Math.min(1, (rim - d) / 10.0));
                    // Keep south avenue (around x = 0, z > 35) flat for the Welcome Gate & visit view
                    boolean onSouthAve = Math.abs(dx) <= 9 && dz > 34;
                    if (!onSouthAve) {
                        topY = GROUND_Y + (int) Math.round(Math.max(0, hill * 3.8 * edgeFade));
                    }
                }

                // Surface layer
                if (d <= rim) {
                    if (lake) {
                        // Deep crystalline frozen lake (y 51 ice over dark-prismarine/deepslate depth)
                        double lakeN = n2(419, x * 0.12, z * 0.12);
                        bp.set(x, GROUND_Y - 1, z, lakeN > 0.25 ? BLUE_ICE : PACKED_ICE);
                        bp.set(x, GROUND_Y - 2, z, lakeN > 0.45 ? SEA_LANTERN : BLUE_ICE);
                        bp.set(x, GROUND_Y - 3, z, DEEPSLATE_TILES);
                    } else if (d <= 36.2) {
                        // Flat stone/snow foundation under pedestal
                        bp.set(x, GROUND_Y, z, POLISHED_DEEPSLATE);
                        bp.set(x, GROUND_Y - 1, z, DEEPSLATE);
                    } else {
                        // Snow plaza with cobbled promenade & south avenue
                        BlockData surf = surfaceBlock(dx, dz, d, topY);
                        bp.set(x, topY, z, surf);
                        for (int y = GROUND_Y - 1; y < topY; y++) bp.set(x, y, z, CALCITE);
                        bp.set(x, GROUND_Y - 1, z, d > rim - 5 ? STONE : CALCITE);
                        bp.set(x, GROUND_Y - 2, z, ANDESITE);
                    }
                }

                // Layered rocky island underside with REAL overhangs (crust juts 4-6 blocks past cliff wall!)
                double bottomDepth = 22.0 * Math.pow(Math.max(0, 1.0 - Math.pow(d / (rim + 0.5), 1.65)), 0.72)
                        + 6.5 * n2(355, x * 0.06, z * 0.06);
                int bottomY = Math.max(22, GROUND_Y - 4 - (int) Math.round(Math.max(0, bottomDepth)));
                // Undercut profile: between y = 49 and y = 42, the rock pulls INWARD by 3-6 blocks!
                for (int y = bottomY; y <= GROUND_Y - 3; y++) {
                    double depthBelow = GROUND_Y - y;
                    double undercut = (depthBelow <= 9)
                            ? Math.sin(depthBelow / 9.0 * Math.PI) * (4.2 + 1.5 * n2(366, a * 2.5, y * 0.2))
                            : 0;
                    double taper = Math.pow(Math.max(0, (y - 21.0) / (GROUND_Y - 21.0)), 0.52);
                    double layerR = rim * taper - undercut;
                    if (d > layerR) continue;
                    // Hollow core: only place outer 3.5-block shell or bottom 2-block keel!
                    if (d < layerR - 3.5 && y > bottomY + 2) continue;
                    bp.set(x, y, z, rockStrata(x, y, z, layerR - d));
                }

                // Hanging icicles beneath the rocky overhang lip!
                if (d >= rim - 3.5 && d <= rim - 0.5 && Shapes.rand01(377, x, 0, z) < 0.09) {
                    int icLen = 3 + (int) (Shapes.rand01(378, x, 1, z) * 6);
                    for (int k = 1; k <= icLen; k++) {
                        bp.set(x, GROUND_Y - 2 - k, z, k == icLen ? Palette.of("end_rod[facing=down]")
                                : k <= 2 ? PACKED_ICE : BLUE_ICE);
                    }
                }
            }
        }

        // 1b. Wooden skating pier on the frozen lake with lanterns & snow drift
        buildLakePier(bp);

        // 1c. Custom organic alpine pines around the island rim (varied heights, clustered ornaments, NO single-cube baubles!)
        double[][] treeSpots = {
                {-46, -24, 24}, {-54, -6, 19}, {-49, 18, 22}, {-38, 36, 17},
                {-24, 48, 15}, {20, 49, 16}, {52, -16, 23}, {46, -34, 26},
                {28, -48, 28}, {6, -54, 25}, {-18, -50, 27}, {-36, -40, 21},
                {58, 2, 18}, {-56, 8, 15}, {-32, 42, 13}, {32, -42, 17}
        };
        for (int i = 0; i < treeSpots.length; i++) {
            int tx = (int) treeSpots[i][0], tz = (int) treeSpots[i][1], h = (int) treeSpots[i][2];
            if (inFrozenLake(tx, tz)) continue;
            int ty = findGroundY(bp, tx, tz);
            if (ty >= GROUND_Y) customPine(bp, tx, ty + 1, tz, h, 1800 + i, true);
        }

        // 1d. Cozy glowing lamp posts along the promenade ring & south avenue (restrained dark-oak + lantern)
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6 + Math.PI / 12;
            int lx = (int) Math.round(Math.cos(a) * 39.5);
            int lz = (int) Math.round(Math.sin(a) * 39.5);
            if (inFrozenLake(lx, lz) || (Math.abs(lx) < 8 && lz > 35)) continue;
            int ly = findGroundY(bp, lx, lz);
            if (ly >= GROUND_Y) alpineLamp(bp, lx, ly + 1, lz);
        }

        // 1e. Two cozy alpine timber cottages nestled on the West & North-East terraces
        buildIslandCottage(bp, -47, -14, Dir.EAST, 910);
        buildIslandCottage(bp, 42, -32, Dir.SOUTH, 920);

        // 1f. Showpiece exterior spectacles: 4 giant candy-cane arches, Holiday Express mini train,
        // giant illuminated plaza Christmas tree + wrapped presents, and north frozen waterfall!
        buildExteriorCandyCanes(bp);
        buildHolidayMiniTrain(bp);
        buildHeroPlazaTree(bp, -42, 24);
    }

    private static void buildExteriorCandyCanes(Blueprint bp) {
        // 4 monumental candy canes arching gracefully around the snow globe plaza (r ~46)
        double[] angles = {-Math.PI * 0.78, -Math.PI * 0.22, Math.PI * 0.18, Math.PI * 0.82};
        for (int i = 0; i < angles.length; i++) {
            double a = angles[i];
            int bx = CX + (int) Math.round(Math.cos(a) * 46.0);
            int bz = CZ + (int) Math.round(Math.sin(a) * 46.0);
            if (inFrozenLake(bx, bz)) continue;
            int by = findGroundY(bp, bx, bz);
            if (by < GROUND_Y) continue;
            // Curved 17-block tall peppermint candy cane with 3x3 cross-section & hanging lantern
            double ix = -Math.cos(a), iz = -Math.sin(a); // crook leans gracefully inward toward globe
            for (int dy = 1; dy <= 14; dy++) {
                BlockData mat = ((dy / 2) % 2 == 0) ? RED_CONC : WHITE_CONC;
                for (int ox = -1; ox <= 1; ox++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        if (Math.abs(ox) + Math.abs(oz) <= 1) bp.set(bx + ox, by + dy, bz + oz, mat);
                    }
                }
            }
            for (int step = 0; step <= 14; step++) {
                double t = step / 14.0 * Math.PI;
                double reach = (1.0 - Math.cos(t)) * 3.6;
                double lift = Math.sin(t) * 4.2;
                int hx = bx + (int) Math.round(ix * reach);
                int hz = bz + (int) Math.round(iz * reach);
                int hy = by + 14 + (int) Math.round(lift);
                BlockData mat = ((step / 2) % 2 == 0) ? RED_CONC : WHITE_CONC;
                for (int ox = -1; ox <= 1; ox++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        if (Math.abs(ox) + Math.abs(oz) <= 1) bp.set(hx + ox, hy, hz + oz, mat);
                    }
                }
                if (step == 14) {
                    bp.set(hx, hy - 1, hz, Palette.CHAIN);
                    bp.set(hx, hy - 2, hz, Palette.HANGING_LANTERN);
                }
            }
        }
    }

    private static void buildHolidayMiniTrain(Blueprint bp) {
        // Festive Holiday Express steam train curving along the West/South-West island promenade!
        // Curved rail arc from angle 125 deg to 205 deg at r = 42.5
        int trackY = GROUND_Y + 1;
        for (int deg = 115; deg <= 215; deg += 2) {
            double a = Math.toRadians(deg);
            for (double dr : new double[]{-1.1, 0.0, 1.1}) {
                int rx = CX + (int) Math.round(Math.cos(a) * (42.5 + dr));
                int rz = CZ + (int) Math.round(Math.sin(a) * (42.5 + dr));
                bp.set(rx, GROUND_Y, rz, (dr == 0.0) ? TUFF_BRICKS : DEEPSLATE_BRICKS);
                if (Math.abs(dr) < 0.2 && deg % 4 == 0) {
                    bp.set(rx, trackY, rz, Palette.of("spruce_slab[type=bottom]"));
                }
            }
        }
        // Locomotive at angle 132 deg + 2 glowing gift coaches at 152 & 172 deg
        double[] carAngles = {132.0, 152.0, 172.0};
        BlockData[] carCols = {RED_CONC, GREEN_CONC, RED_CONC};
        for (int c = 0; c < carAngles.length; c++) {
            double a = Math.toRadians(carAngles[c]);
            double tx = -Math.sin(a), tz = Math.cos(a); // tangent
            double nx = Math.cos(a), nz = Math.sin(a); // radial normal
            double cx = Math.cos(a) * 42.5, cz = Math.sin(a) * 42.5;
            for (int along = -4; along <= 4; along++) {
                for (int across = -1; across <= 1; across++) {
                    int wx = CX + (int) Math.round(cx + tx * along + nx * across);
                    int wz = CZ + (int) Math.round(cz + tz * along + nz * across);
                    // Chassis & wheels
                    bp.set(wx, trackY, wz, (Math.abs(across) == 1 && Math.abs(along) == 3) ? GOLD : POLISHED_DEEPSLATE);
                    // Car body
                    if (c == 0) {
                        // Steam engine: boiler forward (+along), cab rear (-along), brass headlight, smokestack!
                        if (along <= -1) {
                            bp.set(wx, trackY + 1, wz, RED_CONC);
                            bp.set(wx, trackY + 2, wz, (Math.abs(across) == 1 && along == -2) ? OCHRE_FROGLIGHT : RED_CONC);
                            bp.set(wx, trackY + 3, wz, DARK_OAK_PLANKS);
                            bp.set(wx, trackY + 4, wz, SNOW);
                        } else {
                            bp.set(wx, trackY + 1, wz, (across == 0) ? DEEPSLATE_BRICKS : RED_CONC);
                            if (across == 0) bp.set(wx, trackY + 2, wz, (along == 4) ? OCHRE_FROGLIGHT : DEEPSLATE_TILES);
                            if (across == 0 && along == 3) {
                                bp.set(wx, trackY + 3, wz, GOLD);
                                bp.set(wx, trackY + 4, wz, POLISHED_DEEPSLATE);
                                // Billowing white glass steam plume!
                                bp.set(wx, trackY + 5, wz, Palette.of(Material.WHITE_STAINED_GLASS));
                                bp.set(wx - (int) Math.round(tx), trackY + 6, wz - (int) Math.round(tz), Palette.of(Material.WHITE_STAINED_GLASS));
                                bp.set(wx - (int) Math.round(tx * 2), trackY + 7, wz - (int) Math.round(tz * 2), Palette.of(Material.WHITE_STAINED_GLASS));
                            }
                        }
                    } else {
                        // Festive passenger / gift coach with warm glowing windows & snow roof
                        bp.set(wx, trackY + 1, wz, carCols[c]);
                        bp.set(wx, trackY + 2, wz, (Math.abs(across) == 1 && (along == -2 || along == 0 || along == 2))
                                ? OCHRE_FROGLIGHT : carCols[c]);
                        bp.set(wx, trackY + 3, wz, (Math.abs(across) == 1) ? GOLD : DARK_OAK_PLANKS);
                        if (across == 0) bp.set(wx, trackY + 4, wz, SNOW);
                    }
                }
            }
        }
    }

    private static void buildHeroPlazaTree(Blueprint bp, int tx, int tz) {
        int ty = findGroundY(bp, tx, tz);
        if (ty < GROUND_Y) return;
        customPine(bp, tx, ty + 1, tz, 26, 4444, true);
        // Glowing golden star topper
        for (int dy = 0; dy <= 2; dy++) bp.set(tx, ty + 28 + dy, tz, GOLD);
        bp.set(tx - 1, ty + 29, tz, GOLD);
        bp.set(tx + 1, ty + 29, tz, GOLD);
        bp.set(tx, ty + 29, tz - 1, GOLD);
        bp.set(tx, ty + 29, tz + 1, GOLD);
        bp.set(tx, ty + 29, tz, OCHRE_FROGLIGHT);
        // Oversized wrapped Christmas presents clustered around the base
        BlockData[] wraps = {RED_CONC, GREEN_CONC, LIGHT_BLUE_CONC, Palette.of(Material.MAGENTA_CONCRETE)};
        int[][] spots = {{-4, -2}, {4, -1}, {-3, 4}, {3, 3}, {0, 5}};
        for (int i = 0; i < spots.length; i++) {
            int gx = tx + spots[i][0], gz = tz + spots[i][1];
            int gy = findGroundY(bp, gx, gz);
            if (gy < GROUND_Y) continue;
            BlockData w = wraps[i % wraps.length];
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 1; dy <= 3; dy++) {
                        boolean ribbon = (dx == 0 || dz == 0);
                        bp.set(gx + dx, gy + dy, gz + dz, ribbon ? GOLD : w);
                    }
                }
            }
            bp.set(gx, gy + 4, gz, GOLD);
        }
    }

    private static BlockData surfaceBlock(int dx, int dz, double d, int topY) {
        // Stone cobbled promenade ring around pedestal (r 36..41) + South welcome avenue
        boolean onRing = d >= 36.2 && d <= 41.2;
        boolean onAve = Math.abs(dx) <= 5 && dz >= 36 && dz <= 65;
        if (onRing || onAve) {
            if (Math.abs(dx) == 5 && onAve) return POLISHED_DEEPSLATE;
            double n = n2(319, dx * 0.25, dz * 0.25);
            return n > 0.35 ? TUFF_BRICKS : n > -0.15 ? ANDESITE : STONE;
        }
        double sn = n2(321, dx * 0.14, dz * 0.14);
        return sn > 0.42 ? CALCITE : SNOW;
    }

    private static BlockData rockStrata(int x, int y, int z, double depthIn) {
        double wave = n2(341, x * 0.08, z * 0.08) * 3.0;
        double wy = y + wave;
        if (wy >= 47) return CALCITE;
        if (wy >= 40) return n2(342, x * 0.18, y * 0.25) > 0.15 ? ANDESITE : STONE;
        if (wy >= 32) return n2(343, x * 0.16, z * 0.16) > 0.10 ? TUFF : DEEPSLATE;
        return n2(344, x * 0.20, y * 0.20) > 0.25 ? DEEPSLATE_BRICKS : DEEPSLATE;
    }

    private static int findGroundY(Blueprint bp, int x, int z) {
        for (int y = GROUND_Y + 8; y >= GROUND_Y - 2; y--) {
            if (bp.solid(x, y, z)) return y;
        }
        return GROUND_Y;
    }

    private static void buildLakePier(Blueprint bp) {
        // Timber pier jutting out onto the frozen lake from the west bank (x = 29..37, z = 20..24)
        for (int x = 29; x <= 38; x++) {
            for (int z = 20; z <= 24; z++) {
                bp.set(x, GROUND_Y, z, (x % 3 == 0) ? STRIPPED_SPRUCE : SPRUCE_PLANKS);
                if ((x == 30 || x == 34 || x == 38) && (z == 20 || z == 24)) {
                    for (int y = GROUND_Y - 3; y <= GROUND_Y + 1; y++) bp.set(x, y, z, DARK_OAK_LOG);
                    if (x == 38) bp.set(x, GROUND_Y + 2, z, Palette.LANTERN);
                } else if (z == 20 || z == 24) {
                    bp.set(x, GROUND_Y + 1, z, Palette.of("spruce_fence"));
                }
            }
        }
    }

    private static void alpineLamp(Blueprint bp, int x, int y, int z) {
        bp.set(x, y, z, Palette.of("deepslate_brick_wall"));
        bp.set(x, y + 1, z, Palette.of("spruce_fence"));
        bp.set(x, y + 2, z, Palette.of("spruce_fence"));
        bp.set(x, y + 3, z, Palette.of("spruce_fence"));
        bp.set(x, y + 4, z, Palette.of("spruce_slab[type=bottom]"));
        bp.set(x, y + 3, z + 1, Palette.of("spruce_fence"));
        bp.set(x, y + 2, z + 1, Palette.HANGING_LANTERN);
    }

    private static void buildIslandCottage(Blueprint bp, int cx, int cz, Dir face, int seed) {
        int baseY = findGroundY(bp, cx, cz);
        // Stone foundation pad
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++)
                for (int y = baseY - 2; y <= baseY; y++)
                    bp.set(cx + dx, y, cz + dz, TUFF_BRICKS);
        // Timber walls (7x6 footprint, 4 tall) with glowing warm windows
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean edge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                for (int dy = 1; dy <= 4; dy++) {
                    if (!edge) continue;
                    if (corner) {
                        bp.set(cx + dx, baseY + dy, cz + dz, DARK_OAK_LOG);
                    } else if (dy == 1) {
                        bp.set(cx + dx, baseY + dy, cz + dz, TUFF_BRICKS);
                    } else if ((dy == 2 || dy == 3) && (dx == 0 || dz == 0)) {
                        bp.set(cx + dx, baseY + dy, cz + dz, OCHRE_FROGLIGHT);
                    } else {
                        bp.set(cx + dx, baseY + dy, cz + dz, SPRUCE_PLANKS);
                    }
                }
            }
        }
        // Pitched snow-draped roof with overhanging eaves
        for (int row = 0; row <= 4; row++) {
            int ry = baseY + 4 + row;
            int span = 4 - row;
            for (int dx = -4; dx <= 4; dx++) {
                if (span == 0) {
                    bp.set(cx + dx, ry, cz, SNOW);
                } else {
                    bp.set(cx + dx, ry, cz - span, Palette.stairs("spruce_stairs", Dir.SOUTH, false));
                    bp.set(cx + dx, ry, cz + span, Palette.stairs("spruce_stairs", Dir.NORTH, false));
                    if (Math.abs(dx) <= 3 && row > 0) {
                        bp.set(cx + dx, ry, cz - span + 1, SPRUCE_PLANKS);
                        bp.set(cx + dx, ry, cz + span - 1, SPRUCE_PLANKS);
                    }
                    bp.set(cx + dx, ry + 1, cz - span, Palette.snowLayer(3));
                    bp.set(cx + dx, ry + 1, cz + span, Palette.snowLayer(3));
                }
            }
        }
        // Stone chimney with subtle smoke wisp
        for (int dy = 1; dy <= 9; dy++) bp.set(cx + 2, baseY + dy, cz - 1, DEEPSLATE_BRICKS);
        bp.set(cx + 2, baseY + 10, cz - 1, Palette.of("cobblestone_wall"));
        bp.set(cx + 2, baseY + 11, cz - 1, Palette.of(Material.WHITE_STAINED_GLASS));
    }

    /**
     * Custom organic conifer: flared root buttresses, slight trunk lean, drooping layered boughs
     * with snow caps, and clustered warm/festive ornaments tucked inside the foliage (never single-cube
     * random baubles!).
     */
    private static void customPine(Blueprint bp, int x, int y, int z, int height, int seed, boolean decorate) {
        Random rnd = new Random(seed);
        double leanX = (rnd.nextDouble() - 0.5) * 0.10;
        double leanZ = (rnd.nextDouble() - 0.5) * 0.10;
        BlockData leaves = Palette.SPRUCE_LEAVES;

        // Flared root buttresses
        for (Dir d : Dir.values()) {
            bp.set(x + d.dx, y, z + d.dz, DARK_OAK_LOG);
            if (height >= 18) bp.set(x + d.dx, y + 1, z + d.dz, Palette.stairs("dark_oak_stairs", d.opposite(), false));
        }

        // Tapered leaning trunk
        for (int dy = 0; dy < height - 2; dy++) {
            int tx = x + (int) Math.round(leanX * dy);
            int tz = z + (int) Math.round(leanZ * dy);
            bp.set(tx, y + dy, tz, DARK_OAK_LOG);
            if (height >= 20 && dy < height / 3) {
                bp.set(tx + 1, y + dy, tz, DARK_OAK_LOG);
                bp.set(tx, y + dy, tz + 1, DARK_OAK_LOG);
            }
        }

        // Tiered drooping needle whorls
        int crownStart = Math.max(3, height / 5);
        double maxR = Math.max(2.6, height * 0.25);
        for (int dy = crownStart; dy <= height; dy++) {
            double frac = (double) (dy - crownStart) / Math.max(1, height - crownStart);
            int tx = x + (int) Math.round(leanX * dy);
            int tz = z + (int) Math.round(leanZ * dy);
            // Tiered saw-tooth profile for natural spruce branch tiers
            double tierWave = 0.72 + 0.34 * (1.0 - ((dy - crownStart) % 3) / 2.5);
            double r = Math.max(0.6, maxR * (1.0 - frac * 0.92) * tierWave);
            int ir = (int) Math.ceil(r) + 1;
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    double d = Math.hypot(dx, dz);
                    double ang = Math.atan2(dz, dx);
                    double bough = r * (0.86 + 0.22 * Math.cos(5 * ang + dy * 0.7 + seed));
                    if (d > bough) continue;
                    int wx = tx + dx, wz = tz + dz;
                    // Droop outer tips down 1 block
                    int wy = y + dy - (d > bough - 0.9 && dy > crownStart + 1 && dy < height - 2 ? 1 : 0);
                    if (!bp.has(wx, wy, wz)) bp.set(wx, wy, wz, leaves);
                    // Crisp snow drift on upper needles
                    if (d >= bough - 1.3 && n2(seed + 19, wx * 0.35, wz * 0.35) > -0.15) {
                        if (!bp.has(wx, wy + 1, wz)) bp.set(wx, wy + 1, wz, Palette.snowLayer(2));
                    }
                }
            }
        }
        // Snow-dusted spire tip
        int tipX = x + (int) Math.round(leanX * height);
        int tipZ = z + (int) Math.round(leanZ * height);
        bp.set(tipX, y + height + 1, tipZ, leaves);
        bp.set(tipX, y + height + 2, tipZ, Palette.snowLayer(4));

        // Clustered ornaments (paired warm lantern + accent cluster tucked on 3-4 bough ledges, NOT random cubes)
        if (decorate && height >= 16) {
            BlockData[] accent = {RED_CONC, GOLD, LIGHT_BLUE_CONC};
            int clusters = Math.min(5, height / 5);
            for (int c = 0; c < clusters; c++) {
                int cy = y + crownStart + 2 + c * 3;
                if (cy >= y + height - 3) break;
                double a = seed * 0.7 + c * 2.1;
                double frac = (double) (cy - y - crownStart) / Math.max(1, height - crownStart);
                double rr = Math.max(1.8, maxR * (1.0 - frac * 0.85) * 0.85);
                int ox = x + (int) Math.round(leanX * (cy - y) + Math.cos(a) * rr);
                int oz = z + (int) Math.round(leanZ * (cy - y) + Math.sin(a) * rr);
                // 3-block mini cluster: glowing lantern hanging under a ribboned leaf/accent pair
                bp.set(ox, cy, oz, accent[c % accent.length]);
                bp.set(ox, cy - 1, oz, Palette.HANGING_LANTERN);
            }
        }
    }

    // =====================================================================================
    // 2. Hollow Mountain & Forest Backdrop Ring (frames North/East/West horizon)
    // =====================================================================================

    private static void mountainBackdrop(Blueprint bp) {
        // Semicircular jagged alpine ring from angle -160 deg through North (-90 deg) to +20 deg,
        // leaving the South visit camera (+90 deg) completely open!
        int innerR = 76, outerR = 110;
        for (int dx = -outerR; dx <= outerR; dx++) {
            for (int dz = -outerR; dz <= outerR; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < innerR || d > outerR) continue;
                double a = Math.atan2(dz, dx); // North = -PI/2, South = +PI/2
                double southDist = Math.abs(wrapAngle(a - Math.PI / 2));
                // Keep a wide 95-degree opening to the South so visit view is unobstructed
                if (southDist < 0.82) continue;

                double arcFade = Math.min(1.0, (southDist - 0.82) / 0.55);
                double radialPos = (d - innerR) / (outerR - innerR); // 0..1
                double ridgeProfile = Math.sin(radialPos * Math.PI);
                if (ridgeProfile <= 0.05) continue;

                double peakNoise = 0.55 + 0.45 * n2(501, dx * 0.032, dz * 0.032);
                double crag = 0.25 * n2(502, dx * 0.09, dz * 0.09);
                int peakH = (int) Math.round((46.0 * peakNoise + 14.0 * crag) * ridgeProfile * arcFade);
                if (peakH < 2) continue;

                int topY = GROUND_Y - 2 + peakH;
                int baseY = GROUND_Y - 8;
                // Hollow shell: draw top 3 blocks + outer/inner cliff faces only so build stays super fast!
                int x = CX + dx, z = CZ + dz;
                int shellBottom = Math.max(baseY, topY - 4);
                // If near the rim of the mountain band, extend down to baseY so no gaps show from the side
                if (radialPos < 0.14 || radialPos > 0.86 || southDist < 0.96) shellBottom = baseY;

                for (int y = shellBottom; y <= topY; y++) {
                    BlockData b;
                    if (y >= topY - 1 && topY >= GROUND_Y + 24) {
                        b = SNOW;
                    } else if (y == topY && topY >= GROUND_Y + 12) {
                        b = n2(509, x * 0.15, z * 0.15) > -0.1 ? SNOW : CALCITE;
                    } else if (y >= GROUND_Y + 20) {
                        b = n2(510, x * 0.12, y * 0.18) > 0.1 ? CALCITE : ANDESITE;
                    } else if (y >= GROUND_Y + 6) {
                        b = n2(511, x * 0.14, y * 0.15) > 0.05 ? STONE : TUFF;
                    } else {
                        b = DEEPSLATE;
                    }
                    bp.set(x, y, z, b);
                }
            }
        }

        // Foothill forest pines along the inner mountain slope (r ~80..88)
        for (int k = 0; k < 22; k++) {
            double a = -Math.PI + 0.15 + k * (Math.PI * 1.15) / 21.0; // West -> North -> East
            double rr = 80.5 + (k % 3) * 3.0;
            int tx = (int) Math.round(Math.cos(a) * rr);
            int tz = (int) Math.round(Math.sin(a) * rr);
            int ty = findHighestY(bp, tx, tz, GROUND_Y - 2, GROUND_Y + 35);
            if (ty >= GROUND_Y) customPine(bp, tx, ty + 1, tz, 13 + (k % 5) * 3, 2400 + k, false);
        }

        // Dramatic frozen waterfall cascading down the North mountain peak (x = -4..4, z = -80..-94)
        for (int y = GROUND_Y - 4; y <= GROUND_Y + 38; y++) {
            double frac = (y - (GROUND_Y - 4.0)) / 42.0;
            int wz = -78 - (int) Math.round(frac * 14.0);
            int halfW = (y < GROUND_Y + 6) ? 4 : 3;
            for (int wx = -halfW; wx <= halfW; wx++) {
                boolean core = Math.abs(wx) <= halfW - 1;
                BlockData ice = core
                        ? ((y + wx) % 4 == 0 ? SEA_LANTERN : BLUE_ICE)
                        : PACKED_ICE;
                bp.set(CX + wx, y, CZ + wz, ice);
                if (core) bp.set(CX + wx, y, CZ + wz - 1, BLUE_ICE);
            }
        }
    }

    private static int findHighestY(Blueprint bp, int x, int z, int yMin, int yMax) {
        for (int y = yMax; y >= yMin; y--) {
            if (bp.solid(x, y, z)) return y;
        }
        return -999;
    }

    // =====================================================================================
    // 3. Ornate Sculpted Pedestal (relief, pilasters, coving, cornice, raised lettering!)
    // =====================================================================================

    private static void pedestal(Blueprint bp) {
        // Hollow architectural drum (outer 3-block shell) with deep structural sculpting:
        //   y 53-55: stepped dark-oak & polished-deepslate plinth (r 35.5 -> 33.5)
        //   y 56-59: concave stone/wood coving (r 33.5 -> 30.8) with 16 carved buttresses
        //   y 60-69: recessed crimson-nether/terracotta drum (r 30.8) framed by 16 proud pilasters (r 32.2)
        //   y 70-73: overhanging carved cornice (r 31.6 -> 34.0) with stair corbels & restrained gold trim
        //   y 74   : sculpted holly & frosted snow cradle supporting the glass dome
        int maxR = 37;
        for (int y = BASE_Y; y <= BASE_TOP; y++) {
            double rOut = pedestalRadius(y);
            double rIn = rOut - 3.2;
            for (int dx = -maxR; dx <= maxR; dx++) {
                for (int dz = -maxR; dz <= maxR; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d > rOut + 1.8 || d < rIn) continue;
                    double a = Math.atan2(dz, dx);
                    int x = CX + dx, z = CZ + dz;

                    // 16 architectural pilasters around the drum (skip South & North lettering windows!)
                    double deg = Math.toDegrees(a);
                    boolean inSouthText = Math.abs(wrapAngle(a - Math.PI / 2)) < 0.62;
                    boolean inNorthText = Math.abs(wrapAngle(a + Math.PI / 2)) < 0.62;
                    double pilPhase = Math.abs(Math.sin(8 * a));
                    boolean isPilaster = !inSouthText && !inNorthText && y >= 56 && y <= 71 && pilPhase > 0.94;

                    double effR = isPilaster ? rOut + 1.25 : rOut;
                    if (d > effR) continue;

                    BlockData b = pedestalBlock(y, d, effR, a, isPilaster, inSouthText || inNorthText);
                    bp.set(x, y, z, b);
                }
            }
        }

        // Carved stair mouldings & warm lanterns on the plinth and cornice
        for (int k = 0; k < 16; k++) {
            double a = k * Math.PI / 8 + Math.PI / 16;
            Dir outDir = Dir.toward(0, 0, (int) Math.round(Math.cos(a) * 10), (int) Math.round(Math.sin(a) * 10));
            // Plinth lantern piers
            int lx = (int) Math.round(Math.cos(a) * 34.5);
            int lz = (int) Math.round(Math.sin(a) * 34.5);
            bp.set(CX + lx, BASE_Y + 3, CZ + lz, POLISHED_DEEPSLATE);
            bp.set(CX + lx, BASE_Y + 4, CZ + lz, Palette.LANTERN);
            // Cornice bracket lanterns under the lip
            int cx = (int) Math.round(Math.cos(a) * 33.4);
            int cz = (int) Math.round(Math.sin(a) * 33.4);
            bp.set(CX + cx, 71, CZ + cz, Palette.HANGING_LANTERN);
            // Holly & snow collar accents on y = 74..75
            int hx = (int) Math.round(Math.cos(a) * 33.0);
            int hz = (int) Math.round(Math.sin(a) * 33.0);
            bp.set(CX + hx, BASE_TOP + 1, CZ + hz, Palette.SPRUCE_LEAVES);
            if (k % 2 == 0) bp.set(CX + hx, BASE_TOP + 2, CZ + hz, Palette.LANTERN);
            // Subtle stair corbel under cornice
            int bx = (int) Math.round(Math.cos(a) * 32.0);
            int bz = (int) Math.round(Math.sin(a) * 32.0);
            bp.set(CX + bx, 70, CZ + bz, Palette.stairs("dark_oak_stairs", outDir.opposite(), true));
        }

        // Raised sculpted lettering on South (+Z) and North (-Z) recessed drum faces!
        // Protrudes 1 block proud of the crimson drum in Smooth Quartz with restrained gold end-stars
        drawRaisedInscription(bp, Math.PI / 2, true);   // South (visit view!)
        drawRaisedInscription(bp, -Math.PI / 2, false); // North

        // Sculpted relief snowflakes on East (0) and West (PI) panels
        drawReliefSnowflake(bp, 0.0);
        drawReliefSnowflake(bp, Math.PI);
    }

    private static double pedestalRadius(int y) {
        if (y == 53) return 35.6;
        if (y == 54) return 34.8;
        if (y == 55) return 33.8;
        if (y == 56) return 32.6;
        if (y == 57) return 31.8;
        if (y == 58) return 31.2;
        if (y == 59) return 30.8;
        if (y <= 69) return 30.5;
        if (y == 70) return 31.6;
        if (y == 71) return 32.6;
        if (y == 72) return 33.6;
        if (y == 73) return 34.0;
        return 33.2; // y == 74 cradle lip
    }

    private static BlockData pedestalBlock(int y, double d, double effR, double a, boolean pilaster, boolean textPanel) {
        if (y <= 55) {
            if (y == 53) return POLISHED_DEEPSLATE;
            if (y == 54) return DEEPSLATE_BRICKS;
            return DARK_OAK_LOG;
        }
        if (y <= 59) {
            if (pilaster) return STRIPPED_DARK_OAK;
            return (y == 59) ? DARK_OAK_LOG : DARK_OAK_PLANKS;
        }
        if (y <= 69) {
            if (pilaster) {
                return (y == 60 || y == 69) ? CHISELED_QUARTZ : STRIPPED_DARK_OAK;
            }
            // Restrained thin gold fillet only on border rows y 60 & 69 (not solid gold bands!)
            if (y == 60 || y == 69) {
                int idx = (int) Math.floor((a + Math.PI) * 32 / Math.PI);
                return (idx % 4 == 0) ? GOLD : DARK_OAK_LOG;
            }
            if (y == 61 || y == 68) return RED_NETHER;
            return textPanel ? RED_NETHER : RED_TERR;
        }
        if (y <= 73) {
            if (y == 70) return DARK_OAK_PLANKS;
            if (y == 71) return STRIPPED_DARK_OAK;
            if (y == 72) {
                int idx = (int) Math.floor((a + Math.PI) * 32 / Math.PI);
                return (idx % 5 == 0) ? GOLD : POLISHED_DEEPSLATE;
            }
            return QUARTZ;
        }
        // y == 74 cradle lip: spruce holly & snow
        return (Math.floorMod((int) Math.round(a * 24), 3) == 0) ? Palette.SPRUCE_LEAVES : SNOW;
    }

    private static void drawRaisedInscription(Blueprint bp, double centerAngle, boolean southFace) {
        String topWord = "MERRY";
        String botWord = "CHRISTMAS";
        double drumR = 30.5;
        // Raised 1.15 blocks proud of the recessed crimson panel!
        drawRaisedLine(bp, topWord, centerAngle, drumR + 1.15, 67, southFace, 0.044);
        drawRaisedLine(bp, botWord, centerAngle, drumR + 1.15, 62, southFace, 0.038);
    }

    private static void drawRaisedLine(Blueprint bp, String word, double centerA, double r, int baseY,
                                       boolean southFace, double colStepRad) {
        // 3x5 bitmap font
        int totalCols = word.length() * 4 - 1;
        double startOffset = -totalCols / 2.0;
        for (int ci = 0; ci < word.length(); ci++) {
            String[] g = glyph3x5(word.charAt(ci));
            for (int row = 0; row < 5; row++) {
                int y = baseY + (4 - row);
                for (int col = 0; col < 3; col++) {
                    if (g[row].charAt(col) != '#') continue;
                    double cPos = startOffset + ci * 4 + col;
                    // On South (+Z), reading left-to-right means X increases -> angle DECREASES around +PI/2!
                    double a = southFace ? (centerA - cPos * colStepRad) : (centerA + cPos * colStepRad);
                    int x = CX + (int) Math.round(Math.cos(a) * r);
                    int z = CZ + (int) Math.round(Math.sin(a) * r);
                    bp.set(x, y, z, SMOOTH_QUARTZ);
                }
            }
        }
        // Restrained gold end-medallions flanking the inscription
        for (int sg : new int[]{-1, 1}) {
            double a = centerA + sg * ((totalCols / 2.0 + 2.5) * colStepRad);
            int x = CX + (int) Math.round(Math.cos(a) * r);
            int z = CZ + (int) Math.round(Math.sin(a) * r);
            bp.set(x, baseY + 2, z, GOLD);
        }
    }

    private static void drawReliefSnowflake(Blueprint bp, double centerA) {
        String[] pat = {
                "..#..",
                "#.#.#",
                ".###.",
                "#.#.#",
                "..#.."
        };
        double r = 31.6;
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 5; col++) {
                if (pat[row].charAt(col) != '#') continue;
                double a = centerA + (col - 2) * 0.048;
                int x = CX + (int) Math.round(Math.cos(a) * r);
                int z = CZ + (int) Math.round(Math.sin(a) * r);
                bp.set(x, 62 + (4 - row), z, (row == 2 && col == 2) ? SEA_LANTERN : SMOOTH_QUARTZ);
            }
        }
    }

    private static String[] glyph3x5(char ch) {
        return switch (ch) {
            case 'M' -> new String[]{"#.#", "###", "###", "#.#", "#.#"};
            case 'E' -> new String[]{"###", "#..", "##.", "#..", "###"};
            case 'R' -> new String[]{"##.", "#.#", "##.", "#.#", "#.#"};
            case 'Y' -> new String[]{"#.#", "#.#", ".#.", ".#.", ".#."};
            case 'C' -> new String[]{".##", "#..", "#..", "#..", ".##"};
            case 'H' -> new String[]{"#.#", "#.#", "###", "#.#", "#.#"};
            case 'I' -> new String[]{"###", ".#.", ".#.", ".#.", "###"};
            case 'S' -> new String[]{".##", "#..", ".#.", "..#", "##."};
            case 'T' -> new String[]{"###", ".#.", ".#.", ".#.", ".#."};
            case 'A' -> new String[]{".#.", "#.#", "###", "#.#", "#.#"};
            default -> new String[]{"...", "...", "...", "...", "..."};
        };
    }

    // =====================================================================================
    // 4. Grand South Welcome Gate (frames the pedestal & snow globe from the visit view)
    // =====================================================================================

    private static void welcomeGate(Blueprint bp) {
        // Two carved stone-and-timber gate pillars flanking the South avenue at z = 55, x = +-8
        int gz = 55;
        for (int sg : new int[]{-1, 1}) {
            int px = sg * 8;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                    bp.set(px + dx, GROUND_Y + 1, gz + dz, POLISHED_DEEPSLATE);
                    bp.set(px + dx, GROUND_Y + 2, gz + dz, corner ? DEEPSLATE_BRICKS : TUFF_BRICKS);
                }
            }
            for (int dy = 3; dy <= 11; dy++) {
                bp.set(px, GROUND_Y + dy, gz, DARK_OAK_LOG);
                bp.set(px - sg, GROUND_Y + dy, gz, (dy <= 8) ? Palette.of("spruce_fence") : DARK_OAK_PLANKS);
                if (dy == 3 || dy == 10) {
                    bp.set(px, GROUND_Y + dy, gz - 1, Palette.of("deepslate_brick_wall"));
                    bp.set(px, GROUND_Y + dy, gz + 1, Palette.of("deepslate_brick_wall"));
                }
            }
            // Pillar cap & glowing lantern finial
            bp.set(px, GROUND_Y + 12, gz, QUARTZ);
            bp.set(px, GROUND_Y + 13, gz, Palette.LANTERN);
            bp.set(px - sg, GROUND_Y + 8, gz, Palette.HANGING_LANTERN);
        }
        // Timber archway lintel high above (y 64..66) so it frames, never blocks, the pedestal lettering
        for (int x = -8; x <= 8; x++) {
            int archLift = (int) Math.round(2.4 * Math.cos(x / 8.0 * Math.PI / 2));
            int ay = GROUND_Y + 11 + archLift;
            bp.set(x, ay, gz, DARK_OAK_PLANKS);
            bp.set(x, ay + 1, gz, Palette.SPRUCE_LEAVES);
            bp.set(x, ay + 2, gz, Palette.snowLayer(3));
            if (Math.abs(x) == 4 || x == 0) bp.set(x, ay - 1, gz, Palette.HANGING_LANTERN);
        }
    }

    // =====================================================================================
    // 5. Glass Globe (frosted base gradient, clear eye level, frosted crown)
    // =====================================================================================

    private static void glassGlobe(Blueprint bp) {
        BlockData clear = Palette.GLASS;
        BlockData whiteGlass = Palette.of(Material.WHITE_STAINED_GLASS);
        BlockData iceGlass = Palette.of(Material.LIGHT_BLUE_STAINED_GLASS);
        int ir = (int) Math.ceil(R) + 1;
        for (int y = VILLAGE_Y; y <= CY + ir; y++) {
            double h = y - CY;
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    double d = Math.sqrt(dx * dx + h * h + dz * dz);
                    if (d < R - 0.55 || d > R + 0.45) continue;
                    int x = CX + dx, z = CZ + dz;
                    BlockData g;
                    if (y <= 88) {
                        // Smooth frosted-glass base gradient (y 75..88) using clustered noise (no speckle!)
                        double frac = (double) (88 - y) / 13.0; // 1.0 at y=75 -> 0.0 at y=88
                        double n = 0.5 + 0.5 * n2(611, x * 0.14 + y * 0.08, z * 0.14 - y * 0.06);
                        double frost = frac * 0.85 + n * 0.35;
                        if (frost > 0.78) g = whiteGlass;
                        else if (frost > 0.62) g = iceGlass;
                        else g = clear;
                    } else if (y >= 136) {
                        // Delicate frosted snow crown at dome apex (y 136..144)
                        double frac = (double) (y - 136) / 8.0;
                        double n = 0.5 + 0.5 * n2(612, x * 0.16, z * 0.16);
                        g = (frac + n * 0.35 > 0.75) ? whiteGlass : (frac + n * 0.35 > 0.58) ? iceGlass : clear;
                    } else {
                        // Crystal-clear eye level (y 89..135) — unobstructed view of floors, village & mountains!
                        g = clear;
                    }
                    bp.set(x, y, z, g);
                }
            }
        }

        // Ornate brass/dark-oak snow-globe crown finial & 8 lower/upper structural ribs (eye level stays clear!)
        int apexY = CY + (int) Math.round(R);
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0;
            // Lower cradle ribs (y 74..85) & upper crown ribs (y 134..apexY)
            for (int y = 74; y <= apexY; y++) {
                if (y > 85 && y < 134) continue;
                double h = y - CY;
                double r2 = (R + 0.5) * (R + 0.5) - h * h;
                if (r2 <= 0) continue;
                double rr = Math.sqrt(r2);
                int rx = CX + (int) Math.round(Math.cos(a) * rr);
                int rz = CZ + (int) Math.round(Math.sin(a) * rr);
                bp.set(rx, y, rz, (y % 3 == 0) ? GOLD : POLISHED_DEEPSLATE);
            }
        }
        // Crown cupola & glowing star finial on top of the snow globe (y = apexY..apexY+11)
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= 3.2) bp.set(CX + dx, apexY + 1, CZ + dz, (d > 2.1) ? GOLD : POLISHED_DEEPSLATE);
                if (d <= 2.2) bp.set(CX + dx, apexY + 2, CZ + dz, (d > 1.2) ? QUARTZ : GOLD);
            }
        }
        for (int dy = 3; dy <= 10; dy++) bp.set(CX, apexY + dy, CZ, (dy >= 7) ? GOLD : QUARTZ);
        for (Dir d : Dir.values()) {
            bp.set(CX + d.dx, apexY + 8, CZ + d.dz, GOLD);
            bp.set(CX + d.dx * 2, apexY + 8, CZ + d.dz * 2, GOLD);
        }
        bp.set(CX, apexY + 8, CZ, OCHRE_FROGLIGHT);
        bp.set(CX, apexY + 11, CZ, OCHRE_FROGLIGHT);
    }

    // =====================================================================================
    // 6. Detailed, Visible Miniature Alpine Village (y 75..87, strictly below perch-free band!)
    // =====================================================================================

    private static void village(Blueprint bp) {
        int y0 = VILLAGE_Y; // 75
        int rMax = (int) Math.floor(innerRadius(y0)); // ~27
        // 6a. Contoured snowy floor + frozen brook + cobbled town square
        for (int dx = -rMax; dx <= rMax; dx++) {
            for (int dz = -rMax; dz <= rMax; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > rMax) continue;
                int x = CX + dx, z = CZ + dz;
                // Winding frozen brook running NW -> SE through the south-west quadrant
                double brookZ = 4.0 + Math.sin(dx * 0.18) * 3.5;
                boolean inBrook = Math.abs(dz - brookZ) < 2.2 && d < rMax - 2.5;
                boolean inSquare = d <= 7.0;
                boolean inRingPath = d >= 11.5 && d <= 14.0 && !inBrook;

                if (inBrook) {
                    bp.set(x, y0, z, Math.abs(dz - brookZ) < 1.1 ? BLUE_ICE : PACKED_ICE);
                    bp.set(x, y0 - 1, z, DEEPSLATE_TILES);
                } else if (inSquare || inRingPath) {
                    bp.set(x, y0, z, n2(701, x * 0.35, z * 0.35) > 0.2 ? TUFF_BRICKS : ANDESITE);
                } else {
                    bp.set(x, y0, z, SNOW);
                    // Soft snow banks hugging the frosted glass rim (staying <= y 77 so village is visible!)
                    if (d > rMax - 3.2) {
                        bp.set(x, y0 + 1, z, SNOW);
                        if (d > rMax - 1.4) bp.set(x, y0 + 2, z, Palette.snowLayer(5));
                    }
                }
            }
        }

        // 6b. Arched miniature stone footbridge over the brook at x = -1..2
        for (int dz = 1; dz <= 7; dz++) {
            int arch = (dz == 4) ? 2 : (dz == 3 || dz == 5) ? 1 : 0;
            for (int dx = -1; dx <= 1; dx++) {
                bp.set(CX + dx, y0 + arch, CZ + dz, TUFF_BRICKS);
                if (Math.abs(dx) == 1 && (dz == 2 || dz == 4 || dz == 6)) {
                    bp.set(CX + dx, y0 + arch + 1, CZ + dz, Palette.of("cobblestone_wall"));
                }
            }
        }

        // 6c. Miniature centerpiece spruce tree in the town square (y 76..86, well below y 89!)
        customPine(bp, CX, y0 + 1, CZ - 2, 10, 710, false);
        bp.set(CX, y0 + 12, CZ - 2, GOLD);
        Decor.presentsAround(bp, CX, y0 + 1, CZ - 2, 3.2, 5, 711);

        // 6d. Miniature Clock-Chapel landmark on the North side (z = -16, y 76..87)
        miniChapel(bp, CX, y0 + 1, CZ - 16);

        // 6e. 7 varied warm-lit alpine miniature houses around the outer village ring (all <= y 85!)
        int[][] houses = {
                {-15, -10, 0}, {15, -10, 1}, {-18, 2, 2}, {17, 1, 3},
                {-13, 15, 4}, {13, 15, 5}, {0, 18, 6}
        };
        for (int[] h : houses) {
            miniHouse(bp, CX + h[0], y0 + 1, CZ + h[1], h[2]);
        }

        // 6f. Festive market stalls, snowmen & miniature Santa's Sleigh in the square!
        miniMarketStall(bp, CX - 9, y0 + 1, CZ - 8, Material.RED_WOOL);
        miniMarketStall(bp, CX + 9, y0 + 1, CZ - 8, Material.GREEN_WOOL);
        miniSnowman(bp, CX - 7, y0 + 1, CZ + 9, Dir.EAST);
        miniSnowman(bp, CX + 8, y0 + 1, CZ + 9, Dir.WEST);
        // Miniature Santa's Sleigh parked at (+6, y0+1, +1..+4)
        for (int dz = 0; dz <= 3; dz++) {
            bp.set(CX + 5, y0 + 1, CZ + dz, GOLD);
            bp.set(CX + 7, y0 + 1, CZ + dz, GOLD);
            bp.set(CX + 6, y0 + 2, CZ + dz, (dz == 3) ? Palette.of(Material.RED_WOOL) : RED_CONC);
        }
        bp.set(CX + 6, y0 + 3, CZ + 2, GOLD);
        bp.set(CX + 6, y0 + 3, CZ + 3, RED_CONC);
        bp.set(CX + 6, y0 + 2, CZ - 2, DARK_OAK_PLANKS); // tiny reindeer ahead of sleigh
        bp.set(CX + 6, y0 + 3, CZ - 2, Palette.of("spruce_fence"));

        // 6g. Ring of warm village street lanterns + invisible ambient light at y 86 (strictly < 89!)
        for (int k = 0; k < 14; k++) {
            double a = k * Math.PI * 2 / 14 + 0.18;
            int lx = CX + (int) Math.round(Math.cos(a) * 11.0);
            int lz = CZ + (int) Math.round(Math.sin(a) * 11.0);
            if (!bp.has(lx, y0 + 1, lz)) {
                bp.set(lx, y0 + 1, lz, Palette.of("spruce_fence"));
                bp.set(lx, y0 + 2, lz, Palette.of("spruce_fence"));
                bp.set(lx, y0 + 3, lz, Palette.LANTERN);
            }
        }
        for (int dx = -20; dx <= 20; dx += 5) {
            for (int dz = -20; dz <= 20; dz += 5) {
                if (Math.hypot(dx, dz) <= 22 && !bp.has(CX + dx, y0 + 10, CZ + dz)) {
                    bp.set(CX + dx, y0 + 10, CZ + dz, Palette.light(13));
                }
            }
        }
    }

    private static void miniChapel(Blueprint bp, int x, int y, int z) {
        // 5x5 warm stone chapel + copper steeple reaching y + 11 (y = 87 max)
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                for (int dy = 0; dy <= 4; dy++) {
                    if (!edge) continue;
                    if (corner) bp.set(x + dx, y + dy, z + dz, DARK_OAK_LOG);
                    else if ((dy == 1 || dy == 2) && (dx == 0 || dz == 0)) bp.set(x + dx, y + dy, z + dz, OCHRE_FROGLIGHT);
                    else bp.set(x + dx, y + dy, z + dz, CALCITE);
                }
            }
        }
        // Stepped steeple (dy 5..11 -> max y = 76 + 11 = 87, strictly below perch-free band!)
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                bp.set(x + dx, y + 5, z + dz, OXIDIZED_COPPER);
                bp.set(x + dx, y + 6, z + dz, (dx == 0 && dz == 0) ? OCHRE_FROGLIGHT : COPPER);
            }
        bp.set(x, y + 7, z, OXIDIZED_COPPER);
        bp.set(x, y + 8, z, OXIDIZED_COPPER);
        bp.set(x, y + 9, z, Palette.of("lightning_rod"));
        bp.set(x, y + 10, z, GOLD);
    }

    private static void miniHouse(Blueprint bp, int x, int y, int z, int variant) {
        BlockData wall = switch (variant % 3) {
            case 0 -> SPRUCE_PLANKS;
            case 1 -> PALE_OAK;
            default -> Palette.of(Material.BRICKS);
        };
        BlockData roof = (variant % 2 == 0) ? Palette.of(Material.DEEPSLATE_TILE_STAIRS) : Palette.of(Material.SPRUCE_STAIRS);
        int w = (variant % 2 == 0) ? 2 : 3;
        int d = 2;
        int h = 3 + (variant % 2);
        for (int dx = -w; dx <= w; dx++) {
            for (int dz = -d; dz <= d; dz++) {
                boolean edge = Math.abs(dx) == w || Math.abs(dz) == d;
                boolean corner = Math.abs(dx) == w && Math.abs(dz) == d;
                if (!edge) continue;
                for (int dy = 0; dy < h; dy++) {
                    if (corner) bp.set(x + dx, y + dy, z + dz, DARK_OAK_LOG);
                    else if (dy == 1 && (dx == 0 || dz == 0)) bp.set(x + dx, y + dy, z + dz, OCHRE_FROGLIGHT);
                    else bp.set(x + dx, y + dy, z + dz, wall);
                }
            }
        }
        // Gabled snow-capped roof
        String stairMat = (variant % 2 == 0) ? "deepslate_tile_stairs" : "spruce_stairs";
        for (int r = 0; r <= d; r++) {
            int ry = y + h + r;
            int span = d - r;
            for (int dx = -w; dx <= w; dx++) {
                if (span == 0) {
                    bp.set(x + dx, ry, z, SNOW);
                } else {
                    bp.set(x + dx, ry, z - span, Palette.stairs(stairMat, Dir.SOUTH, false));
                    bp.set(x + dx, ry, z + span, Palette.stairs(stairMat, Dir.NORTH, false));
                    bp.set(x + dx, ry + 1, z - span, Palette.snowLayer(2));
                    bp.set(x + dx, ry + 1, z + span, Palette.snowLayer(2));
                }
            }
        }
        // Tiny chimney
        bp.set(x + w - 1, y + h + 2, z - 1, DEEPSLATE_BRICKS);
        bp.set(x + w - 1, y + h + 3, z - 1, Palette.of("cobblestone_wall"));
    }

    private static void miniMarketStall(Blueprint bp, int x, int y, int z, Material awning) {
        for (int dx = -1; dx <= 1; dx++) {
            bp.set(x + dx, y, z, SPRUCE_PLANKS);
            bp.set(x + dx, y + 2, z, Palette.of(awning));
            bp.set(x + dx, y + 2, z + 1, (dx == 0) ? Palette.of(Material.WHITE_WOOL) : Palette.of(awning));
        }
        bp.set(x - 1, y + 1, z, Palette.of("spruce_fence"));
        bp.set(x + 1, y + 1, z, Palette.of("spruce_fence"));
        bp.set(x, y + 1, z, Palette.LANTERN);
    }

    private static void miniSnowman(Blueprint bp, int x, int y, int z, Dir face) {
        bp.set(x, y, z, SNOW);
        bp.set(x, y + 1, z, SNOW);
        bp.set(x, y + 2, z, Palette.of("carved_pumpkin[facing=" + face.id() + "]"));
    }

    // =====================================================================================
    // 7. Lobby Balcony & South Winter Arrival Gateway (BALCONY_Y = 126)
    // =====================================================================================

    private static void balconyAndArrivalGateway(Blueprint bp) {
        int y = BALCONY_Y;
        int ir = (int) Math.ceil(innerRadius(y)); // ~33
        // 7a. Ring deck (BALCONY_INNER = 25.0 out to inner glass)
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < BALCONY_INNER || d > innerRadius(y)) continue;
                int x = CX + dx, z = CZ + dz;
                BlockData top;
                if (d < BALCONY_INNER + 1.2) {
                    int idx = (int) Math.floor((Math.atan2(dz, dx) + Math.PI) * 24 / Math.PI);
                    top = (idx % 6 == 0) ? SEA_LANTERN : QUARTZ;
                } else {
                    int band = (int) Math.floor(d - BALCONY_INNER);
                    top = (band % 3 == 0) ? DARK_OAK_PLANKS
                            : (Shapes.rand01(81, x, y, z) < 0.15 ? STRIPPED_SPRUCE : SPRUCE_PLANKS);
                }
                bp.set(x, y, z, top);
                // Clean solid underside at y - 1 (125, above the perch-free play band y 89..124!)
                bp.set(x, y - 1, z, d < BALCONY_INNER + 1.2 ? POLISHED_DEEPSLATE : DARK_OAK_PLANKS);
            }
        }

        // Red/crimson carpet promenade ring
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.hypot(dx, dz);
                if (d >= 27.6 && d < 29.2 && d <= innerRadius(y + 1) - 0.5) {
                    bp.set(CX + dx, y + 1, CZ + dz, Palette.of(Material.RED_CARPET));
                }
            }
        }

        // 7b. Connected glass-pane railing along inner edge (Connect.finish sets all pane connections!)
        Set<Long> rail = ring4(BALCONY_INNER + 0.2, BALCONY_INNER + 1.2);
        Set<Long> posts = new HashSet<>();
        for (int k = 0; k < 20; k++) {
            double a = k * Math.PI / 10 + Math.PI / 20;
            long pk = key((int) Math.round(Math.cos(a) * (BALCONY_INNER + 0.7)),
                    (int) Math.round(Math.sin(a) * (BALCONY_INNER + 0.7)));
            if (rail.contains(pk)) posts.add(pk);
        }
        BlockData pane = Palette.of(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        BlockData pillar = Palette.of("quartz_pillar[axis=y]");
        for (long k : rail) {
            int dx = (int) (k >> 32), dz = (int) k;
            boolean post = posts.contains(k);
            bp.set(CX + dx, y + 1, CZ + dz, post ? pillar : pane);
            bp.set(CX + dx, y + 2, CZ + dz, post ? pillar : pane);
            if (post) bp.set(CX + dx, y + 3, CZ + dz, Palette.LANTERN);
        }

        // 7c. South Winter Arrival Gateway framing the lobby spawn at (0, 127, 27.5..31.5)
        for (int sg : new int[]{-1, 1}) {
            int px = CX + sg * 4;
            int pz = CZ + 30;
            for (int dy = 1; dy <= 5; dy++) {
                bp.set(px, y + dy, pz, DARK_OAK_LOG);
                bp.set(px, y + dy, pz - 1, (dy <= 4) ? Palette.of("spruce_fence") : DARK_OAK_PLANKS);
            }
            bp.set(px, y + 1, pz - 1, POLISHED_DEEPSLATE);
            bp.set(px, y + 4, pz - 2, Palette.HANGING_LANTERN);
        }
        for (int dx = -4; dx <= 4; dx++) {
            int lift = (int) Math.round(1.6 * Math.cos(dx / 4.0 * Math.PI / 2));
            int ay = y + 5 + lift;
            bp.set(CX + dx, ay, CZ + 30, DARK_OAK_PLANKS);
            bp.set(CX + dx, ay + 1, CZ + 30, Palette.SPRUCE_LEAVES);
            if (Math.abs(dx) <= 2) bp.set(CX + dx, ay + 2, CZ + 30, Palette.snowLayer(3));
        }
        bp.set(CX, y + 5, CZ + 29, Palette.HANGING_LANTERN);

        // 7d. Balcony furnishings: cozy lamps, benches, and small snow pines (leaving south spawn open!)
        for (int k = 0; k < 10; k++) {
            double a = k * Math.PI / 5;
            if (Math.abs(wrapAngle(a - Math.PI / 2)) < 0.35) continue; // keep South arrival gateway clear
            int lx = CX + (int) Math.round(Math.cos(a) * 30.0);
            int lz = CZ + (int) Math.round(Math.sin(a) * 30.0);
            if (!inside(lx, y + 4, lz)) continue;
            Decor.lampPost(bp, lx, y + 1, lz, 4);
            Dir face = Dir.toward(lx, lz, CX, CZ);
            Dir side = face.right();
            for (int sg : new int[]{-2, 2}) {
                int bx = lx + side.dx * sg, bz = lz + side.dz * sg;
                if (Math.hypot(bx, bz) > BALCONY_INNER + 2.5 && inside(bx, y + 1, bz)) {
                    bp.set(bx, y + 1, bz, Palette.stairs("spruce_stairs", face.opposite(), false));
                }
            }
        }

        // Balcony deck ambient lights
        for (int dx = -30; dx <= 30; dx += 6) {
            for (int dz = -30; dz <= 30; dz += 6) {
                double d = Math.hypot(dx, dz);
                if (d > BALCONY_INNER + 2 && inside(dx, y + 3, dz) && !bp.has(CX + dx, y + 3, CZ + dz)) {
                    bp.set(CX + dx, y + 3, CZ + dz, Palette.light(13));
                }
            }
        }
    }

    /** 4-connected ring of cells between two radii. */
    private static Set<Long> ring4(double rIn, double rOut) {
        Set<Long> s = new HashSet<>();
        int ir = (int) Math.ceil(rOut) + 1;
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.hypot(dx, dz);
                if (d >= rIn && d < rOut) s.add(key(dx, dz));
            }
        }
        List<Long> add = new ArrayList<>();
        for (long k : s) {
            int dx = (int) (k >> 32), dz = (int) k;
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    if (!s.contains(key(dx + sx, dz + sz))) continue;
                    if (s.contains(key(dx + sx, dz)) || s.contains(key(dx, dz + sz))) continue;
                    double d1 = Math.hypot(dx + sx, dz), d2 = Math.hypot(dx, dz + sz);
                    add.add(d1 >= d2 ? key(dx + sx, dz) : key(dx, dz + sz));
                }
            }
        }
        s.addAll(add);
        return s;
    }

    // =====================================================================================
    // 8. Chandelier & Under-Floor Lighting
    // =====================================================================================

    private static void chandelier(Blueprint bp) {
        int topY = CY + (int) Math.floor(R - 1);
        String[] star = {
                "....X....",
                "...XOX...",
                "XXXXOXXXX",
                ".XXOOOXX.",
                "..XXOXX..",
                ".XXX.XXX.",
                ".XX...XX.",
                "XX.....XX"
        };
        int starBottom = 131;
        Decor.star(bp, CX, starBottom, CZ, star);
        for (int y = starBottom + star.length + 1; y <= topY; y++) bp.set(CX, y, CZ, Palette.CHAIN);

        Material[] cols = {
                Material.RED_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS, Material.LIME_STAINED_GLASS,
                Material.ORANGE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS
        };
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + 0.45;
            int bx = CX + (int) Math.round(Math.cos(a) * 11.5);
            int bz = CZ + (int) Math.round(Math.sin(a) * 11.5);
            int cy = 135 + (k % 2);
            int hook = Decor.ornamentBall(bp, bx, cy, bz, 1.9, cols[k]);
            for (int y = hook + 1; y <= topY; y++) {
                if (!inside(bx, y, bz)) break;
                bp.set(bx, y, bz, Palette.CHAIN);
            }
        }

        // 8 sweeping festive evergreen & fairy-light garlands draped high overhead (y 131..141, strictly above balcony!)
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0;
            for (int step = 0; step <= 16; step++) {
                double t = step / 16.0;
                double r = 4.0 + t * 22.0;
                int gx = CX + (int) Math.round(Math.cos(a) * r);
                int gz = CZ + (int) Math.round(Math.sin(a) * r);
                int gy = (int) Math.round(139.0 - t * 6.5 - Math.sin(t * Math.PI) * 2.2);
                if (gy < BALCONY_Y + 4 || !inside(gx, gy, gz)) continue;
                bp.set(gx, gy, gz, (step % 4 == 0) ? OCHRE_FROGLIGHT : Palette.SPRUCE_LEAVES);
                if (step % 5 == 2 && gy - 1 >= BALCONY_Y + 4 && inside(gx, gy - 1, gz)) {
                    bp.set(gx, gy - 1, gz, Palette.HANGING_LANTERN);
                }
            }
        }
    }

    private static void underFloorLights(Blueprint bp) {
        for (int y : FLOOR_Y) {
            int ly = y - 4;
            for (int dx = -22; dx <= 22; dx += 7) {
                for (int dz = -22; dz <= 22; dz += 7) {
                    if (Math.hypot(dx, dz) > 23 || !inside(dx, ly, dz) || bp.has(CX + dx, ly, CZ + dz)) continue;
                    bp.set(CX + dx, ly, CZ + dz, Palette.light(15));
                }
            }
        }
    }
}
