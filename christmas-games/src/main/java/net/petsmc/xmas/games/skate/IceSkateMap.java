package net.petsmc.xmas.games.skate;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Connect;
import net.petsmc.xmas.build.Decor;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Shapes;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * "North Pole Ice Drift" — solo Christmas Ice Skating &amp; Blue-Ice Boat Drift Circuit!
 * <p>
 * Pure off-thread procedural build: a smooth, wide (~13-15 block), flat ({@code TRACK_Y = 64})
 * closed-loop Blue-Ice alpine Grand Prix track (~480 blocks per lap) wrapped around a monumental
 * North Pole Winter Village &amp; Frozen Crystal Plaza:
 * <ul>
 *   <li><b>Start / Finish</b>: Grand North Pole Skating Pavilion &amp; Checkered Gantry (South-Central);</li>
 *   <li><b>Sector 1</b>: Gingerbread Village Boulevard with glowing frosting cottages &amp; gift stacks (East);</li>
 *   <li><b>Sector 2</b>: Starlight Pine Sweep overlooking the colossal 38-block Center Christmas Tree (North);</li>
 *   <li><b>Sector 3</b>: Vaulted Glacial Crystal Ice Cavern Tunnel with glowing sea-lantern ribs &amp; icicles (West);</li>
 *   <li><b>Sector 4</b>: Red-Timber Covered Alpine Bridge spanning a frozen waterfall chasm (South-West);</li>
 *   <li><b>Sector 5</b>: Peppermint Candy-Cane Chicane leading back under the finish gantry (South);</li>
 *   <li><b>Sky &amp; Horizon</b>: Sweeping alpine peaks, 30+ organic snow pines, and glowing Aurora Borealis ribbons!</li>
 * </ul>
 */
final class IceSkateMap {

    private IceSkateMap() {
    }

    /** Flat track surface Y (boats glide effortlessly on flat blue ice with zero step snags). */
    static final int TRACK_Y = 64;
    /** Half-width of the drivable ice surface (13 blocks wide on straights, 15 in bends). */
    static final double TRACK_HALF = 6.5;
    /** Number of ordered checkpoints around the loop (index 0 = Start/Finish). */
    static final int CHECKPOINTS = 6;

    /** Spline sample point along the closed track centerline. */
    record TrackPoint(double x, double z, double tx, double tz, double dist, double halfW) {
        /** Outward/right normal perpendicular to tangent (tx, tz). */
        double nx() { return -tz; }
        double nz() { return tx; }
        /** Bukkit yaw facing along tangent (tx, tz). */
        float yaw() { return (float) Math.toDegrees(Math.atan2(-tx, tz)); }
    }

    /** Ordered checkpoint gate along the circuit. */
    record Checkpoint(int index, String nameKey, double x, double z, double tx, double tz, double halfW) {
        float yaw() { return (float) Math.toDegrees(Math.atan2(-tx, tz)); }
        Location spawn(World w) {
            return new Location(w, x, TRACK_Y + 1.0, z, yaw(), 4f);
        }
        /** True when player at (px, pz) is crossing inside this checkpoint's gate plane. */
        boolean contains(double px, double pz) {
            double dx = px - x, dz = pz - z;
            double along = dx * tx + dz * tz;
            double across = Math.abs(dx * (-tz) + dz * tx);
            return Math.abs(along) <= 5.5 && across <= halfW + 2.5;
        }
    }

    private static final double[][] WAYPOINTS = {
            {  0,  62}, // 0: Start/Finish Pavilion (heading East +X)
            { 42,  60}, // 1: Fast straightaway
            { 72,  44}, // 2: SE Gingerbread bend
            { 78,   8}, // 3: CP1 — Gingerbread Village Boulevard (heading North)
            { 64, -26}, // 4: NE alpine sweep
            { 40, -48}, // 5: North approach
            {  6, -64}, // 6: CP2 — Starlight North Hairpin (heading West)
            {-30, -56}, // 7: Mountain cavern approach
            {-62, -40}, // 8: Entering Crystal Ice Cavern
            {-76,  -8}, // 9: CP3 — Crystal Ice Cavern Tunnel (heading South)
            {-66,  24}, // 10: Exiting Cavern
            {-44,  36}, // 11: Chicane into Gorge
            {-54,  62}, // 12: CP4 — Covered Bridge over Frozen Gorge
            {-34,  74}, // 13: SW Peppermint Hairpin
            {-16,  66}, // 14: CP5 — Peppermint Candy-Cane Final Chicane
    };

    private static List<TrackPoint> cachedCurve;
    private static List<Checkpoint> cachedCheckpoints;

    static synchronized List<TrackPoint> curve() {
        if (cachedCurve != null) return cachedCurve;
        int n = WAYPOINTS.length;
        int stepsPerSeg = 28;
        List<double[]> raw = new ArrayList<>(n * stepsPerSeg);
        for (int i = 0; i < n; i++) {
            double[] p0 = WAYPOINTS[(i - 1 + n) % n];
            double[] p1 = WAYPOINTS[i];
            double[] p2 = WAYPOINTS[(i + 1) % n];
            double[] p3 = WAYPOINTS[(i + 2) % n];
            for (int s = 0; s < stepsPerSeg; s++) {
                double t = s / (double) stepsPerSeg;
                double[] pt = catmullRom(p0, p1, p2, p3, t);
                raw.add(pt);
            }
        }
        int total = raw.size();
        List<TrackPoint> out = new ArrayList<>(total);
        double dist = 0;
        for (int i = 0; i < total; i++) {
            double[] prev = raw.get((i - 1 + total) % total);
            double[] cur = raw.get(i);
            double[] next = raw.get((i + 1) % total);
            if (i > 0) dist += Math.hypot(cur[0] - prev[0], cur[1] - prev[1]);
            double tx = next[0] - prev[0], tz = next[1] - prev[1];
            double len = Math.hypot(tx, tz);
            if (len < 1e-6) { tx = 1; tz = 0; } else { tx /= len; tz /= len; }
            // Slightly widen hairpin turns for ultra-satisfying wide sideways drifts!
            double dtx = (next[0] - cur[0]) - (cur[0] - prev[0]);
            double dtz = (next[1] - cur[1]) - (cur[1] - prev[1]);
            double curv = Math.hypot(dtx, dtz);
            double halfW = Math.min(7.8, TRACK_HALF + curv * 1.4);
            out.add(new TrackPoint(cur[0], cur[1], tx, tz, dist, halfW));
        }
        cachedCurve = List.copyOf(out);
        return cachedCurve;
    }

    static synchronized List<Checkpoint> checkpoints() {
        if (cachedCheckpoints != null) return cachedCheckpoints;
        List<TrackPoint> pts = curve();
        // Map the 6 checkpoints directly to clean landmark waypoints (0, 3, 6, 9, 12, 14)
        int[] wpIdx = {0, 3, 6, 9, 12, 14};
        String[] keys = {"start", "village", "tree", "cavern", "bridge", "peppermint"};
        int stepsPerSeg = 28;
        List<Checkpoint> cps = new ArrayList<>(CHECKPOINTS);
        for (int i = 0; i < CHECKPOINTS; i++) {
            TrackPoint tp = pts.get(wpIdx[i] * stepsPerSeg);
            cps.add(new Checkpoint(i, keys[i], tp.x, tp.z, tp.tx, tp.tz, tp.halfW));
        }
        cachedCheckpoints = List.copyOf(cps);
        return cachedCheckpoints;
    }

    static Location startLocation(World w) {
        Checkpoint start = checkpoints().get(0);
        // Spawn slightly behind start/finish checkered line facing forward (+tangent)
        return new Location(w, start.x - start.tx * 4.0, TRACK_Y + 1.0, start.z - start.tz * 4.0, start.yaw(), 4f);
    }

    static Location visitLocation(World w) {
        return new Location(w, 4.5, 118.0, 112.5, 180f, 26f);
    }

    private static double[] catmullRom(double[] p0, double[] p1, double[] p2, double[] p3, double t) {
        double t2 = t * t, t3 = t2 * t;
        double x = 0.5 * ((2 * p1[0]) + (-p0[0] + p2[0]) * t
                + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2
                + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3);
        double z = 0.5 * ((2 * p1[1]) + (-p0[1] + p2[1]) * t
                + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2
                + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3);
        return new double[]{x, z};
    }

    // ---- blocks
    private static final BlockData SNOW = Palette.SNOW_BLOCK;
    private static final BlockData CALCITE = Palette.of(Material.CALCITE);
    private static final BlockData QUARTZ = Palette.of(Material.SMOOTH_QUARTZ);
    private static final BlockData BLUE_ICE = Palette.BLUE_ICE;
    private static final BlockData PACKED_ICE = Palette.PACKED_ICE;
    private static final BlockData SEA_LANTERN = Palette.SEA_LANTERN;
    private static final BlockData OCHRE = Palette.of(Material.OCHRE_FROGLIGHT);
    private static final BlockData PEARL = Palette.of(Material.PEARLESCENT_FROGLIGHT);
    private static final BlockData RED = Palette.of(Material.RED_CONCRETE);
    private static final BlockData WHITE = Palette.of(Material.WHITE_CONCRETE);
    private static final BlockData GREEN = Palette.of(Material.GREEN_CONCRETE);
    private static final BlockData GOLD = Palette.GOLD;
    private static final BlockData DARK_OAK_LOG = Palette.axis("dark_oak_log", 'y');
    private static final BlockData DARK_OAK_PLANKS = Palette.DARK_OAK_PLANKS;
    private static final BlockData SPRUCE_LOG = Palette.axis("spruce_log", 'y');
    private static final BlockData SPRUCE_PLANKS = Palette.SPRUCE_PLANKS;
    private static final BlockData STONE = Palette.of(Material.STONE);
    private static final BlockData ANDESITE = Palette.of(Material.ANDESITE);
    private static final BlockData TUFF = Palette.of(Material.TUFF);
    private static final BlockData TUFF_BRICKS = Palette.of(Material.TUFF_BRICKS);
    private static final BlockData DEEPSLATE = Palette.of(Material.DEEPSLATE);
    private static final BlockData DEEPSLATE_BRICKS = Palette.of(Material.DEEPSLATE_BRICKS);
    private static final BlockData DEEPSLATE_TILES = Palette.of(Material.DEEPSLATE_TILES);
    private static final BlockData MUD_BRICKS = Palette.of(Material.MUD_BRICKS);
    private static final BlockData BROWN_TERR = Palette.of(Material.BROWN_TERRACOTTA);
    private static final BlockData BLACK = Palette.of(Material.BLACK_CONCRETE);

    // =====================================================================================
    // Full Blueprint Build
    // =====================================================================================

    static Blueprint build() {
        Blueprint bp = new Blueprint(480_000);
        List<TrackPoint> curve = curve();
        List<Checkpoint> cps = checkpoints();

        // Precompute distance-to-track grid over [-118..118] x [-108..112] for super fast terrain & scenery!
        int minX = -118, maxX = 118, minZ = -108, maxZ = 112;
        int gw = maxX - minX + 1, gd = maxZ - minZ + 1;
        float[][] trackDist = new float[gw][gd];
        int[][] nearestIdx = new int[gw][gd];
        for (int ix = 0; ix < gw; ix++) {
            for (int iz = 0; iz < gd; iz++) trackDist[ix][iz] = 999f;
        }
        // Rasterize spline envelope (radius 18 around every point -> O(N * 36^2), <40ms!)
        for (int i = 0; i < curve.size(); i++) {
            TrackPoint tp = curve.get(i);
            int cx = (int) Math.round(tp.x), cz = (int) Math.round(tp.z);
            int r = 18;
            for (int x = Math.max(minX, cx - r); x <= Math.min(maxX, cx + r); x++) {
                int ix = x - minX;
                for (int z = Math.max(minZ, cz - r); z <= Math.min(maxZ, cz + r); z++) {
                    float d = (float) Math.hypot(x - tp.x, z - tp.z);
                    int iz = z - minZ;
                    if (d < trackDist[ix][iz]) {
                        trackDist[ix][iz] = d;
                        nearestIdx[ix][iz] = i;
                    }
                }
            }
        }

        // 1. Sculpted snowy alpine terrain, frozen waterfall gorge, central crystal plaza & outer mountain rim!
        buildTerrainAndMountains(bp, curve, trackDist, nearestIdx, minX, maxX, minZ, maxZ);

        // 2. Gleaming Blue-Ice & Packed-Ice circuit with Red/White F1 Christmas curbs & smooth safety guardrails!
        buildTrackAndWalls(bp, curve, trackDist, nearestIdx, minX, maxX, minZ, maxZ);

        // 3. All 6 iconic Christmas Sector Landmarks:
        buildStartFinishPavilion(bp, cps.get(0));
        buildCheckpointArches(bp, cps);
        buildHeroCenterTreePlaza(bp, 4, -4);
        buildGingerbreadVillage(bp, trackDist, minX, maxX, minZ, maxZ);
        buildCrystalIceCavernTunnel(bp, curve);
        buildCoveredBridgeAndGorge(bp, curve);
        buildPeppermintCandyCanes(bp, curve);
        buildAlpineForest(bp, trackDist, minX, maxX, minZ, maxZ);
        buildOverheadAurora(bp);

        // 4. Final pass: guarantee 100% unobstructed 6-block headroom over EVERY drivable ice cell!
        clearTrackHeadroom(bp, curve);

        Connect.finish(bp);
        return bp;
    }

    // =====================================================================================
    // 1. Alpine Terrain, Frozen Gorge & Surrounding Peaks
    // =====================================================================================

    private static void buildTerrainAndMountains(Blueprint bp, List<TrackPoint> curve,
                                                 float[][] trackDist, int[][] nearestIdx,
                                                 int minX, int maxX, int minZ, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            int ix = x - minX;
            for (int z = minZ; z <= maxZ; z++) {
                int iz = z - minZ;
                float td = trackDist[ix][iz];
                TrackPoint tp = curve.get(nearestIdx[ix][iz]);
                double edgeDist = td - tp.halfW; // <= 0 on track, > 0 outside track

                // Check if within overall elliptical alpine valley footprint
                double ex = x / 114.0, ez = (z - 2.0) / 104.0;
                double er = Math.hypot(ex, ez);
                if (er > 1.04) continue;

                // Gorge cutout around the Covered Bridge (SW sector near (-54, 62))
                boolean inGorge = Math.hypot((x + 54) / 22.0, (z - 60) / 16.0) < 1.0;

                if (edgeDist <= 2.4) {
                    // Track bed handled by buildTrackAndWalls (plus gorge icy floor deep below bridge!)
                    if (inGorge) {
                        bp.set(x, 46, z, BLUE_ICE);
                        bp.set(x, 45, z, DEEPSLATE);
                    }
                    continue;
                }

                double n1 = Shapes.noise2(901, x, z, 22.0);
                double n2 = Shapes.noise2(902, x, z, 9.0);
                int topY;
                if (inGorge) {
                    // Dramatic frozen chasm dropping to y = 46 under the Covered Bridge!
                    double gd = Math.hypot((x + 54) / 22.0, (z - 60) / 16.0);
                    topY = 46 + (int) Math.round(Math.pow(gd, 1.8) * 20.0 + n2 * 3.0);
                } else if (er > 0.78) {
                    // Towering jagged snow-capped alpine mountain ring around the outer perimeter!
                    double mt = Math.sin(Math.min(1.0, (er - 0.78) / 0.26) * Math.PI);
                    double peak = (28.0 + 26.0 * n1 + 9.0 * n2) * Math.pow(mt, 0.85);
                    // Blend smoothly down near the track wall
                    double blend = Math.min(1.0, Math.max(0.0, (edgeDist - 2.4) / 10.0));
                    topY = TRACK_Y + (int) Math.round(peak * blend);
                } else if (Math.hypot(x - 4, z + 4) < 34.0) {
                    // Central Winter Plaza around the colossal 38-block Christmas Tree!
                    double cd = Math.hypot(x - 4, z + 4);
                    if (cd < 13.0) {
                        topY = TRACK_Y + 3; // raised snow terrace for the Hero Tree
                    } else if (cd < 24.0) {
                        // Shimmering frozen skating reflection pond encircling the Hero Tree!
                        bp.set(x, TRACK_Y, z, (n2 > 0.55) ? BLUE_ICE : PACKED_ICE);
                        bp.set(x, TRACK_Y - 1, z, (n2 > 0.72) ? SEA_LANTERN : DEEPSLATE_TILES);
                        continue;
                    } else {
                        topY = TRACK_Y + 1 + (int) Math.round(n2 * 2.5);
                    }
                } else {
                    // Gentle rolling snow hills between track sectors
                    double hill = (n1 * 5.0 + n2 * 2.0) * Math.min(1.0, (edgeDist - 2.4) / 8.0);
                    topY = TRACK_Y + (int) Math.round(hill);
                }

                // Hollow shell terrain (top 3 blocks + rock strata on tall peaks -> super fast paste!)
                int botY = (topY > TRACK_Y + 10) ? Math.max(TRACK_Y - 2, topY - 6) : TRACK_Y - 2;
                if (inGorge) botY = Math.max(45, topY - 4);
                for (int y = botY; y <= topY; y++) {
                    BlockData b;
                    if (y == topY) {
                        b = (inGorge && topY <= 48) ? BLUE_ICE : (n2 > 0.72 && topY < TRACK_Y + 8 ? CALCITE : SNOW);
                    } else if (y >= topY - 2) {
                        b = (topY > TRACK_Y + 18) ? CALCITE : SNOW;
                    } else if (y >= TRACK_Y + 10) {
                        b = (n2 > 0.5) ? ANDESITE : STONE;
                    } else {
                        b = (n2 > 0.45) ? TUFF : DEEPSLATE;
                    }
                    bp.set(x, y, z, b);
                }
                if (topY >= TRACK_Y + 1 && bp.is(x, topY, z, Material.SNOW_BLOCK) && n2 > 0.55) {
                    bp.set(x, topY + 1, z, Palette.snowLayer(2));
                }
            }
        }
    }

    // =====================================================================================
    // 2. Blue-Ice Track, Alternating Red/White F1 Curbs & Smooth Guardrail Walls
    // =====================================================================================

    private static void buildTrackAndWalls(Blueprint bp, List<TrackPoint> curve,
                                           float[][] trackDist, int[][] nearestIdx,
                                           int minX, int maxX, int minZ, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            int ix = x - minX;
            for (int z = minZ; z <= maxZ; z++) {
                int iz = z - minZ;
                float td = trackDist[ix][iz];
                if (td > 14.0f) continue;
                int idx = nearestIdx[ix][iz];
                TrackPoint tp = curve.get(idx);
                double hw = tp.halfW;

                if (td <= hw) {
                    // Drivable ice surface at TRACK_Y = 64!
                    BlockData surf;
                    if (td >= hw - 1.15) {
                        // Crisp alternating Red & White Christmas Apex Curbs!
                        surf = ((idx / 3) % 2 == 0) ? RED : WHITE;
                    } else if (td >= hw - 2.4) {
                        surf = PACKED_ICE;
                    } else {
                        // Blazing-fast Blue Ice racing lane with subtle glowing center guide studs!
                        boolean centerGuide = td < 0.75 && (idx % 12 == 0);
                        surf = centerGuide ? SEA_LANTERN : BLUE_ICE;
                    }
                    bp.set(x, TRACK_Y, z, surf);
                    bp.set(x, TRACK_Y - 1, z, (td >= hw - 1.2) ? DEEPSLATE_BRICKS : PACKED_ICE);
                    // Clear track air
                    for (int dy = 1; dy <= 7; dy++) bp.remove(x, TRACK_Y + dy, z);
                } else if (td <= hw + 1.8) {
                    // Smooth 2-block-high Christmas barrier wall (boats bounce cleanly, never fall off!)
                    boolean strip = (idx % 6 == 0);
                    bp.set(x, TRACK_Y, z, DEEPSLATE_BRICKS);
                    bp.set(x, TRACK_Y - 1, z, TUFF_BRICKS);
                    bp.set(x, TRACK_Y + 1, z, strip ? RED : QUARTZ);
                    bp.set(x, TRACK_Y + 2, z, strip ? GOLD : SNOW);
                    if (td > hw + 0.7 && idx % 10 == 0) {
                        bp.set(x, TRACK_Y + 3, z, Palette.SPRUCE_FENCE);
                        bp.set(x, TRACK_Y + 4, z, Palette.LANTERN);
                    }
                }
            }
        }

        // Checkered Start/Finish line inlaid cleanly across the ice at Checkpoint 0!
        Checkpoint start = checkpoints().get(0);
        for (int along = -1; along <= 1; along++) {
            for (int across = -(int) Math.floor(start.halfW); across <= (int) Math.floor(start.halfW); across++) {
                int x = (int) Math.round(start.x + start.tx * along + (-start.tz) * across);
                int z = (int) Math.round(start.z + start.tz * along + start.tx * across);
                bp.set(x, TRACK_Y, z, ((along + across) & 1) == 0 ? WHITE : BLACK);
            }
        }
    }

    // =====================================================================================
    // 3. Start/Finish Grand Pavilion & All 6 Festive Checkpoint Archways
    // =====================================================================================

    private static void buildStartFinishPavilion(Blueprint bp, Checkpoint cp) {
        // Grand twin-tower Alpine Skating Pavilion arching high over Start/Finish (headroom y 65..74 clear!)
        double nx = -cp.tz, nz = cp.tx;
        double span = cp.halfW + 2.5;
        for (int side : new int[]{-1, 1}) {
            int px = (int) Math.round(cp.x + nx * side * span);
            int pz = (int) Math.round(cp.z + nz * side * span);
            // Ornate timber & stone gantry tower (3x3 base, 14 blocks tall with snowy steeple!)
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                    for (int dy = 0; dy <= 11; dy++) {
                        BlockData m = (dy <= 2) ? DEEPSLATE_BRICKS
                                : corner ? DARK_OAK_LOG
                                : (dy == 6 || dy == 7) ? OCHRE : RED;
                        bp.set(px + dx, TRACK_Y + dy, pz + dz, m);
                    }
                }
            }
            // Steeple cap & glowing gold star
            for (int dy = 12; dy <= 15; dy++) bp.set(px, TRACK_Y + dy, pz, (dy == 15) ? GOLD : DARK_OAK_PLANKS);
            bp.set(px, TRACK_Y + 16, pz, OCHRE);
        }
        // Overhead festive banner gantry spanning across the track at y = 74..77!
        int steps = (int) Math.ceil(span * 2);
        for (int s = -steps; s <= steps; s++) {
            double off = s * 0.5;
            if (Math.abs(off) > span) continue;
            int gx = (int) Math.round(cp.x + nx * off);
            int gz = (int) Math.round(cp.z + nz * off);
            int arch = (int) Math.round(2.0 * Math.cos((off / span) * Math.PI / 2));
            int gy = TRACK_Y + 9 + arch;
            bp.set(gx, gy, gz, (Math.abs(s) % 3 == 0) ? GOLD : DARK_OAK_PLANKS);
            bp.set(gx, gy + 1, gz, (Math.abs(s) % 2 == 0) ? RED : GREEN);
            bp.set(gx, gy + 2, gz, Palette.SPRUCE_LEAVES);
            bp.set(gx, gy + 3, gz, SNOW);
            if (Math.abs(s) % 5 == 0) bp.set(gx, gy - 1, gz, Palette.HANGING_LANTERN);
        }
        // Spectator Alpine Grandstand on the South side of Start/Finish (z = 73..81, x = -14..14)
        for (int x = -14; x <= 14; x++) {
            for (int row = 0; row < 4; row++) {
                int z = 73 + row * 2;
                int sy = TRACK_Y + 1 + row;
                bp.set(x, sy, z, SPRUCE_PLANKS);
                bp.set(x, sy, z + 1, DARK_OAK_PLANKS);
                bp.set(x, sy + 1, z, Palette.stairs("spruce_stairs", Dir.SOUTH, false));
                for (int y = TRACK_Y - 1; y < sy; y++) bp.set(x, y, z + 1, TUFF_BRICKS);
            }
            // Sloped snowy canopy over grandstand
            bp.set(x, TRACK_Y + 9, 73, DARK_OAK_PLANKS);
            bp.set(x, TRACK_Y + 10, 75, RED);
            bp.set(x, TRACK_Y + 10, 77, WHITE);
            bp.set(x, TRACK_Y + 10, 79, RED);
            bp.set(x, TRACK_Y + 11, 77, SNOW);
            if (Math.abs(x) == 14 || Math.abs(x) == 7 || x == 0) {
                for (int y = TRACK_Y + 1; y <= TRACK_Y + 9; y++) {
                    bp.set(x, y, 73, DARK_OAK_LOG);
                    bp.set(x, y, 80, DARK_OAK_LOG);
                }
                bp.set(x, TRACK_Y + 8, 73, Palette.HANGING_LANTERN);
            }
        }
    }

    private static void buildCheckpointArches(Blueprint bp, List<Checkpoint> cps) {
        BlockData[] archCols = {GOLD, RED, Palette.of(Material.LIGHT_BLUE_CONCRETE), GREEN, RED, GOLD};
        for (int i = 1; i < cps.size(); i++) {
            Checkpoint cp = cps.get(i);
            double nx = -cp.tz, nz = cp.tx;
            double span = cp.halfW + 2.0;
            BlockData accent = archCols[i % archCols.length];
            // Glowing sea-lantern checkpoint strip flush across the ice!
            for (int a = -(int) Math.floor(cp.halfW - 1); a <= (int) Math.floor(cp.halfW - 1); a++) {
                int sx = (int) Math.round(cp.x + nx * a);
                int sz = (int) Math.round(cp.z + nz * a);
                bp.set(sx, TRACK_Y, sz, (Math.abs(a) % 2 == 0) ? SEA_LANTERN : BLUE_ICE);
            }
            // Twin pillars + high festive holly & gold arch (headroom >= 8 blocks!)
            for (int side : new int[]{-1, 1}) {
                int px = (int) Math.round(cp.x + nx * side * span);
                int pz = (int) Math.round(cp.z + nz * side * span);
                for (int dy = 0; dy <= 9; dy++) {
                    bp.set(px, TRACK_Y + dy, pz, (dy % 3 == 0) ? accent : DARK_OAK_LOG);
                }
                bp.set(px, TRACK_Y + 10, pz, GOLD);
            }
            int steps = (int) Math.ceil(span * 2);
            for (int s = -steps; s <= steps; s++) {
                double off = s * 0.5;
                if (Math.abs(off) > span) continue;
                int gx = (int) Math.round(cp.x + nx * off);
                int gz = (int) Math.round(cp.z + nz * off);
                int arch = (int) Math.round(2.5 * Math.cos((off / span) * Math.PI / 2));
                int gy = TRACK_Y + 8 + arch;
                bp.set(gx, gy, gz, (Math.abs(s) % 3 == 0) ? accent : Palette.SPRUCE_LEAVES);
                bp.set(gx, gy + 1, gz, SNOW);
                if (Math.abs(s) % 5 == 0) bp.set(gx, gy - 1, gz, Palette.HANGING_LANTERN);
            }
        }
    }

    // =====================================================================================
    // 4. Colossal 38-Block Centerpiece Christmas Tree & Wrapped Presents Plaza
    // =====================================================================================

    private static void buildHeroCenterTreePlaza(Blueprint bp, int cx, int cz) {
        int baseY = TRACK_Y + 4;
        // Towering 38-block illuminated centerpiece Christmas tree visible from every turn!
        organicPine(bp, cx, baseY, cz, 38, 1337, true);
        // Giant glowing 3D Star atop the tree!
        int sy = baseY + 39;
        bp.set(cx, sy, cz, OCHRE);
        for (int r = 1; r <= 3; r++) {
            BlockData m = (r <= 2) ? GOLD : OCHRE;
            bp.set(cx + r, sy, cz, m); bp.set(cx - r, sy, cz, m);
            bp.set(cx, sy, cz + r, m); bp.set(cx, sy, cz - r, m);
            bp.set(cx, sy + r, cz, m); bp.set(cx, sy - r, cz, m);
        }
        // Ring of oversized wrapped Christmas presents around the tree terrace
        Material[] wraps = {Material.RED_CONCRETE, Material.GREEN_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.MAGENTA_CONCRETE};
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0 + 0.25;
            int gx = cx + (int) Math.round(Math.cos(a) * 8.5);
            int gz = cz + (int) Math.round(Math.sin(a) * 8.5);
            Decor.present(bp, gx - 1, baseY, gz - 1, 3, 3 + (k % 2), 3, wraps[k % wraps.length], Material.GOLD_BLOCK);
        }
    }

    // =====================================================================================
    // 5. Gingerbread Village Boulevard (East Sector)
    // =====================================================================================

    private static void buildGingerbreadVillage(Blueprint bp, float[][] trackDist, int minX, int maxX, int minZ, int maxZ) {
        int[][] cottages = {
                {92, 26}, {94, 4}, {90, -18}, {60, 26}, {56, 2}, {74, -44}, {48, 42}
        };
        for (int i = 0; i < cottages.length; i++) {
            int cx = cottages[i][0], cz = cottages[i][1];
            int ix = cx - minX, iz = cz - minZ;
            if (ix < 0 || iz < 0 || ix >= trackDist.length || iz >= trackDist[0].length) continue;
            if (trackDist[ix][iz] < 12.0f) continue; // never intrude on the track!
            int baseY = findGroundY(bp, cx, cz);
            if (baseY < TRACK_Y - 2) baseY = TRACK_Y;
            gingerbreadCottage(bp, cx, baseY, cz, i);
        }
    }

    private static void gingerbreadCottage(Blueprint bp, int cx, int baseY, int cz, int variant) {
        // Warm gingerbread & white frosting cottage with glowing windows & candy roof!
        BlockData wall = (variant % 2 == 0) ? MUD_BRICKS : BROWN_TERR;
        BlockData trim = QUARTZ;
        BlockData gumdrop = (variant % 3 == 0) ? RED : (variant % 3 == 1 ? GREEN : Palette.of(Material.LIGHT_BLUE_CONCRETE));
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int y = baseY - 3; y <= baseY; y++) bp.set(cx + dx, y, cz + dz, TUFF_BRICKS);
                boolean edge = Math.abs(dx) == 4 || Math.abs(dz) == 3;
                boolean corner = Math.abs(dx) == 4 && Math.abs(dz) == 3;
                if (!edge) continue;
                for (int dy = 1; dy <= 5; dy++) {
                    if (corner) bp.set(cx + dx, baseY + dy, cz + dz, (dy % 2 == 0) ? trim : RED);
                    else if ((dy == 2 || dy == 3) && (dx == 0 || Math.abs(dx) == 2 || dz == 0)) bp.set(cx + dx, baseY + dy, cz + dz, OCHRE);
                    else if (dy == 5) bp.set(cx + dx, baseY + dy, cz + dz, trim);
                    else bp.set(cx + dx, baseY + dy, cz + dz, wall);
                }
            }
        }
        // Frosted pitched roof with candy gumdrops along the ridge
        for (int r = 0; r <= 4; r++) {
            int ry = baseY + 5 + r;
            int span = 4 - r;
            for (int dx = -5; dx <= 5; dx++) {
                if (span == 0) {
                    bp.set(cx + dx, ry, cz, (Math.abs(dx) % 2 == 0) ? gumdrop : SNOW);
                } else {
                    bp.set(cx + dx, ry, cz - span, (Math.abs(dx) % 3 == 0) ? SNOW : trim);
                    bp.set(cx + dx, ry, cz + span, (Math.abs(dx) % 3 == 0) ? SNOW : trim);
                    bp.set(cx + dx, ry + 1, cz - span, Palette.snowLayer(3));
                    bp.set(cx + dx, ry + 1, cz + span, Palette.snowLayer(3));
                }
            }
        }
        // Chimney with glowing smoke glass
        for (int dy = 1; dy <= 10; dy++) bp.set(cx + 2, baseY + dy, cz - 1, RED);
        bp.set(cx + 2, baseY + 11, cz - 1, Palette.of(Material.WHITE_STAINED_GLASS));
        bp.set(cx + 2, baseY + 12, cz - 1, Palette.of(Material.WHITE_STAINED_GLASS));
    }

    // =====================================================================================
    // 6. Vaulted Crystal Ice Cavern & Aurora Tunnel (West Sector, waypoints 8..10)
    // =====================================================================================

    private static void buildCrystalIceCavernTunnel(Blueprint bp, List<TrackPoint> curve) {
        int startIdx = 8 * 28 - 10;
        int endIdx = 10 * 28 + 8;
        for (int i = startIdx; i <= endIdx; i++) {
            TrackPoint tp = curve.get(Math.floorMod(i, curve.size()));
            double nx = tp.nx(), nz = tp.nz();
            double R = tp.halfW + 2.6;
            boolean rib = (i % 7 == 0);
            // Vaulted semi-circular ice cavern arching 11 blocks high over the track!
            for (int deg = 0; deg <= 180; deg += 7) {
                double a = Math.toRadians(deg);
                double across = Math.cos(a) * R;
                double lift = Math.sin(a) * 10.5;
                int wx = (int) Math.round(tp.x + nx * across);
                int wz = (int) Math.round(tp.z + nz * across);
                int wy = TRACK_Y + 1 + (int) Math.round(lift);
                BlockData mat;
                if (rib && deg >= 25 && deg <= 155) {
                    mat = (deg % 28 == 0) ? SEA_LANTERN : PEARL;
                } else if (deg >= 60 && deg <= 120) {
                    mat = (i % 4 == 0) ? Palette.of(Material.CYAN_STAINED_GLASS) : BLUE_ICE;
                } else {
                    mat = (i % 3 == 0) ? PACKED_ICE : DEEPSLATE_BRICKS;
                }
                bp.set(wx, wy, wz, mat);
                bp.set(wx, wy + 1, wz, (lift > 6.5) ? SNOW : PACKED_ICE);
                // Delicate hanging icicles high overhead (strictly >= TRACK_Y + 8!)
                if (rib && deg >= 55 && deg <= 125 && deg % 21 == 0 && wy >= TRACK_Y + 10) {
                    bp.set(wx, wy - 1, wz, PACKED_ICE);
                    bp.set(wx, wy - 2, wz, Palette.of("end_rod[facing=down]"));
                }
            }
        }
    }

    // =====================================================================================
    // 7. Covered Red-Timber Alpine Bridge & Frozen Waterfall Gorge (SW Sector, waypoint 12)
    // =====================================================================================

    private static void buildCoveredBridgeAndGorge(Blueprint bp, List<TrackPoint> curve) {
        int startIdx = 11 * 28 + 14;
        int endIdx = 12 * 28 + 18;
        for (int i = startIdx; i <= endIdx; i++) {
            TrackPoint tp = curve.get(Math.floorMod(i, curve.size()));
            double nx = tp.nx(), nz = tp.nz();
            double wallOff = tp.halfW + 1.5;
            boolean post = (i % 5 == 0);
            // Massive stone bridge piers plunging down into the frozen chasm (y = 46..63)!
            if (i % 9 == 0) {
                for (int side : new int[]{-1, 1}) {
                    int px = (int) Math.round(tp.x + nx * side * (tp.halfW + 0.5));
                    int pz = (int) Math.round(tp.z + nz * side * (tp.halfW + 0.5));
                    for (int y = 46; y < TRACK_Y; y++) {
                        for (int ox = -1; ox <= 1; ox++) {
                            for (int oz = -1; oz <= 1; oz++) {
                                bp.set(px + ox, y, pz + oz, (y % 4 == 0) ? TUFF_BRICKS : DEEPSLATE_BRICKS);
                            }
                        }
                    }
                }
            }
            // Red-timber covered bridge side trusses & vaulted snowy gable roof (y 65..74)!
            for (int side : new int[]{-1, 1}) {
                int wx = (int) Math.round(tp.x + nx * side * wallOff);
                int wz = (int) Math.round(tp.z + nz * side * wallOff);
                for (int dy = 1; dy <= 8; dy++) {
                    if (post) {
                        bp.set(wx, TRACK_Y + dy, wz, DARK_OAK_LOG);
                    } else if (dy <= 2 || dy >= 7) {
                        bp.set(wx, TRACK_Y + dy, wz, RED);
                    }
                }
            }
            // Pitched snowy roof overhead (y = 73..76)
            int roofSteps = (int) Math.ceil(wallOff * 2);
            for (int s = -roofSteps; s <= roofSteps; s++) {
                double off = s * 0.5;
                if (Math.abs(off) > wallOff + 1.0) continue;
                int rx = (int) Math.round(tp.x + nx * off);
                int rz = (int) Math.round(tp.z + nz * off);
                int ridge = (int) Math.round((1.0 - Math.abs(off) / (wallOff + 1.0)) * 3.5);
                int ry = TRACK_Y + 9 + ridge;
                bp.set(rx, ry, rz, (Math.abs(off) < 1.0) ? GOLD : DARK_OAK_PLANKS);
                bp.set(rx, ry + 1, rz, SNOW);
                if (post && Math.abs(off) < 0.6) bp.set(rx, ry - 1, rz, Palette.HANGING_LANTERN);
            }
        }
        // Twin dramatic Frozen Waterfalls cascading into the gorge on the outer west cliff!
        for (int[] wf : new int[][]{{-74, 58}, {-68, 72}}) {
            for (int y = 46; y <= 84; y++) {
                for (int dx = -2; dx <= 2; dx++) {
                    bp.set(wf[0] + dx, y, wf[1], (Math.abs(dx) <= 1 && y % 5 == 0) ? SEA_LANTERN : BLUE_ICE);
                }
            }
        }
    }

    // =====================================================================================
    // 8. Giant Peppermint Candy Canes (South Chicane) & Alpine Pine Forest
    // =====================================================================================

    private static void buildPeppermintCandyCanes(Blueprint bp, List<TrackPoint> curve) {
        int[] indices = {13 * 28 - 4, 13 * 28 + 12, 14 * 28 + 4, 14 * 28 + 18, 12, 26};
        for (int k = 0; k < indices.length; k++) {
            TrackPoint tp = curve.get(Math.floorMod(indices[k], curve.size()));
            double side = (k % 2 == 0) ? 1.0 : -1.0;
            double nx = tp.nx() * side, nz = tp.nz() * side;
            int bx = (int) Math.round(tp.x + nx * (tp.halfW + 3.8));
            int bz = (int) Math.round(tp.z + nz * (tp.halfW + 3.8));
            for (int dy = 0; dy <= 12; dy++) {
                BlockData m = ((dy / 2) % 2 == 0) ? RED : WHITE;
                bp.set(bx, TRACK_Y + dy, bz, m);
                bp.set(bx + 1, TRACK_Y + dy, bz, m);
            }
            // Hook arches gracefully inward over the track edge at y = 76..80!
            for (int s = 0; s <= 10; s++) {
                double t = s / 10.0 * Math.PI;
                int hx = bx - (int) Math.round(nx * (1.0 - Math.cos(t)) * 3.0);
                int hz = bz - (int) Math.round(nz * (1.0 - Math.cos(t)) * 3.0);
                int hy = TRACK_Y + 12 + (int) Math.round(Math.sin(t) * 3.6);
                BlockData m = ((s / 2) % 2 == 0) ? RED : WHITE;
                bp.set(hx, hy, hz, m);
                bp.set(hx + 1, hy, hz, m);
                if (s == 10) {
                    bp.set(hx, hy - 1, hz, Palette.CHAIN);
                    bp.set(hx, hy - 2, hz, Palette.HANGING_LANTERN);
                }
            }
        }
    }

    private static void buildAlpineForest(Blueprint bp, float[][] trackDist, int minX, int maxX, int minZ, int maxZ) {
        Random rnd = new Random(20261225L);
        int placed = 0;
        for (int attempt = 0; attempt < 260 && placed < 44; attempt++) {
            int x = minX + 12 + rnd.nextInt(maxX - minX - 24);
            int z = minZ + 12 + rnd.nextInt(maxZ - minZ - 24);
            double ex = x / 106.0, ez = (z - 2.0) / 96.0;
            if (Math.hypot(ex, ez) > 0.98) continue;
            if (Math.hypot(x - 4, z + 4) < 28.0) continue; // keep Hero Tree & lake clear
            if (Math.abs(x) < 18 && z > 66) continue;      // keep Start Grandstand clear
            int ix = x - minX, iz = z - minZ;
            if (trackDist[ix][iz] < 13.5f) continue;       // never encroach on the ice circuit!
            int y = findGroundY(bp, x, z);
            if (y < TRACK_Y) continue;
            int h = 13 + rnd.nextInt(12);
            organicPine(bp, x, y + 1, z, h, 5000 + placed, placed % 3 == 0);
            placed++;
        }
    }

    private static void organicPine(Blueprint bp, int x, int y, int z, int height, int seed, boolean decorate) {
        int crownStart = Math.max(3, height / 5);
        double maxR = Math.max(2.8, height * 0.27);
        for (int dy = 0; dy < height - 1; dy++) {
            bp.set(x, y + dy, z, DARK_OAK_LOG);
            if (height >= 24 && dy < height / 3) {
                for (Dir d : Dir.values()) bp.set(x + d.dx, y + dy, z + d.dz, DARK_OAK_LOG);
            }
        }
        for (int dy = crownStart; dy <= height; dy++) {
            double frac = (double) (dy - crownStart) / Math.max(1, height - crownStart);
            double tier = 0.70 + 0.35 * (1.0 - ((dy - crownStart) % 3) / 2.5);
            double r = Math.max(0.6, maxR * (1.0 - frac * 0.92) * tier);
            int ir = (int) Math.ceil(r) + 1;
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d > r + 0.35 * Math.cos(Math.atan2(dz, dx) * 5 + dy * 0.6 + seed)) continue;
                    int wx = x + dx, wz = z + dz, wy = y + dy;
                    if (!bp.has(wx, wy, wz)) bp.set(wx, wy, wz, Palette.SPRUCE_LEAVES);
                    if (d >= r - 1.2 && !bp.has(wx, wy + 1, wz) && Shapes.rand01(seed, wx, wy, wz) < 0.45) {
                        bp.set(wx, wy + 1, wz, Palette.snowLayer(2));
                    }
                }
            }
        }
        bp.set(x, y + height + 1, z, Palette.SPRUCE_LEAVES);
        if (decorate) {
            BlockData[] orn = {RED, GOLD, Palette.of(Material.LIGHT_BLUE_CONCRETE)};
            int clusters = Math.min(10, height / 3);
            for (int c = 0; c < clusters; c++) {
                int oy = y + crownStart + 2 + (c * (height - crownStart - 3)) / Math.max(1, clusters);
                double frac = (double) (oy - y - crownStart) / Math.max(1, height - crownStart);
                double rr = Math.max(1.8, maxR * (1.0 - frac * 0.88) * 0.88);
                double a = seed * 0.7 + c * 1.9;
                int ox = x + (int) Math.round(Math.cos(a) * rr);
                int oz = z + (int) Math.round(Math.sin(a) * rr);
                bp.set(ox, oy, oz, orn[c % orn.length]);
                bp.set(ox, oy - 1, oz, Palette.HANGING_LANTERN);
            }
        }
    }

    // =====================================================================================
    // 9. Overhead Northern Lights Aurora & Guaranteed Track Headroom Sweep
    // =====================================================================================

    private static void buildOverheadAurora(Blueprint bp) {
        BlockData[] rib = {
                Palette.of(Material.CYAN_STAINED_GLASS),
                Palette.of(Material.LIME_STAINED_GLASS),
                Palette.of(Material.LIGHT_BLUE_STAINED_GLASS),
                Palette.of(Material.MAGENTA_STAINED_GLASS)
        };
        for (int i = -76; i <= 76; i++) {
            double t = i / 76.0;
            int z1 = (int) Math.round(Math.sin(t * Math.PI * 1.5) * 38.0 - 14.0);
            int y1 = 114 + (int) Math.round(Math.cos(t * Math.PI) * 7.0);
            for (int dy = 0; dy < 5; dy++) {
                bp.set(i, y1 + dy, z1, (dy == 2 && Math.floorMod(i, 11) == 0) ? PEARL : rib[dy % rib.length]);
            }
        }
    }

    /** Guarantees every single drivable ice tile has 6 full blocks of clear air overhead (zero snags!). */
    private static void clearTrackHeadroom(Blueprint bp, List<TrackPoint> curve) {
        for (TrackPoint tp : curve) {
            double nx = tp.nx(), nz = tp.nz();
            int steps = (int) Math.ceil(tp.halfW * 2);
            for (int s = -steps; s <= steps; s++) {
                double off = s * 0.5;
                if (Math.abs(off) > tp.halfW + 0.1) continue;
                int x = (int) Math.round(tp.x + nx * off);
                int z = (int) Math.round(tp.z + nz * off);
                for (int dy = 1; dy <= 6; dy++) bp.remove(x, TRACK_Y + dy, z);
            }
        }
    }

    private static int findGroundY(Blueprint bp, int x, int z) {
        for (int y = TRACK_Y + 40; y >= TRACK_Y - 2; y--) {
            if (bp.solid(x, y, z)) return y;
        }
        return TRACK_Y;
    }
}
