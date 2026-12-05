package net.petsmc.xmas.games.tntrun;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Connect;
import net.petsmc.xmas.build.Decor;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Pattern;
import net.petsmc.xmas.build.Shapes;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * "North Pole Plaza" (v7): rebuilt TNT Run arena with:
 * <ul>
 *   <li>5 distinct, nested playable floors 11 blocks apart ({@code y = 104, 93, 82, 71, 60}), each
 *       with its own silhouette (Snowflake, Wreath Ring + Bridges, Archipelago Islands + 2-wide
 *       Chokepoint Bridges, Polar Star, Glacier Basin) and a calm matte top palette that strongly
 *       contrasts with the magma meltdown telegraph;</li>
 *   <li>A deep glowing icy chasm below {@code DEATH_Y} ({@code y = 16..46}) so falling looks dramatic;</li>
 *   <li>Real sculpted alpine cliffs (snow -> calcite -> stone/andesite/tuff -> deepslate strata,
 *       overhangs, rock buttresses, deep 3D frozen waterfalls with icicles);</li>
 *   <li>Asymmetric orientation landmarks around the crater: Grand Santa's Workshop &amp; Clock Tower
 *       (South), Holiday Express Train on a stone cliff viaduct (West), Sleigh Launch Ramp with
 *       reindeer (East), and a timber-and-stone Alpine Lodge balcony lobby (North);</li>
 *   <li>Explicit connected fences, walls, panes and stair corners via {@link Connect#finish}.</li>
 * </ul>
 */
final class TntRunMap {

    private TntRunMap() {
    }

    // ---------------------------------------------------------------- layout constants

    /** 5 nested floor heights, top first (11 blocks apart). TNT sits at y - 1. */
    static final int[] FLOOR_Y = {104, 93, 82, 71, 60};
    static final int FLOORS = FLOOR_Y.length;
    /** Alive players below this are eliminated (below lowest Floor 4 icicle at y 53, above chasm at y 46). */
    static final double DEATH_Y = 50;
    /** Floors never extend past this radius. */
    static final int FLOOR_GRID = 33;
    /** Alive players further than this from (0,0) are out (scenery starts at r >= 38). */
    static final double BOUNDS_R = 34;

    /** Lobby deck level (players stand on DECK + 1). */
    static final int DECK = 112;
    static final int LOBBY_X1 = -17, LOBBY_X2 = 17, LOBBY_Z1 = -70, LOBBY_Z2 = -38;

    private static final long SEED = 0x7A7E2027L;
    private static final double FLAKE_ROT = -Math.PI / 2;

    // ---------------------------------------------------------------- palette (rich mosaic + alpine cathedral)

    private static final BlockData SNOW = Palette.SNOW_BLOCK;
    private static final BlockData CALCITE = Palette.of(Material.CALCITE);
    private static final BlockData STONE = Palette.of(Material.STONE);
    private static final BlockData ANDESITE = Palette.of(Material.ANDESITE);
    private static final BlockData TUFF = Palette.of(Material.TUFF);
    private static final BlockData TUFF_BRICKS = Palette.of(Material.TUFF_BRICKS);
    private static final BlockData CHISELED_TUFF = Palette.of(Material.CHISELED_TUFF_BRICKS);
    private static final BlockData DEEPSLATE = Palette.of(Material.DEEPSLATE);
    private static final BlockData DEEPSLATE_TILES = Palette.of(Material.DEEPSLATE_TILES);
    private static final BlockData DEEPSLATE_BRICKS = Palette.of(Material.DEEPSLATE_BRICKS);
    private static final BlockData POLISHED_DEEPSLATE = Palette.of(Material.POLISHED_DEEPSLATE);
    private static final BlockData CHISELED_DEEPSLATE = Palette.of(Material.CHISELED_DEEPSLATE);
    private static final BlockData SMOOTH_QUARTZ = Palette.of(Material.SMOOTH_QUARTZ);
    private static final BlockData QUARTZ_BRICKS = Palette.of(Material.QUARTZ_BRICKS);
    private static final BlockData CHISELED_QUARTZ = Palette.of(Material.CHISELED_QUARTZ_BLOCK);
    private static final BlockData QUARTZ_PILLAR = Palette.axis("quartz_pillar", 'y');
    private static final BlockData WHITE_CONCRETE = Palette.WHITE;
    private static final BlockData LIGHT_BLUE_CONCRETE = Palette.of(Material.LIGHT_BLUE_CONCRETE);
    private static final BlockData CYAN_CONCRETE = Palette.of(Material.CYAN_CONCRETE);
    private static final BlockData BLUE_CONCRETE = Palette.of(Material.BLUE_CONCRETE);
    private static final BlockData PURPLE_CONCRETE = Palette.of(Material.PURPLE_CONCRETE);
    private static final BlockData LIGHT_BLUE_TERR = Palette.of(Material.LIGHT_BLUE_TERRACOTTA);
    private static final BlockData CYAN_TERR = Palette.of(Material.CYAN_TERRACOTTA);
    private static final BlockData GREEN_TERR = Palette.of(Material.GREEN_TERRACOTTA);
    private static final BlockData MOSS = Palette.of(Material.MOSS_BLOCK);
    private static final BlockData PRISMARINE = Palette.of(Material.PRISMARINE);
    private static final BlockData PRISMARINE_BRICKS = Palette.of(Material.PRISMARINE_BRICKS);
    private static final BlockData DARK_PRISMARINE = Palette.of(Material.DARK_PRISMARINE);
    private static final BlockData AMETHYST = Palette.of(Material.AMETHYST_BLOCK);
    private static final BlockData PURPUR = Palette.of(Material.PURPUR_BLOCK);
    private static final BlockData PURPUR_PILLAR = Palette.axis("purpur_pillar", 'y');
    private static final BlockData PURPLE_TERR = Palette.of(Material.PURPLE_TERRACOTTA);
    private static final BlockData MAGENTA_TERR = Palette.of(Material.MAGENTA_TERRACOTTA);
    private static final BlockData GRAY_TERR = Palette.of(Material.GRAY_TERRACOTTA);
    private static final BlockData LIGHT_GRAY_CONC = Palette.of(Material.LIGHT_GRAY_CONCRETE);
    private static final BlockData DIAMOND = Palette.of(Material.DIAMOND_BLOCK);
    private static final BlockData EMERALD = Palette.of(Material.EMERALD_BLOCK);
    private static final BlockData PALE_OAK = Palette.of(Material.PALE_OAK_PLANKS);
    private static final BlockData STRIPPED_SPRUCE_WOOD = Palette.of(Material.STRIPPED_SPRUCE_WOOD);
    private static final BlockData DARK_OAK_LOG = Palette.axis("dark_oak_log", 'y');
    private static final BlockData DARK_OAK_LOG_X = Palette.axis("dark_oak_log", 'x');
    private static final BlockData DARK_OAK_LOG_Z = Palette.axis("dark_oak_log", 'z');
    private static final BlockData COPPER = Palette.of(Material.WAXED_CUT_COPPER);
    private static final BlockData CHISELED_COPPER = Palette.of(Material.WAXED_CHISELED_COPPER);
    private static final BlockData OXIDIZED_COPPER = Palette.of(Material.WAXED_OXIDIZED_CUT_COPPER);
    private static final BlockData TNT = Palette.of(Material.TNT);
    static final BlockData ICICLE_TIP = Palette.of("end_rod[facing=down]");

    // =====================================================================================
    // Floors (deterministic, nested bottom-up, calm matte colours contrasting with magma)
    // =====================================================================================

    static final class Floors {
        final Blueprint bp = new Blueprint(26_000);
        final LongOpenHashSet tops = new LongOpenHashSet();
        final long[][] byRing = new long[FLOORS][];
        final double[][] dist = new double[FLOORS][];
        final int[] counts = new int[FLOORS];
        int[] clipped = new int[FLOORS];
    }

    private static Floors floorsCache;

    static synchronized Floors floors() {
        if (floorsCache == null) floorsCache = buildFloors();
        return floorsCache;
    }

    static boolean inFloor(int f, int x, int z) {
        return shape(f, x, z, true);
    }

    /** Explicit shape per floor (no default fallback). {@code holes=false} returns the nesting outline. */
    private static boolean shape(int f, int x, int z, boolean holes) {
        return switch (f) {
            case 0 -> snowflake(x, z);
            case 1 -> wreathBridges(x, z, holes);
            case 2 -> archipelago(x, z, holes);
            case 3 -> polarStar(x, z, holes);
            case 4 -> glacierBasin(x, z, holes);
            default -> throw new IllegalArgumentException("Unexpected TNT Run floor index: " + f);
        };
    }

    private static double[] armLocal(double x, double z) {
        double a = Math.atan2(z, x);
        double seg = Math.PI / 3;
        double ak = Math.round((a - FLAKE_ROT) / seg) * seg + FLAKE_ROT;
        double c = Math.cos(ak), s = Math.sin(ak);
        return new double[]{x * c + z * s, -x * s + z * c};
    }

    private static double hexApothem(double x, double z) {
        double m = 0;
        for (int k = 0; k < 3; k++) {
            double a = FLAKE_ROT + Math.PI / 6 + k * Math.PI / 3;
            m = Math.max(m, Math.abs(x * Math.cos(a) + z * Math.sin(a)));
        }
        return m;
    }

    /** Floor 0 (Top, y=104): Six-armed Frost Snowflake. */
    static boolean snowflake(double x, double z) {
        if (hexApothem(x, z) <= 10.5) return true;
        double r = Math.hypot(x, z);
        if (r > 23.0) return false;
        double[] uv = armLocal(x, z);
        double u = uv[0], v = Math.abs(uv[1]);
        if (u < 0) return false;
        double half = u > 19.5 ? 4.4 - (u - 19.5) * 0.85 : 4.4;
        if (u <= 22.5 && v <= half) return true;
        double ca = Math.cos(Math.toRadians(50)), sa = Math.sin(Math.toRadians(50));
        double du = u - 12.5;
        double t = du * ca + v * sa, perp = Math.abs(-du * sa + v * ca);
        return t >= 0 && t <= 8.5 && perp <= 2.2;
    }

    /** Floor 1 (y=93): Evergreen Wreath Ring + Center Hub joined by 6 radial bridges (chokepoints). */
    static boolean wreathBridges(double x, double z, boolean holes) {
        double r = Math.hypot(x, z);
        if (r > 24.5) return false;
        if (!holes) return true;
        if (r <= 8.0) return true; // center hub
        if (r >= 15.0) return true; // outer wreath ring
        // 6 radial 3-wide bridges aligned with snowflake arms (never leaving spawns over voids)
        double[] uv = armLocal(x, z);
        return uv[0] >= 0 && Math.abs(uv[1]) <= 1.8;
    }

    /** Floor 2 (y=82): Archipelago — 4 large corner islands + central diamond joined by 2-wide bridges. */
    static boolean archipelago(double x, double z, boolean holes) {
        double r = Math.hypot(x, z);
        if (r > 26.8) return false;
        if (!holes) return true;
        // Central diamond hub
        if (Math.abs(x) + Math.abs(z) <= 11.5) return true;
        // Four corner islands
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                if (Math.hypot(x - sx * 14.5, z - sz * 14.5) <= 9.2) return true;
            }
        }
        // 2-wide perimeter bridges joining adjacent islands (true TNT Run chokepoints!)
        if (Math.abs(x) <= 15.0 && Math.abs(Math.abs(z) - 16.0) <= 1.3) return true;
        if (Math.abs(z) <= 15.0 && Math.abs(Math.abs(x) - 16.0) <= 1.3) return true;
        // Diagonal 2-wide causeways from center diamond to each island
        if (Math.abs(Math.abs(x) - Math.abs(z)) <= 1.6 && r <= 17.0) return true;
        return false;
    }

    /** Floor 3 (y=71): Polar Star — bold 8-point star with 4 clean inner diamond cutouts. */
    static boolean polarStar(double x, double z, boolean holes) {
        if (!Shapes.inStar(x, z, 29.5, 22.0, 8, Math.PI / 8)) return false;
        if (!holes) return true;
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2 + Math.PI / 4;
            if (Math.hypot(x - Math.cos(a) * 14.0, z - Math.sin(a) * 14.0) <= 2.9) return false;
        }
        return true;
    }

    /** Floor 4 (Bottom, y=60): Deep Glacier Basin — wide rounded octagon with 4 off-axis voids. */
    static boolean glacierBasin(double x, double z, boolean holes) {
        double oct = Math.max(Math.max(Math.abs(x), Math.abs(z)), (Math.abs(x) + Math.abs(z)) * 0.72);
        if (oct > 30.8) return false;
        if (!holes) return true;
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2;
            if (Math.hypot(x - Math.cos(a) * 16.0, z - Math.sin(a) * 16.0) <= 2.8) return false;
        }
        return true;
    }

    /**
     * Handcrafted architectural mosaic per floor — rich geometric detail right underfoot while
     * keeping outermost rims (edge == 0) crisp and cool/bright so the magma meltdown telegraph pops.
     */
    private static BlockData floorBlock(int f, int x, int y, int z, int edge) {
        double n = Shapes.noise2(SEED + 40 + f, x, z, 5.0);
        double r = Math.hypot(x, z);
        double ang = Math.atan2(z, x);
        return switch (f) {
            case 0 -> { // Floor 0 (y=104): Royal Crystal Snowflake — glowing compass hub, fractal veins & gilded tips
                if (edge == 0) yield LIGHT_BLUE_CONCRETE;
                if (edge == 1) yield ((Math.abs(x) + Math.abs(z)) % 2 == 0) ? QUARTZ_BRICKS : SMOOTH_QUARTZ;
                double hex = hexApothem(x, z);
                double[] uv = armLocal(x, z);
                double u = uv[0], v = Math.abs(uv[1]);
                // Glowing star-heart medallion
                if (r <= 1.6) yield Palette.SEA_LANTERN;
                if (r <= 3.6) yield (v < 0.85 && u > 0) ? Palette.GOLD : DIAMOND;
                // Concentric hexagonal crystal courtyard
                if (hex >= 5.6 && hex <= 6.8) {
                    yield (v < 1.1) ? Palette.SEA_LANTERN : PRISMARINE_BRICKS;
                }
                if (hex >= 9.3 && hex <= 10.4) {
                    yield (v < 1.0) ? Palette.GOLD : LIGHT_BLUE_CONCRETE;
                }
                // Arm central crystalline spine & chevron frost ribs
                if (u > 3.5 && v < 0.72) {
                    int iu = (int) Math.round(u);
                    if (iu == 18 || iu == 12 || iu == 8) yield Palette.SEA_LANTERN;
                    if (iu >= 17 && iu <= 19) yield Palette.GOLD;
                    yield (iu % 2 == 0) ? PRISMARINE_BRICKS : CYAN_CONCRETE;
                }
                if (u > 10.5 && u < 20.5) {
                    double chev = Math.abs(((u - v * 1.15) % 4.0 + 4.0) % 4.0 - 2.0);
                    if (chev < 0.42) yield LIGHT_BLUE_CONCRETE;
                    if (u >= 17.0 && u <= 19.8 && v <= 1.6) yield Palette.GOLD;
                }
                // Inner hex court filigree
                if (hex < 9.3) {
                    if (Math.floorMod(x + z, 4) == 0 && Math.floorMod(x - z, 4) == 0) yield CHISELED_QUARTZ;
                    yield (hex < 5.6) ? QUARTZ_BRICKS : (n < 0.35 ? CALCITE : SNOW);
                }
                yield n < 0.28 ? CALCITE : n < 0.46 ? QUARTZ_BRICKS : SNOW;
            }
            case 1 -> { // Floor 1 (y=93): Evergreen Holly Wreath & Gilded Timber Bridges
                if (edge == 0) yield SNOW;
                if (edge == 1) yield (r > 8.2 && r < 14.8) ? Palette.DARK_OAK_PLANKS : DARK_PRISMARINE;
                double[] uv = armLocal(x, z);
                double u = uv[0], v = Math.abs(uv[1]);
                // Center gilded compass medallion
                if (r <= 8.0) {
                    if (r <= 1.5) yield Palette.OCHRE_FROGLIGHT;
                    if (r <= 4.2 && v < 0.75 && u > 0) yield Palette.GOLD;
                    if (r >= 6.4) yield ((Math.abs(x) + Math.abs(z)) % 2 == 0) ? CHISELED_COPPER : COPPER;
                    yield ((x + z) & 1) == 0 ? STRIPPED_SPRUCE_WOOD : Palette.SPRUCE_PLANKS;
                }
                // 6 Radial Timber Chokepoint Bridges
                if (r < 15.0) {
                    if (Math.abs(r - 11.5) < 0.8 && v < 0.75) yield Palette.OCHRE_FROGLIGHT;
                    if (v < 0.65) yield Palette.SPRUCE_PLANKS;
                    yield Palette.DARK_OAK_PLANKS;
                }
                // Outer Evergreen Wreath: 12 Holly Berry clusters (inset >= 3 from rim) & golden spiral ribbon!
                if (edge >= 3) {
                    for (int k = 0; k < 12; k++) {
                        double a = k * Math.PI / 6.0;
                        double bx = Math.cos(a) * 19.6, bz = Math.sin(a) * 19.6;
                        double d = Math.hypot(x - bx, z - bz);
                        if (d < 0.9) yield Palette.VERDANT_FROGLIGHT;
                        if (d < 1.85) yield (k % 2 == 0) ? Palette.RED : Palette.GOLD;
                        if (d < 2.65) yield EMERALD;
                    }
                }
                double ribbon = Math.sin(ang * 6.0 + r * 0.52);
                if (edge >= 2 && ribbon > 0.76) {
                    yield (ribbon > 0.88) ? Palette.GOLD : COPPER;
                }
                yield n < 0.34 ? MOSS : n < 0.68 ? GREEN_TERR : Palette.GREEN;
            }
            case 2 -> { // Floor 2 (y=82): Wrapped Christmas Gift Archipelago & Copper Causeways
                if (edge == 0) yield SMOOTH_QUARTZ;
                if (edge == 1) yield QUARTZ_BRICKS;
                // Central Star-Court Diamond Hub
                int manh = Math.abs(x) + Math.abs(z);
                if (manh <= 11) {
                    if (r <= 1.5) yield Palette.SEA_LANTERN;
                    if (Math.abs(x) == Math.abs(z) && r <= 7.5) yield Palette.GOLD;
                    if (manh >= 9) yield CHISELED_COPPER;
                    yield ((x + z) & 1) == 0 ? CHISELED_QUARTZ : LIGHT_BLUE_TERR;
                }
                // 4 Corner Islands styled as Giant Wrapped Gift Box Tops (each with unique wrap + cross ribbon + bow!)
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sz = -1; sz <= 1; sz += 2) {
                        double cx = sx * 14.5, cz = sz * 14.5;
                        double dx = x - cx, dz = z - cz;
                        if (Math.hypot(dx, dz) <= 8.6) {
                            boolean bow = Math.hypot(dx, dz) <= 1.7;
                            boolean rib = Math.abs(dx) <= 1.05 || Math.abs(dz) <= 1.05;
                            int idx = (sx > 0 ? 1 : 0) + (sz > 0 ? 2 : 0);
                            if (bow) yield (idx % 2 == 0) ? Palette.OCHRE_FROGLIGHT : Palette.SEA_LANTERN;
                            if (rib) yield (idx == 0 || idx == 2) ? Palette.GOLD : SMOOTH_QUARTZ;
                            yield switch (idx) {
                                case 0 -> (n < 0.45) ? BLUE_CONCRETE : LIGHT_BLUE_TERR;
                                case 1 -> (n < 0.45) ? Palette.GREEN : CYAN_TERR;
                                case 2 -> (n < 0.45) ? PURPLE_CONCRETE : MAGENTA_TERR;
                                default -> (n < 0.45) ? CYAN_CONCRETE : PRISMARINE_BRICKS;
                            };
                        }
                    }
                }
                // Perimeter & Diagonal Chokepoint Causeways (riveted copper & quartz)
                if (((Math.abs(x) + Math.abs(z)) % 4) == 0) yield Palette.OCHRE_FROGLIGHT;
                yield ((x + z) & 1) == 0 ? COPPER : CHISELED_COPPER;
            }
            case 3 -> { // Floor 3 (y=71): Starlight Amethyst Sanctuary (8-point star with crystal rays)
                if (edge == 0) yield CALCITE;
                if (edge == 1) yield PURPUR;
                // Glowing warning bezels framing the 4 inner diamond cutouts
                for (int k = 0; k < 4; k++) {
                    double a = k * Math.PI / 2 + Math.PI / 4;
                    double hd = Math.hypot(x - Math.cos(a) * 14.0, z - Math.sin(a) * 14.0);
                    if (hd <= 4.3) yield (hd <= 3.55) ? Palette.PEARLESCENT_FROGLIGHT : Palette.GOLD;
                }
                if (r <= 2.0) yield Palette.PEARLESCENT_FROGLIGHT;
                if (r <= 4.6) yield Palette.GOLD;
                // 8 Star Rays pointing straight to each tip (angles k*PI/4 + PI/8)
                double seg = Math.PI / 4.0;
                double ak = Math.round((ang - Math.PI / 8.0) / seg) * seg + Math.PI / 8.0;
                double perp = Math.abs(-x * Math.sin(ak) + z * Math.cos(ak));
                if (perp < 0.78 && r > 4.2 && r < 27.5) {
                    yield (((int) Math.round(r)) % 5 == 0) ? Palette.PEARLESCENT_FROGLIGHT
                            : (r > 21.0 ? Palette.GOLD : AMETHYST);
                }
                // Concentric celestial rings
                if (Math.abs(r - 10.5) < 0.75 || Math.abs(r - 20.0) < 0.75) {
                    yield ((Math.abs(x) + Math.abs(z)) % 3 == 0) ? Palette.GOLD : PURPUR_PILLAR;
                }
                yield n < 0.30 ? AMETHYST : n < 0.62 ? PURPLE_TERR : MAGENTA_TERR;
            }
            case 4 -> { // Floor 4 (y=60): Cathedral Glacier Vault — grand octagonal stonework & crystal rose
                if (edge == 0) yield WHITE_CONCRETE;
                if (edge == 1) yield OXIDIZED_COPPER;
                // Glowing beacons around the 4 cardinal void cutouts
                for (int k = 0; k < 4; k++) {
                    double a = k * Math.PI / 2;
                    double hd = Math.hypot(x - Math.cos(a) * 16.0, z - Math.sin(a) * 16.0);
                    if (hd <= 4.2) yield (hd <= 3.5) ? Palette.OCHRE_FROGLIGHT : CHISELED_COPPER;
                }
                if (r <= 2.2) yield Palette.SEA_LANTERN;
                if (r <= 4.8) yield ((Math.abs(x) + Math.abs(z)) % 2 == 0) ? PRISMARINE_BRICKS : Palette.GOLD;
                // 8-spoke cathedral compass inlays
                boolean spoke = Math.abs(x) <= 0 || Math.abs(z) <= 0 || Math.abs(Math.abs(x) - Math.abs(z)) <= 0;
                if (spoke && r > 4.5 && r < 28.5) {
                    yield (((int) Math.round(r)) % 6 == 0) ? Palette.SEA_LANTERN : PRISMARINE_BRICKS;
                }
                // Concentric architectural rings
                if (Math.abs(r - 11.0) < 0.85 || Math.abs(r - 22.0) < 0.85) {
                    yield ((x + z) & 1) == 0 ? CHISELED_COPPER : TUFF_BRICKS;
                }
                if (Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0) yield CHISELED_DEEPSLATE;
                yield n < 0.30 ? DEEPSLATE_TILES : n < 0.58 ? POLISHED_DEEPSLATE : n < 0.80 ? GRAY_TERR : ANDESITE;
            }
            default -> throw new IllegalArgumentException("Unexpected TNT Run floor index: " + f);
        };
    }

    private static Floors buildFloors() {
        Floors fl = new Floors();
        int g = FLOOR_GRID, n = 2 * g + 1;
        boolean[][][] cells = new boolean[FLOORS][n][n];
        boolean[][] below = null;
        int[] clipped = new int[FLOORS];
        for (int f = FLOORS - 1; f >= 0; f--) {
            boolean[][] outline = new boolean[n][n];
            for (int x = -g; x <= g; x++) {
                for (int z = -g; z <= g; z++) {
                    boolean under = below == null || below[x + g][z + g];
                    outline[x + g][z + g] = under && shape(f, x, z, false);
                    boolean in = shape(f, x, z, true);
                    if (in && !under) clipped[f]++;
                    cells[f][x + g][z + g] = in && under;
                }
            }
            below = outline;
        }
        fl.clipped = clipped;
        for (int f = 0; f < FLOORS; f++) {
            int y = FLOOR_Y[f];
            boolean[][] in = cells[f];
            int[][] edge = edgeDistance(in, 6);
            List<long[]> list = new ArrayList<>();
            for (int x = -g; x <= g; x++) {
                for (int z = -g; z <= g; z++) {
                    if (!in[x + g][z + g]) continue;
                    int e = edge[x + g][z + g];
                    fl.bp.set(x, y, z, floorBlock(f, x, y, z, e));
                    fl.bp.set(x, y - 1, z, TNT);
                    // Lush crystalline icicles under outer rims, max 5 deep (y >= 53, strictly above DEATH_Y=50)
                    double r = Shapes.rand01(SEED + 31 + f, x, 0, z);
                    if (e == 0 && r < (f == FLOORS - 1 ? 0.48 : 0.34)) {
                        double r2 = Shapes.rand01(SEED + 32 + f, x, 0, z);
                        int len = 1 + (int) (r2 * r2 * (f == FLOORS - 1 ? 4 : 3));
                        for (int i = 0; i < len; i++) {
                            fl.bp.set(x, y - 2 - i, z, i == 0 ? Palette.BLUE_ICE
                                    : (i == len - 1 && len >= 3 ? Palette.ICE : Palette.PACKED_ICE));
                        }
                        fl.bp.set(x, y - 2 - len, z, ICICLE_TIP);
                    } else if (e == 1 && r < 0.14) {
                        fl.bp.set(x, y - 2, z, Palette.PACKED_ICE);
                        fl.bp.set(x, y - 3, z, ICICLE_TIP);
                    }
                    long p = Blueprint.pack(x, y, z);
                    fl.tops.add(p);
                    list.add(new long[]{p, Double.doubleToLongBits(Math.hypot(x, z))});
                }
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

    private static int[][] edgeDistance(boolean[][] in, int cap) {
        int n = in.length;
        int[][] d = new int[n][n];
        for (int[] row : d) Arrays.fill(row, cap);
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        for (int x = 0; x < n; x++) {
            for (int z = 0; z < n; z++) {
                if (!in[x][z]) continue;
                boolean edge = x == 0 || z == 0 || x == n - 1 || z == n - 1
                        || !in[x - 1][z] || !in[x + 1][z] || !in[x][z - 1] || !in[x][z + 1];
                if (edge) {
                    d[x][z] = 0;
                    q.add(new int[]{x, z});
                }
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

    /** 16 spawn spots on the top floor (6 on snowflake arms, 6 on hex ring, 4 near center), none over lower holes. */
    static List<double[]> spawnSpots() {
        List<double[]> out = new ArrayList<>();
        for (int k = 0; k < 6; k++) {
            double a = FLAKE_ROT + k * Math.PI / 3;
            out.add(spot(Math.cos(a) * 16.5, Math.sin(a) * 16.5, a));
        }
        for (int k = 0; k < 6; k++) {
            double a = FLAKE_ROT + Math.PI / 6 + k * Math.PI / 3;
            out.add(spot(Math.cos(a) * 7.5, Math.sin(a) * 7.5, a));
        }
        for (int k = 0; k < 4; k++) {
            double a = FLAKE_ROT + Math.PI / 4 + k * Math.PI / 2;
            out.add(spot(Math.cos(a) * 3.5, Math.sin(a) * 3.5, a));
        }
        return out;
    }

    private static double[] spot(double x, double z, double outwardRad) {
        double bx = Math.floor(x) + 0.5, bz = Math.floor(z) + 0.5;
        float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(outwardRad), -Math.sin(outwardRad)));
        return new double[]{bx, bz, yaw};
    }

    // =====================================================================================
    // Full Map Build
    // =====================================================================================

    static Blueprint build() {
        Blueprint bp = new Blueprint(1_250_000);
        sculptCraterAndAbyss(bp);
        frozenWaterfalls(bp);
        arenaCathedralRim(bp);
        alpineLodgeLobby(bp);
        southWorkshopAndClockTower(bp);
        eastSleighRamp(bp);
        westTrainViaduct(bp);
        clusteredForestAndLanterns(bp);
        auroraAndSkyCrown(bp);
        betweenFloorLights(bp);
        Connect.finish(bp);
        bp.merge(floors().bp, 0, 0, 0);
        return bp;
    }

    // =====================================================================================
    // Sculpted Alpine Crater Cliffs & Deep Glowing Icy Chasm (below DEATH_Y=50)
    // =====================================================================================

    private static double innerRadiusAt(double a) {
        return 38.5 + 3.2 * Shapes.noise2(SEED + 1, 35 * Math.cos(a) + 50, 35 * Math.sin(a) + 50, 14.0);
    }

    private static double cliffTopHeight(double x, double z) {
        double r = Math.hypot(x, z), a = Math.atan2(z, x);
        double ri = innerRadiusAt(a);
        if (r < ri) return Double.NaN;
        double t = Math.max(0.0, Math.min(1.0, (r - ri) / 56.0));
        // Natural sweeping alpine bowl rising steeply to jagged mountain peaks (NO wedding-cake terraces!)
        double bowl = 68.0 + 78.0 * Math.pow(t, 1.15);
        double ridge = 24.0 * Math.pow(Shapes.noise2(SEED + 2, x, z, 24.0), 1.4) * Math.pow(t, 0.8)
                + 8.0 * Shapes.noise2(SEED + 3, x, z, 10.0);
        // Carve natural flat scenic plateaus for the 3 hero landmark zones (S workshop, E ramp, W viaduct)
        double h = bowl + ridge;
        // South Workshop & Clocktower plaza (x -28..28, z 44..78 -> y 84)
        h = blendPad(h, x, z, 0, 62, 26, 18, 84.0);
        // East Sleigh Launch terrace (x 44..74, z -18..18 -> y 94)
        h = blendPad(h, x, z, 58, 0, 18, 20, 94.0);
        // West Train Viaduct & Station shelf (x -74..-44, z -24..24 -> y 88)
        h = blendPad(h, x, z, -58, 0, 18, 26, 88.0);
        return h;
    }

    private static double blendPad(double cur, double x, double z, double cx, double cz, double rx, double rz, double target) {
        double d = Math.max(Math.abs(x - cx) / rx, Math.abs(z - cz) / rz);
        if (d >= 1.45) return cur;
        double w = Math.max(0.0, Math.min(1.0, (1.45 - d) / 0.45));
        w = w * w * (3 - 2 * w);
        return cur * (1.0 - w) + target * w;
    }

    private static void sculptCraterAndAbyss(Blueprint bp) {
        int R = 98;
        // 1. Deep glowing icy chasm floor & steep inner abyss walls BELOW DEATH_Y (y 14..45)
        for (int x = -46; x <= 46; x++) {
            for (int z = -46; z <= 46; z++) {
                double r = Math.hypot(x, z);
                if (r > 45.5) continue;
                double n = Shapes.noise2(SEED + 10, x, z, 9.0);
                // Chasm bowl rises from y=16 at center to y=46 at r=44 (strictly below DEATH_Y=50!)
                int floorY = 16 + (int) Math.round(Math.pow(r / 44.0, 2.2) * 28.0 + n * 4.0);
                floorY = Math.min(45, floorY);
                boolean glowingVein = Math.abs(Math.sin((x * 0.14 + z * 0.11) + n * 2.5)) > 0.90 && r < 28;
                BlockData surf = glowingVein ? Palette.SEA_LANTERN
                        : floorY < 22 ? Palette.BLUE_ICE
                        : floorY < 32 ? (n < 0.45 ? Palette.PACKED_ICE : DEEPSLATE_TILES)
                        : (n < 0.5 ? DEEPSLATE : TUFF);
                bp.set(x, floorY, z, surf);
                bp.set(x, floorY - 1, z, DEEPSLATE);
                if (glowingVein) bp.set(x, floorY + 1, z, Palette.ICE); // translucent icy crust over glow veins
            }
        }
        // Rising jagged blue-ice crystal spires & glowing crystal clusters in the abyss (strictly below DEATH_Y=50)
        int[][] spires = {
                {-16, -12, 18}, {18, -10, 16}, {-14, 18, 17}, {16, 16, 19}, {0, -20, 15}, {0, 22, 17},
                {-25, 2, 14}, {26, -2, 15}, {-8, -26, 13}, {10, 26, 14}, {-22, -20, 12}, {22, 20, 13}
        };
        for (int i = 0; i < spires.length; i++) {
            int sx = spires[i][0], sz = spires[i][1], sh = spires[i][2];
            double leanX = (i % 2 == 0 ? 0.14 : -0.14);
            double leanZ = (i % 3 == 0 ? 0.12 : -0.12);
            for (int dy = 0; dy < sh; dy++) {
                int cx = sx + (int) Math.round(leanX * dy);
                int cz = sz + (int) Math.round(leanZ * dy);
                double rr = Math.max(0.6, (1.0 - dy / (double) sh) * 3.1);
                BlockData mat = (dy % 5 == 2 && dy < sh - 2) ? Palette.SEA_LANTERN
                        : (dy > sh - 5 ? Palette.BLUE_ICE : Palette.PACKED_ICE);
                Shapes.disc(bp, cx, 17 + dy, cz, rr, mat);
            }
            int tx = sx + (int) Math.round(leanX * sh);
            int tz = sz + (int) Math.round(leanZ * sh);
            bp.set(tx, 17 + sh, tz, Palette.END_ROD_UP);
        }

        // 2. Outer sculpted alpine cliffs & strata (snow -> calcite -> stone/andesite/tuff -> deepslate)
        for (int x = -R; x <= R; x++) {
            for (int z = -R; z <= R; z++) {
                double r = Math.hypot(x, z);
                if (r > R) continue;
                double h = cliffTopHeight(x, z);
                if (Double.isNaN(h)) continue;
                int topY = (int) Math.round(h);
                double ri = innerRadiusAt(Math.atan2(z, x));
                double n = Shapes.noise2(SEED + 15, x, z, 11.0);

                // Inner cliff wall drops smoothly into the abyss with slight dramatic overhang near y=64..74
                int botY;
                if (r < ri + 6.0) {
                    botY = 38 + (int) Math.round(n * 8.0);
                } else {
                    double hx = cliffTopHeight(x + 2, z);
                    double hz = cliffTopHeight(x, z + 2);
                    double slope = Math.hypot(Double.isNaN(hx) ? 6 : hx - h, Double.isNaN(hz) ? 6 : hz - h) * 0.5;
                    botY = topY - Math.max(3, Math.min(14, (int) Math.ceil(slope * 2.0) + 2));
                }

                for (int y = botY; y <= topY; y++) {
                    BlockData blk;
                    if (y >= topY - 1 && (r > ri + 3.0 || y > 84)) {
                        blk = SNOW;
                    } else if (y > topY - 6) {
                        blk = n < 0.45 ? CALCITE : SNOW;
                    } else if (y > 74) {
                        double c = Shapes.noise2(SEED + 18, x + z * 0.6, y * 1.1, 6.0);
                        blk = c < 0.35 ? STONE : c < 0.72 ? ANDESITE : TUFF;
                    } else if (y > 54) {
                        double c = Shapes.noise2(SEED + 19, x - z * 0.6, y * 1.0, 5.5);
                        blk = c < 0.4 ? TUFF : c < 0.75 ? DEEPSLATE : STONE;
                    } else {
                        blk = n < 0.4 ? Palette.PACKED_ICE : DEEPSLATE;
                    }
                    bp.set(x, y, z, blk);
                }
                if (topY > 68 && r > ri + 2.5 && bp.is(x, topY, z, Material.SNOW_BLOCK)) {
                    bp.set(x, topY + 1, z, Palette.snowLayer(1 + (int) (n * 3)));
                }
            }
        }
    }

    /** Deep 3D cascading frozen waterfalls with protruding ice columns and hanging icicles. */
    private static void frozenWaterfalls(Blueprint bp) {
        double[] angles = {38, 142, 215, 318}; // asymmetric placement framing the landmarks!
        for (int i = 0; i < angles.length; i++) {
            double a = Math.toRadians(angles[i]);
            double ri = innerRadiusAt(a);
            int cx = (int) Math.round(Math.cos(a) * (ri + 2.5));
            int cz = (int) Math.round(Math.sin(a) * (ri + 2.5));
            double topH = cliffTopHeight(cx + Math.cos(a) * 6, cz + Math.sin(a) * 6);
            int yTop = Double.isNaN(topH) ? 108 : Math.min(118, (int) Math.round(topH));
            for (int y = 40; y <= yTop; y++) {
                double bulge = Math.sin(y * 0.15 + i) * 1.1;
                for (int w = -2; w <= 2; w++) {
                    double px = Math.cos(a) * (ri + 0.5 - bulge * (1.0 - Math.abs(w) * 0.3)) - Math.sin(a) * w;
                    double pz = Math.sin(a) * (ri + 0.5 - bulge * (1.0 - Math.abs(w) * 0.3)) + Math.cos(a) * w;
                    int bx = (int) Math.round(px), bz = (int) Math.round(pz);
                    if (Math.hypot(bx, bz) < 36.5) continue; // strictly outside BOUNDS_R=34
                    BlockData ice = Math.abs(w) <= 1 ? Palette.BLUE_ICE : Palette.PACKED_ICE;
                    bp.set(bx, y, bz, ice);
                    if (Math.abs(w) == 0 && y % 6 == 0) bp.set(bx, y, bz, Palette.SEA_LANTERN);
                }
            }
        }
    }

    // =====================================================================================
    // Close-Up Arena Cathedral Rim: 6 Fluted Pillars, Festive Arches, Chandeliers & Dome Ribs
    // (Strictly r >= 35.5 — outside BOUNDS_R=34 so players can never touch or perch on decor!)
    // =====================================================================================

    private static void arenaCathedralRim(Blueprint bp) {
        double rimR = 37.8;
        // 1. Six monumental fluted cathedral pillars framing the arena (NNE, E, SSE, SSW, W, NNW)
        for (int k = 0; k < 6; k++) {
            double a = FLAKE_ROT + Math.PI / 6.0 + k * Math.PI / 3.0;
            int px = (int) Math.round(Math.cos(a) * rimR);
            int pz = (int) Math.round(Math.sin(a) * rimR);

            // Fluted column shaft (y = 40..130) with floor-aligned golden beacon collars
            for (int y = 40; y <= 130; y++) {
                boolean isFloorBand = false;
                for (int fy : FLOOR_Y) {
                    if (Math.abs(y - fy) <= 1) { isFloorBand = true; break; }
                }
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        int bx = px + dx, bz = pz + dz;
                        if (Math.hypot(bx, bz) < 35.6) continue;
                        int manh = Math.abs(dx) + Math.abs(dz);
                        if (manh > 3) continue;
                        if (manh == 3 && !isFloorBand && y > 48 && y < 126) continue;
                        BlockData mat;
                        if (isFloorBand) {
                            mat = (manh == 2 && (dx == 0 || dz == 0))
                                    ? ((y % 2 == 0) ? Palette.OCHRE_FROGLIGHT : Palette.GOLD)
                                    : (manh <= 1 ? QUARTZ_PILLAR : CHISELED_TUFF);
                        } else if (y >= 126) {
                            mat = (manh <= 1) ? Palette.GOLD : QUARTZ_BRICKS;
                        } else if (y < 52) {
                            mat = (manh == 2) ? DEEPSLATE_BRICKS : POLISHED_DEEPSLATE;
                        } else if (dx == 0 && dz == 0) {
                            mat = Palette.SEA_LANTERN;
                        } else if (Math.abs(dx) == 1 && Math.abs(dz) == 1) {
                            mat = QUARTZ_PILLAR;
                        } else {
                            mat = (y % 6 == 0) ? CHISELED_TUFF : Palette.STONE_BRICKS;
                        }
                        bp.set(bx, y, bz, mat);
                    }
                }
            }
            // Snowy oxidized-copper pinnacle turret + golden star crown on each pillar (y = 131..138)
            for (int dy = 1; dy <= 7; dy++) {
                double sr = Math.max(0.5, 2.5 * (1.0 - dy / 8.0));
                Shapes.disc(bp, px, 130 + dy, pz, sr, (dy % 3 == 0) ? SNOW : OXIDIZED_COPPER);
            }
            bp.set(px, 138, pz, Palette.GOLD);
            bp.set(px, 139, pz, Palette.OCHRE_FROGLIGHT);
            bp.set(px, 140, pz, Palette.END_ROD_UP);

            // 2. Arched Crystal Sky-Dome Rib sweeping from pillar crown (r=37.8, y=130) to Star of Bethlehem (r=7, y=149)
            for (int step = 0; step <= 36; step++) {
                double t = step / 36.0;
                double rr = rimR * (1.0 - t) + 7.0 * t;
                int rx = (int) Math.round(Math.cos(a) * rr);
                int rz = (int) Math.round(Math.sin(a) * rr);
                int ry = 130 + (int) Math.round(Math.sin(t * Math.PI * 0.5) * 19.0);
                BlockData ribMat = (step % 6 == 0) ? Palette.SEA_LANTERN
                        : (step % 3 == 0) ? Palette.GOLD : SMOOTH_QUARTZ;
                bp.set(rx, ry, rz, ribMat);
                bp.set(rx, ry - 1, rz, Palette.of(Material.LIGHT_BLUE_STAINED_GLASS));
            }
        }

        // 3. Sweeping Gothic Arches, Glowing Cornice Galleries & Hanging Christmas Ornaments along the 5 arena arcs
        //    (Skip k == 5 which spans the open North lobby panorama!)
        BlockData[] baubleMats = {Palette.RED, Palette.GOLD, LIGHT_BLUE_CONCRETE, Palette.GREEN};
        for (int k = 0; k < 5; k++) {
            double a0 = FLAKE_ROT + Math.PI / 6.0 + k * Math.PI / 3.0;
            double a1 = a0 + Math.PI / 3.0;
            int steps = 42;
            for (int s = 2; s <= steps - 2; s++) {
                double t = s / (double) steps;
                double a = a0 + (a1 - a0) * t;
                double arch = Math.sin(t * Math.PI);

                // Upper gothic snow-and-quartz arena arch (y = 113..125)
                int ay = 113 + (int) Math.round(arch * 11.5);
                int ax = (int) Math.round(Math.cos(a) * rimR);
                int az = (int) Math.round(Math.sin(a) * rimR);
                if (Math.hypot(ax, az) >= 35.8) {
                    bp.set(ax, ay + 1, az, SNOW);
                    bp.set(ax, ay, az, (s % 4 == 0) ? Palette.GOLD : QUARTZ_BRICKS);
                    bp.set(ax, ay - 1, az, (s % 3 == 0) ? Palette.SPRUCE_LEAVES : Palette.DARK_OAK_PLANKS);
                    if (s % 5 == 0) {
                        bp.set(ax, ay - 2, az, Palette.CHAIN);
                        bp.set(ax, ay - 3, az, Palette.HANGING_LANTERN);
                    }
                }

                // Illuminated mid-arena tier cornices at Floor 2 (y=82) and Floor 1 (y=93)
                for (int tierY : new int[]{71, 82, 93, 104}) {
                    double tr = 38.4;
                    int tx = (int) Math.round(Math.cos(a) * tr);
                    int tz = (int) Math.round(Math.sin(a) * tr);
                    if (Math.hypot(tx, tz) < 36.2) continue;
                    boolean beacon = (s % 7 == 0);
                    bp.set(tx, tierY, tz, beacon ? Palette.OCHRE_FROGLIGHT : (tierY == 104 ? QUARTZ_BRICKS : TUFF_BRICKS));
                    if (s % 7 == 3) {
                        bp.set(tx, tierY + 1, tz, Palette.SPRUCE_LEAVES);
                        bp.set(tx, tierY - 1, tz, Palette.HANGING_LANTERN);
                    }
                }
            }

            // Giant 3D suspended Christmas Ornaments hanging from the upper arch apex (strictly r >= 36.2!)
            double midA = (a0 + a1) * 0.5;
            double ox = Math.cos(midA) * 36.6;
            double oz = Math.sin(midA) * 36.6;
            int bx = (int) Math.round(ox), bz = (int) Math.round(oz);
            if (Math.hypot(bx, bz) >= 35.8) {
                for (int cy = 114; cy <= 123; cy++) bp.set(bx, cy, bz, Palette.CHAIN);
                BlockData col = baubleMats[k % baubleMats.length];
                int by = 111;
                bp.set(bx, by + 2, bz, Palette.GOLD); // bauble cap
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > 2) continue;
                            if (Math.hypot(bx + dx, bz + dz) < 35.5) continue;
                            boolean glow = (dx == 0 && dy == 0 && dz == 0) || (dy == 0 && (dx == 0 || dz == 0));
                            bp.set(bx + dx, by + dy, bz + dz, glow ? Palette.OCHRE_FROGLIGHT : col);
                        }
                    }
                }
                bp.set(bx, by - 2, bz, Palette.HANGING_LANTERN);
            }
        }
    }

    // =====================================================================================
    // North: Grand Two-Story Alpine Ski-Lodge & Panoramic Sky-Balcony Lobby (zero barriers!)
    // =====================================================================================

    private static void alpineLodgeLobby(Blueprint bp) {
        int y = DECK;
        BlockData spruceSlab = Palette.of("spruce_slab[type=bottom]");
        BlockData darkSlabTop = Palette.of("dark_oak_slab[type=top]");
        BlockData redCarpet = Palette.of(Material.RED_CARPET);
        BlockData goldCarpet = Palette.of(Material.YELLOW_CARPET);
        BlockData whiteCarpet = Palette.of(Material.WHITE_CARPET);
        BlockData glassPane = Palette.of(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        BlockData yellowPane = Palette.of(Material.YELLOW_STAINED_GLASS_PANE);
        BlockData stoneWall = Palette.of(Material.STONE_BRICK_WALL);
        BlockData deepWall = Palette.of(Material.DEEPSLATE_BRICK_WALL);

        // 1. Sculpted arched stone-brick viaduct foundation + luxury parquet deck (x -17..17, z -70..-38)
        for (int x = LOBBY_X1; x <= LOBBY_X2; x++) {
            for (int z = LOBBY_Z1; z <= LOBBY_Z2; z++) {
                // Trim rear corners softly outside r >= 37.5
                if (Math.hypot(x, z) < 37.5) continue;
                int depth = z > -46 ? 24 : 16;
                boolean pierX = Math.abs(x) == 16 || Math.abs(x) == 9 || Math.abs(x) == 3;
                boolean pierZ = z == -39 || z == -46 || z == -54 || z == -69;
                for (int dy = 1; dy <= depth; dy++) {
                    int yy = y - dy;
                    boolean archLip = z == -39 && dy <= 5 && (Math.abs(x) % 6 != 0) && dy <= 2 + Math.abs((Math.floorMod(x, 6)) - 3);
                    if (dy <= 2 || (pierX && pierZ) || z < -54 || archLip) {
                        BlockData sub = dy == 1 ? TUFF_BRICKS
                                : dy == 2 ? DEEPSLATE_BRICKS
                                : (dy % 4 == 0 ? CHISELED_TUFF : Palette.STONE_BRICKS);
                        bp.set(x, yy, z, sub);
                    }
                }
                // Warm luxury parquet deck with dark-oak borders & chiseled quartz accents
                boolean rim = Math.abs(x) == LOBBY_X2 || z == LOBBY_Z2 || z == LOBBY_Z1;
                boolean promenade = Math.abs(x) <= 2 && z >= -67 && z <= -40;
                boolean inlay = (Math.abs(x) == 6 || Math.abs(x) == 12) && z >= -52 && z <= -40;
                BlockData deck;
                if (rim) deck = Palette.STRIPPED_SPRUCE_LOG;
                else if (promenade && Math.abs(x) == 2) deck = Palette.DARK_OAK_PLANKS;
                else if (inlay && (z % 2 == 0)) deck = CHISELED_QUARTZ;
                else deck = ((Math.floorMod(x, 2) == 0) ^ (Math.floorMod(z, 2) == 0))
                        ? Palette.SPRUCE_PLANKS : STRIPPED_SPRUCE_WOOD;
                bp.set(x, y, z, deck);
                // Clear generous headroom above the deck & inside the lodge
                for (int k = 1; k <= 19; k++) bp.remove(x, y + k, z);
            }
        }

        // 2. Crimson & Gold Carpet Promenade from grand lodge hearth straight to the arena overlook
        for (int z = -66; z <= -40; z++) {
            bp.set(0, y + 1, z, redCarpet);
            bp.set(-1, y + 1, z, (Math.floorMod(z, 3) == 0) ? goldCarpet : redCarpet);
            bp.set(1, y + 1, z, (Math.floorMod(z, 3) == 0) ? goldCarpet : redCarpet);
        }
        // Subtle glowing gold/sea-lantern floor inlays flanking the spawn overlook (under glass-clear view)
        for (int sx : new int[]{-3, 3}) {
            for (int z : new int[]{-41, -46, -51}) {
                bp.set(sx, y, z, Palette.OCHRE_FROGLIGHT);
            }
        }

        // 3. Panoramic Front Glass Viewing Parapet (z = LOBBY_Z2 = -38) & Sculpted Side Balustrades
        for (int x = LOBBY_X1; x <= LOBBY_X2; x++) {
            if (Math.hypot(x, LOBBY_Z2) < 37.5) continue;
            boolean grandPost = Math.abs(x) == LOBBY_X2 || Math.abs(x) == 10 || Math.abs(x) == 4;
            if (grandPost) {
                bp.set(x, y + 1, LOBBY_Z2, DARK_OAK_LOG);
                bp.set(x, y + 2, LOBBY_Z2, STONE_BRICKS_OR_QUARTZ(x));
                bp.set(x, y + 3, LOBBY_Z2, Palette.GOLD);
                bp.set(x, y + 4, LOBBY_Z2, Palette.LANTERN);
            } else {
                bp.set(x, y + 1, LOBBY_Z2, (Math.abs(x) <= 3) ? stoneWall : Palette.SPRUCE_FENCE);
                bp.set(x, y + 2, LOBBY_Z2, glassPane);
            }
        }
        // Festive spruce garland draped between front lantern posts under the edge
        for (int x = LOBBY_X1 + 1; x <= LOBBY_X2 - 1; x++) {
            if (Math.hypot(x, LOBBY_Z2 + 1) < 36.5) continue;
            if (Math.abs(x) % 3 != 0) bp.set(x, y, LOBBY_Z2 + 1, Palette.SPRUCE_LEAVES);
            if (Math.abs(x) == 7 || Math.abs(x) == 13) bp.set(x, y - 1, LOBBY_Z2 + 1, Palette.HANGING_LANTERN);
        }
        // Side railings (x = LOBBY_X1, LOBBY_X2)
        for (int z = LOBBY_Z1; z <= LOBBY_Z2; z++) {
            for (int sx : new int[]{LOBBY_X1, LOBBY_X2}) {
                if (Math.hypot(sx, z) < 37.5) continue;
                boolean post = z == LOBBY_Z2 || z == LOBBY_Z1 || z == -46 || z == -54 || z == -62;
                bp.set(sx, y + 1, z, post ? DARK_OAK_LOG : stoneWall);
                bp.set(sx, y + 2, z, post ? Palette.LANTERN : Palette.SPRUCE_FENCE);
                if (post && (z == -46 || z == -54)) {
                    bp.set(sx, y + 2, z, Palette.SPRUCE_FENCE);
                    bp.set(sx, y + 3, z, Palette.LANTERN);
                }
            }
        }

        // 4. West Balcony Wing (x -16..-8, z -52..-41): North Pole Hot-Cocoa & Eggnog Bar!
        // Counter along x = -15..-10, z = -49..-48
        for (int x = -15; x <= -10; x++) {
            bp.set(x, y + 1, -49, Palette.DARK_OAK_PLANKS);
            bp.set(x, y + 1, -48, (x == -12 || x == -13) ? Palette.SPRUCE_PLANKS : STRIPPED_SPRUCE_WOOD);
            bp.set(x, y + 2, -48, darkSlabTop);
            // Striped red-and-white awning overhead (y + 4..5)
            BlockData stripe = (Math.floorMod(x, 2) == 0) ? Palette.RED_WOOL : Palette.WHITE_WOOL;
            BlockData cap = (Math.floorMod(x, 2) == 0) ? redCarpet : whiteCarpet;
            bp.set(x, y + 4, -48, stripe);
            bp.set(x, y + 5, -49, stripe);
            bp.set(x, y + 5, -50, stripe);
            bp.set(x, y + 5, -48, cap);
        }
        // Awning corner posts + warm bar details
        for (int px : new int[]{-15, -10}) {
            for (int py = y + 1; py <= y + 4; py++) bp.set(px, py, -50, Palette.SPRUCE_FENCE);
            bp.set(px, y + 2, -47, Palette.SPRUCE_FENCE);
            bp.set(px, y + 3, -47, Palette.SPRUCE_FENCE);
            bp.set(px, y + 4, -47, Palette.HANGING_LANTERN);
        }
        bp.set(-14, y + 2, -49, Palette.of(Material.CAULDRON));
        bp.set(-12, y + 2, -49, Palette.of(Material.BREWING_STAND));
        bp.set(-11, y + 2, -49, Palette.LANTERN);
        // Cozy seating booth facing the overlook (x -14..-10, z -43..-41)
        bp.set(-12, y + 1, -42, Palette.SPRUCE_FENCE);
        bp.set(-12, y + 2, -42, whiteCarpet);
        bp.set(-14, y + 1, -42, Palette.stairs("spruce_stairs", Dir.WEST, false));
        bp.set(-10, y + 1, -42, Palette.stairs("spruce_stairs", Dir.EAST, false));

        // 5. East Balcony Wing (x +8..+16, z -52..-41): Fireside Lounge & Luxury Gift Showcase!
        // Stone fire-pit at (12, y+1, -44) with curved cozy lounge benches
        bp.set(12, y, -44, Palette.STONE_BRICKS);
        bp.set(12, y + 1, -44, Palette.CAMPFIRE);
        bp.set(11, y + 1, -44, Palette.stairs("stone_brick_stairs", Dir.EAST, false));
        bp.set(13, y + 1, -44, Palette.stairs("stone_brick_stairs", Dir.WEST, false));
        bp.set(12, y + 1, -45, Palette.stairs("stone_brick_stairs", Dir.SOUTH, false));
        bp.set(12, y + 1, -43, Palette.stairs("stone_brick_stairs", Dir.NORTH, false));
        for (int bx = 10; bx <= 14; bx++) {
            bp.set(bx, y + 1, -47, Palette.stairs("spruce_stairs", Dir.NORTH, false));
            bp.set(bx, y + 1, -41, Palette.stairs("spruce_stairs", Dir.SOUTH, false));
        }
        bp.set(15, y + 1, -45, Palette.stairs("spruce_stairs", Dir.EAST, false));
        bp.set(15, y + 1, -43, Palette.stairs("spruce_stairs", Dir.EAST, false));
        bp.set(9, y + 1, -47, Palette.DARK_OAK_FENCE);
        bp.set(9, y + 2, -47, Palette.LANTERN);
        bp.set(15, y + 1, -47, Palette.DARK_OAK_FENCE);
        bp.set(15, y + 2, -47, Palette.LANTERN);
        // Stacked wrapped Christmas gifts beside the lodge wall (x +10..+15, z -52..-50)
        Decor.present(bp, 11, y + 1, -52, 3, 3, 3, Material.RED_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(bp, 14, y + 1, -51, 2, 2, 2, Material.GREEN_CONCRETE, Material.WHITE_CONCRETE);
        bp.set(9, y + 1, -52, LIGHT_BLUE_CONCRETE);
        bp.set(9, y + 2, -52, Palette.GOLD);

        // 6. Grand Two-Story Alpine Ski-Lodge (x -14..14, z -70..-54, walls y+1..y+9)
        int lx1 = -14, lx2 = 14, lz1 = -70, lz2 = -54, top = y + 9;
        for (int x = lx1; x <= lx2; x++) {
            for (int z = lz1; z <= lz2; z++) {
                boolean wall = x == lx1 || x == lx2 || z == lz1 || z == lz2;
                if (!wall) continue;
                for (int yy = y + 1; yy <= top; yy++) {
                    // Grand open arched doorway (x -3..3, y+1..y+6) framed beneath the floating sign!
                    boolean door = z == lz2 && Math.abs(x) <= 3 && yy <= y + 6
                            && !(Math.abs(x) == 3 && yy == y + 6);
                    boolean timberPost = (x == lx1 || x == lx2 || Math.abs(x) == 4 || Math.abs(x) == 9)
                            && (z == lz1 || z == lz2);
                    boolean sidePost = (x == lx1 || x == lx2) && (z == -62 || z == -58 || z == -66);
                    boolean beamY = yy == y + 5 || yy == top;
                    boolean frontWin = z == lz2 && ((Math.abs(x) >= 6 && Math.abs(x) <= 8) || (Math.abs(x) >= 11 && Math.abs(x) <= 12))
                            && ((yy >= y + 2 && yy <= y + 4) || (yy >= y + 6 && yy <= y + 8));
                    boolean sideWin = (x == lx1 || x == lx2) && ((z >= -65 && z <= -63) || (z >= -61 && z <= -59))
                            && (yy >= y + 2 && yy <= y + 4 || yy >= y + 6 && yy <= y + 7);

                    BlockData blk;
                    if (door) blk = Palette.AIR;
                    else if (frontWin || sideWin) blk = yellowPane;
                    else if (timberPost || sidePost) blk = DARK_OAK_LOG;
                    else if (beamY) blk = (z == lz1 || z == lz2) ? DARK_OAK_LOG_X : DARK_OAK_LOG_Z;
                    else if (yy <= y + 2) blk = (yy == y + 1) ? DEEPSLATE_BRICKS : Palette.STONE_BRICKS;
                    else blk = (yy % 2 == 0) ? PALE_OAK : CALCITE;
                    bp.set(x, yy, z, blk);
                }
            }
        }
        // Front festive window flower-boxes & warm exterior lanterns
        for (int wx : new int[]{-12, -11, -8, -7, -6, 6, 7, 8, 11, 12}) {
            bp.set(wx, y + 1, lz2 + 1, Palette.SPRUCE_LEAVES);
            if (Math.abs(wx) == 7 || Math.abs(wx) == 11) bp.set(wx, y + 2, lz2 + 1, Palette.LANTERN);
        }

        // 7. Grand Entrance Portico framing the floating TNT Run sign at (0.5, DECK+5.2, -52.5)
        // Portico pillars at x = -4, +4, z = -52; eaves arch at y+8..y+10 (completely clear of sign at y+5.2!)
        for (int px : new int[]{-4, 4}) {
            for (int yy = y + 1; yy <= y + 8; yy++) bp.set(px, yy, -52, DARK_OAK_LOG);
            bp.set(px, y + 1, -51, deepWall);
            bp.set(px, y + 2, -51, Palette.LANTERN);
            bp.set(px, y + 7, -53, DARK_OAK_LOG_Z);
        }
        for (int x = -5; x <= 5; x++) {
            int archY = y + 8 + (int) Math.round(Math.max(0, 2.5 - Math.abs(x) * 0.55));
            bp.set(x, archY, -52, (Math.abs(x) == 0) ? Palette.GOLD : Palette.DARK_OAK_PLANKS);
            bp.set(x, archY + 1, -52, SNOW);
            if (Math.abs(x) <= 3) bp.set(x, y + 8, -53, Palette.SPRUCE_LEAVES);
        }
        bp.set(0, y + 9, -51, Palette.GOLD);
        bp.set(0, y + 10, -51, Palette.OCHRE_FROGLIGHT);
        bp.set(-3, y + 7, -52, Palette.HANGING_LANTERN);
        bp.set(3, y + 7, -52, Palette.HANGING_LANTERN);

        // 8. Steep Overhanging Snowy Alpine Gable Roof + Oxidized Copper Eaves + Exposed Rafters
        for (int i = 0; i <= 9; i++) {
            int za = lz1 - 1 + i, zb = lz2 + 1 - i;
            for (int x = lx1 - 1; x <= lx2 + 1; x++) {
                if (za < zb) {
                    boolean trim = (i == 0 || x == lx1 - 1 || x == lx2 + 1);
                    String st = trim ? "dark_oak_stairs" : "smooth_quartz_stairs";
                    bp.set(x, top + 1 + i, za, Palette.stairs(st, Dir.SOUTH, false));
                    bp.set(x, top + 1 + i, zb, Palette.stairs(st, Dir.NORTH, false));
                } else if (za == zb) {
                    bp.set(x, top + 1 + i, za, (Math.floorMod(x, 3) == 0) ? OXIDIZED_COPPER : SNOW);
                    bp.set(x, top + 2 + i, za, Palette.snowLayer(2));
                }
                if (x == lx1 || x == lx2) {
                    for (int gz = za + 1; gz < zb; gz++) {
                        boolean gableWin = (i >= 2 && i <= 4 && Math.abs(gz - (-62)) <= 1);
                        bp.set(x, top + 1 + i, gz, gableWin ? Palette.YELLOW_GLASS : Palette.SPRUCE_PLANKS);
                    }
                }
            }
        }
        // Exposed dark-oak interior rafters & grand hanging golden chandelier!
        for (int rx : new int[]{-9, -4, 4, 9}) {
            for (int z = lz1 + 1; z <= lz2 - 1; z++) bp.set(rx, top, z, DARK_OAK_LOG_Z);
        }
        // Grand Chandelier at (0, y+6..y+12, -62)
        for (int cy = y + 9; cy <= top + 7; cy++) bp.set(0, cy, -62, Palette.CHAIN);
        bp.set(0, y + 8, -62, Palette.GOLD);
        bp.set(0, y + 7, -62, Palette.OCHRE_FROGLIGHT);
        for (Dir d : Dir.values()) {
            bp.set(d.dx, y + 8, -62 + d.dz, Palette.DARK_OAK_FENCE);
            bp.set(d.dx * 2, y + 8, -62 + d.dz * 2, Palette.GOLD);
            bp.set(d.dx * 2, y + 7, -62 + d.dz * 2, Palette.HANGING_LANTERN);
            bp.set(d.dx * 2, y + 9, -62 + d.dz * 2, Palette.LANTERN);
        }

        // 9. Monumental Stone-Brick Hearth Fireplace (x -4..4, z -69) & Tall Smoking Chimney
        for (int x = -4; x <= 4; x++) {
            for (int yy = y + 1; yy <= y + 6; yy++) {
                boolean firebox = Math.abs(x) <= 2 && yy <= y + 3;
                boolean mantle = yy == y + 4;
                BlockData m = firebox ? Palette.AIR
                        : mantle ? CHISELED_TUFF
                        : (Math.abs(x) == 4 ? DEEPSLATE_BRICKS : Palette.STONE_BRICKS);
                bp.set(x, yy, lz1 + 1, m);
            }
        }
        bp.set(-1, y + 1, lz1 + 1, Palette.CAMPFIRE);
        bp.set(0, y + 1, lz1 + 1, Palette.CAMPFIRE);
        bp.set(1, y + 1, lz1 + 1, Palette.CAMPFIRE);
        bp.set(0, y + 5, lz1 + 2, Palette.GOLD);
        bp.set(-2, y + 5, lz1 + 2, Palette.LANTERN);
        bp.set(2, y + 5, lz1 + 2, Palette.LANTERN);
        for (int yy = y + 1; yy <= top + 13; yy++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (Math.abs(dx) == 2 && yy > top + 6) continue;
                bp.set(dx, yy, lz1, (yy % 5 == 0) ? TUFF_BRICKS : Palette.STONE_BRICKS);
            }
        }
        bp.set(0, top + 14, lz1, Palette.CAMPFIRE);

        // 10. Grand 9-Block Indoor Decorated Christmas Tree (west hall: -9, y+1, -62) + Presents
        int tx = -9, tz = -62;
        for (int dy = 1; dy <= 7; dy++) bp.set(tx, y + dy, tz, Palette.SPRUCE_LOG);
        for (int dy = 2; dy <= 7; dy++) {
            int rad = (dy <= 3) ? 2 : (dy <= 5 ? 1 : 0);
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    if (dx == 0 && dz == 0 && dy < 7) continue;
                    if (Math.abs(dx) + Math.abs(dz) > rad + (dy == 2 ? 1 : 0)) continue;
                    boolean orn = (Math.abs(dx) == rad || Math.abs(dz) == rad) && ((dx + dz + dy) % 3 == 0);
                    BlockData b = orn ? ((dy % 2 == 0) ? Palette.RED : Palette.GOLD) : Palette.SPRUCE_LEAVES;
                    bp.set(tx + dx, y + dy, tz + dz, b);
                }
            }
        }
        bp.set(tx, y + 8, tz, Palette.GOLD);
        bp.set(tx, y + 9, tz, Palette.OCHRE_FROGLIGHT);
        bp.set(tx - 2, y + 1, tz + 2, Palette.RED);
        bp.set(tx - 1, y + 1, tz + 2, Palette.GREEN);
        bp.set(tx + 2, y + 1, tz + 1, LIGHT_BLUE_CONCRETE);
        bp.set(tx + 2, y + 2, tz + 1, Palette.GOLD);

        // 11. Cozy Bookshelf & Trophy Reading Alcove (east hall: x +8..+13, z -66..-58)
        for (int z = -66; z <= -58; z++) {
            for (int yy = y + 1; yy <= y + 4; yy++) {
                if (z >= -65 && z <= -63 && yy >= y + 2) continue; // keep side window clear!
                if (z >= -61 && z <= -59 && yy >= y + 2) continue;
                bp.set(13, yy, z, (yy == y + 4) ? spruceSlab : Palette.of(Material.BOOKSHELF));
            }
        }
        for (int x = 8; x <= 11; x++) {
            for (int z = -64; z <= -60; z++) {
                bp.set(x, y + 1, z, (x == 8 || x == 11 || z == -64 || z == -60) ? goldCarpet : redCarpet);
            }
        }
        bp.set(9, y + 1, -62, Palette.DARK_OAK_FENCE);
        bp.set(9, y + 2, -62, Palette.LANTERN);
        bp.set(11, y + 1, -63, Palette.stairs("spruce_stairs", Dir.EAST, false));
        bp.set(11, y + 1, -61, Palette.stairs("spruce_stairs", Dir.EAST, false));
        // Warm invisible fill lights so interior & wings glow evenly
        bp.set(-9, y + 6, -59, Palette.LIGHT);
        bp.set(9, y + 6, -59, Palette.LIGHT);
        bp.set(0, y + 5, -56, Palette.LIGHT);
        bp.set(-12, y + 4, -45, Palette.LIGHT);
        bp.set(12, y + 4, -45, Palette.LIGHT);
    }

    private static BlockData STONE_BRICKS_OR_QUARTZ(int x) {
        return Math.abs(x) == 4 ? CHISELED_QUARTZ : Palette.STONE_BRICKS;
    }

    // =====================================================================================
    // South Landmark: Grand Santa's Workshop Facade + North Pole Clock Tower
    // =====================================================================================

    private static void southWorkshopAndClockTower(Blueprint bp) {
        int baseY = 84;
        // Grand Workshop Hall (x -16..10, z 54..72, facing north onto arena)
        int x1 = -16, x2 = 10, z1 = 54, z2 = 72, top = baseY + 14;
        bp.fill(x1, baseY - 2, z1, x2, baseY, z2, Palette.STONE_BRICKS);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean wall = x == x1 || x == x2 || z == z1 || z == z2;
                if (!wall) continue;
                for (int y = baseY + 1; y <= top; y++) {
                    boolean timber = (x == x1 || x == x2 || (x - x1) % 6 == 0) || y == baseY + 7 || y == top;
                    boolean win = z == z1 && !timber && (y >= baseY + 3 && y <= baseY + 5 || y >= baseY + 9 && y <= baseY + 12)
                            && Math.floorMod(x - x1, 6) >= 2 && Math.floorMod(x - x1, 6) <= 4;
                    BlockData blk = win ? Palette.YELLOW_GLASS
                            : timber ? DARK_OAK_LOG
                            : y <= baseY + 2 ? Palette.STONE_BRICKS
                            : y <= baseY + 7 ? Palette.BRICKS : PALE_OAK;
                    bp.set(x, y, z, blk);
                    if (win) bp.set(x, y, z + 1, Palette.OCHRE_FROGLIGHT);
                }
            }
        }
        // Steep copper & snow gabled roof (ridge along X)
        for (int i = 0; i <= 10; i++) {
            int za = z1 - 1 + i, zb = z2 + 1 - i;
            for (int x = x1 - 1; x <= x2 + 1; x++) {
                if (za < zb) {
                    bp.set(x, top + 1 + i, za, i == 0 ? COPPER : (i % 3 == 0 ? SNOW : OXIDIZED_COPPER));
                    bp.set(x, top + 1 + i, zb, i == 0 ? COPPER : (i % 3 == 0 ? SNOW : OXIDIZED_COPPER));
                } else if (za == zb) {
                    bp.set(x, top + 1 + i, za, SNOW);
                }
                if (x == x1 || x == x2) {
                    for (int gz = za + 1; gz < zb; gz++) bp.set(x, top + 1 + i, gz, PALE_OAK);
                }
            }
        }

        // Tall North Pole Clock Tower attached on the east side (x 11..21, z 52..62, rising to y=132!)
        int tx1 = 11, tx2 = 21, tz1 = 52, tz2 = 62, tTop = baseY + 32;
        for (int x = tx1; x <= tx2; x++) {
            for (int z = tz1; z <= tz2; z++) {
                boolean wall = x == tx1 || x == tx2 || z == tz1 || z == tz2;
                if (!wall) continue;
                for (int y = baseY - 2; y <= tTop; y++) {
                    boolean corner = (x == tx1 || x == tx2) && (z == tz1 || z == tz2);
                    bp.set(x, y, z, corner ? Palette.STONE_BRICKS : y % 8 == 0 ? TUFF_BRICKS : Palette.BRICKS);
                }
            }
        }
        // Glowing Clock Face on the north face of the clock tower (facing the arena & lobby!)
        int clkX = 16, clkY = tTop - 6;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                double d = Math.hypot(dx, dy);
                if (d > 3.5) continue;
                BlockData blk = d > 2.6 ? Palette.GOLD
                        : (dx == 0 && dy >= 0 && dy <= 2) || (dy == 0 && dx >= 0 && dx <= 2) ? Palette.BLACK
                        : Palette.OCHRE_FROGLIGHT;
                bp.set(clkX + dx, clkY + dy, tz1, blk);
            }
        }
        // Tapered oxidized-copper clock tower spire + golden finial
        for (int dy = 1; dy <= 15; dy++) {
            double r = Math.max(0.5, 5.5 * (1.0 - dy / 15.0));
            Shapes.disc(bp, clkX, tTop + dy, 57, r, dy % 4 == 0 ? SNOW : OXIDIZED_COPPER);
        }
        bp.set(clkX, tTop + 16, 57, Palette.GOLD);
        bp.set(clkX, tTop + 17, 57, Palette.END_ROD_UP);

        // Grand glowing Rose Window mandala centered on the North Workshop facade (-3, baseY+11, z1)
        int rwX = -3, rwY = baseY + 11;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4; dy <= 4; dy++) {
                double d = Math.hypot(dx, dy);
                if (d > 4.2) continue;
                BlockData blk;
                if (d > 3.3) blk = Palette.GOLD;
                else if (Math.abs(dx) <= 1 && Math.abs(dy) <= 1) blk = Palette.OCHRE_FROGLIGHT;
                else if (dx == 0 || dy == 0 || Math.abs(dx) == Math.abs(dy)) blk = Palette.of(Material.RED_STAINED_GLASS);
                else blk = Palette.of(Material.LIGHT_BLUE_STAINED_GLASS);
                bp.set(rwX + dx, rwY + dy, z1, blk);
                bp.set(rwX + dx, rwY + dy, z1 + 1, Palette.OCHRE_FROGLIGHT);
            }
        }
        // Flanking west workshop turret with copper dome (x -20..-15, z 52..57)
        for (int x = -20; x <= -15; x++) {
            for (int z = 52; z <= 57; z++) {
                boolean wall = x == -20 || x == -15 || z == 52 || z == 57;
                if (!wall) continue;
                for (int y = baseY - 2; y <= baseY + 20; y++) {
                    boolean corner = (x == -20 || x == -15) && (z == 52 || z == 57);
                    bp.set(x, y, z, corner ? Palette.STONE_BRICKS : (y == baseY + 15 && !corner) ? Palette.YELLOW_GLASS : Palette.BRICKS);
                }
            }
        }
        for (int dy = 1; dy <= 9; dy++) {
            double r = Math.max(0.5, 3.6 * (1.0 - dy / 9.5));
            Shapes.disc(bp, -17, baseY + 20 + dy, 54, r, dy % 3 == 0 ? SNOW : OXIDIZED_COPPER);
        }
        bp.set(-17, baseY + 30, 54, Palette.GOLD);
        // Oversized Christmas gifts & twin peppermint candy canes framing the Workshop courtyard!
        Decor.present(bp, -11, baseY + 1, 48, 4, 4, 4, Material.RED_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(bp, 4, baseY + 1, 48, 4, 3, 4, Material.GREEN_CONCRETE, Material.WHITE_CONCRETE);
        Decor.present(bp, -5, baseY + 1, 47, 3, 3, 3, Material.LIGHT_BLUE_CONCRETE, Material.GOLD_BLOCK);
        for (int cx : new int[]{-14, 9}) {
            for (int dy = 1; dy <= 11; dy++) {
                bp.set(cx, baseY + dy, 51, ((dy / 2) % 2 == 0) ? Palette.RED : WHITE_CONCRETE);
            }
            bp.set(cx, baseY + 12, 50, Palette.RED);
            bp.set(cx, baseY + 12, 49, WHITE_CONCRETE);
            bp.set(cx, baseY + 11, 49, Palette.RED);
            bp.set(cx, baseY + 10, 49, Palette.HANGING_LANTERN);
        }
    }

    // =====================================================================================
    // East Landmark: Sleigh Launch Ramp with Reindeer (x +44..+74, z -6..+6, y 94..106)
    // =====================================================================================

    private static void eastSleighRamp(Blueprint bp) {
        // Sloping timber & snow launch ramp curving downward toward the arena (east -> west)
        for (int x = 44; x <= 72; x++) {
            double t = (x - 44) / 28.0;
            int ry = 94 + (int) Math.round(t * t * 12.0);
            for (int z = -4; z <= 4; z++) {
                boolean rail = Math.abs(z) == 4;
                bp.set(x, ry, z, rail ? Palette.STRIPPED_SPRUCE_LOG : SNOW);
                bp.set(x, ry - 1, z, Palette.SPRUCE_PLANKS);
                if (rail && x % 4 == 0) {
                    for (int yy = ry - 8; yy < ry; yy++) bp.set(x, yy, z, DARK_OAK_LOG);
                    bp.set(x, ry + 1, z, Palette.SPRUCE_FENCE);
                    bp.set(x, ry + 2, z, Palette.LANTERN);
                }
            }
        }
        // Grand sculpted Red & Gold Santa Sleigh loaded with glowing gifts (x 58..68)
        int sy = 98;
        for (int x = 58; x <= 68; x++) {
            int curl = (x == 58) ? 1 : 0;
            bp.set(x, sy + curl, -2, Palette.GOLD);
            bp.set(x, sy + curl, 2, Palette.GOLD);
            for (int z = -2; z <= 2; z++) {
                bp.set(x, sy + 1, z, Palette.RED);
                if (Math.abs(z) == 2 || x == 68) bp.set(x, sy + 2, z, x == 68 ? Palette.GOLD : Palette.RED);
                if (x == 68 && Math.abs(z) <= 1) bp.set(x, sy + 3, z, Palette.GOLD);
            }
        }
        Decor.present(bp, 61, sy + 2, -1, 3, 3, 3, Material.GREEN_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(bp, 64, sy + 2, -1, 3, 2, 3, Material.LIGHT_BLUE_CONCRETE, Material.WHITE_CONCRETE);
        // Full 6-reindeer flying team climbing upward along the sky launch arc (x 41..56, strictly >= 38!)
        int[][] teams = {{53, 96}, {47, 98}, {41, 101}};
        for (int ti = 0; ti < teams.length; ti++) {
            int rx = teams[ti][0], ry = teams[ti][1];
            boolean lead = (ti == teams.length - 1);
            for (int rz : new int[]{-2, 2}) {
                bp.set(rx, ry, rz, Palette.SPRUCE_FENCE);
                bp.set(rx + 3, ry, rz, Palette.SPRUCE_FENCE);
                for (int x = rx; x <= rx + 3; x++) bp.set(x, ry + 1, rz, Palette.BROWN_TERRACOTTA);
                bp.set(rx - 1, ry + 2, rz, Palette.BROWN_TERRACOTTA);
                bp.set(rx - 2, ry + 2, rz, (lead && rz == -2) ? Palette.RED : Palette.BLACK);
                if (lead && rz == -2) bp.set(rx - 2, ry + 3, rz, Palette.OCHRE_FROGLIGHT); // Rudolph glow!
                bp.set(rx - 1, ry + 3, rz, Palette.DARK_OAK_FENCE);
                // Glowing golden harness reins linking back to sleigh
                bp.set(rx + 4, ry + 1, rz, Palette.END_ROD_UP);
            }
        }
        // Frosted crystalline launch archway framing the end of the ramp at x = 44
        for (int z = -5; z <= 5; z++) {
            int archY = 104 + (int) Math.round(3.5 * Math.cos(z / 5.0 * Math.PI / 2));
            bp.set(44, archY, z, (Math.abs(z) % 2 == 0) ? Palette.BLUE_ICE : SMOOTH_QUARTZ);
            if (Math.abs(z) == 5) {
                for (int y = 94; y <= archY; y++) bp.set(44, y, z, Palette.PACKED_ICE);
            }
            if (z == 0) bp.set(44, archY - 1, 0, Palette.HANGING_LANTERN);
        }
    }

    // =====================================================================================
    // West Landmark: Holiday Express Toy Train on Arched Stone Viaduct (x -62..-48, z -30..+30)
    // =====================================================================================

    private static void westTrainViaduct(Blueprint bp) {
        int vy = 90;
        // Gently curving stone-brick arched viaduct along the west cliff face
        for (int z = -30; z <= 30; z++) {
            int vx = -54 - (int) Math.round(Math.cos(z * 0.045) * 6.0);
            for (int dx = -2; dx <= 2; dx++) {
                boolean parapet = Math.abs(dx) == 2;
                bp.set(vx + dx, vy, z, parapet ? Palette.STONE_BRICKS : DEEPSLATE_TILES);
                bp.set(vx + dx, vy - 1, z, TUFF_BRICKS);
                if (parapet) {
                    bp.set(vx + dx, vy + 1, z, Math.floorMod(z, 6) == 0 ? Palette.LANTERN : Palette.of(Material.STONE_BRICK_WALL));
                }
            }
            // Stone bridge piers & curved semi-circular masonry arches between piers!
            int mod = Math.floorMod(z, 10);
            int archDrop = (mod == 0) ? 16 : (int) Math.round(6.5 * (1.0 - Math.sin((mod / 10.0) * Math.PI)));
            for (int y = vy - archDrop; y < vy; y++) {
                for (int dx = -2; dx <= 2; dx++) {
                    if (mod == 0 || Math.abs(dx) == 2 || y >= vy - 2) {
                        bp.set(vx + dx, y, z, (y % 4 == 0) ? TUFF_BRICKS : Palette.STONE_BRICKS);
                    }
                }
            }
        }
        // Festive Steam Locomotive & Three Glowing Carriages crossing the viaduct (z -14..+18)
        for (int z = -14; z <= -6; z++) {
            int vx = -54 - (int) Math.round(Math.cos(z * 0.045) * 6.0);
            for (int dx = -1; dx <= 1; dx++) {
                bp.set(vx + dx, vy + 1, z, (Math.abs(dx) == 1 && (z == -13 || z == -10 || z == -7)) ? Palette.GOLD : Palette.BLACK);
                bp.set(vx + dx, vy + 2, z, z == -14 ? Palette.GOLD : Palette.RED);
                if (z >= -9) bp.set(vx + dx, vy + 3, z, dx == 0 ? Palette.YELLOW_GLASS : Palette.RED);
                if (z >= -9) bp.set(vx + dx, vy + 4, z, SNOW);
            }
            if (z == -14) bp.set(vx, vy + 2, z - 1, Palette.OCHRE_FROGLIGHT); // glowing headlight!
            if (z == -12) {
                bp.set(vx, vy + 3, z, Palette.BLACK);
                bp.set(vx, vy + 4, z, Palette.GOLD);
                bp.set(vx, vy + 5, z, Palette.BLACK);
                // 3-puff billowing steam cloud trailing behind!
                Shapes.sphere(bp, vx, vy + 7, z + 2, 1.8, Palette.of(Material.WHITE_STAINED_GLASS), false);
                Shapes.sphere(bp, vx, vy + 9, z + 5, 2.2, Palette.of(Material.WHITE_STAINED_GLASS), false);
                Shapes.sphere(bp, vx, vy + 11, z + 9, 1.7, Palette.of(Material.WHITE_STAINED_GLASS), false);
            }
        }
        BlockData[] carCols = {Palette.GREEN, Palette.of(Material.BLUE_CONCRETE), Palette.RED};
        for (int car = 0; car < 3; car++) {
            int zStart = -4 + car * 8;
            BlockData col = carCols[car];
            for (int z = zStart; z <= zStart + 6; z++) {
                int vx = -54 - (int) Math.round(Math.cos(z * 0.045) * 6.0);
                for (int dx = -1; dx <= 1; dx++) {
                    bp.set(vx + dx, vy + 1, z, (Math.abs(dx) == 1 && (z == zStart + 1 || z == zStart + 5)) ? Palette.GOLD : Palette.DARK_OAK_PLANKS);
                    bp.set(vx + dx, vy + 2, z, (Math.abs(dx) == 1 && (z == zStart + 2 || z == zStart + 4)) ? Palette.OCHRE_FROGLIGHT : col);
                    bp.set(vx + dx, vy + 3, z, (Math.abs(dx) == 1) ? Palette.GOLD : col);
                    if (dx == 0) bp.set(vx, vy + 4, z, SNOW);
                }
            }
        }
    }

    // =====================================================================================
    // Asymmetric Organic Pine Groves & Warm Real Lanterns (NO cube string-light clutter!)
    // =====================================================================================

    private static void clusteredForestAndLanterns(Blueprint bp) {
        // Hero grand Christmas tree beside the Workshop courtyard (south-west of workshop)
        organicTree(bp, -24, 85, 58, 30, SEED + 700);
        // Clustered alpine pines around the crater ridges (varied heights 11..24, never uniform ring!)
        int[][] groves = {
                {-34, -44, 18}, {-44, -36, 15}, {-28, -54, 14},
                {30, -44, 19}, {42, -38, 16}, {36, -52, 13},
                {46, 32, 22}, {54, 42, 17}, {38, 48, 15},
                {-42, 36, 20}, {-52, 44, 16}, {-36, 52, 14},
                {64, -26, 21}, {70, 22, 18}, {-68, -28, 17}, {-68, 28, 20}
        };
        for (int i = 0; i < groves.length; i++) {
            int gx = groves[i][0], gz = groves[i][1], gh = groves[i][2];
            double h = cliffTopHeight(gx, gz);
            if (Double.isNaN(h)) continue;
            organicTree(bp, gx, (int) Math.round(h) + 1, gz, gh, SEED + 800 + i);
        }
        // Subtle warm lanterns on stone cliff brackets along the inner crater rim (no giant candy poles!)
        for (int k = 0; k < 24; k++) {
            double a = k * 2 * Math.PI / 24.0;
            if (Math.abs(Math.sin(a) + 1.0) < 0.25) continue; // skip lobby front
            double ri = innerRadiusAt(a) + 1.5;
            int lx = (int) Math.round(Math.cos(a) * ri), lz = (int) Math.round(Math.sin(a) * ri);
            if (Math.hypot(lx, lz) < 37.5) continue;
            int ly = 72 + (k % 3) * 10;
            bp.set(lx, ly + 1, lz, Palette.SPRUCE_FENCE);
            bp.set(lx, ly, lz, Palette.HANGING_LANTERN);
        }
    }

    private static void organicTree(Blueprint bp, int x, int y, int z, int height, long seed) {
        int h = Math.max(10, height);
        int leafStart = y + Math.max(2, h / 5);
        int top = y + h;
        for (int dy = 0; dy <= h - 2; dy++) {
            bp.set(x, y + dy, z, Palette.SPRUCE_LOG);
            if (h >= 20 && dy < h / 3) {
                for (Dir d : Dir.values()) bp.set(x + d.dx, y + dy, z + d.dz, Palette.SPRUCE_WOOD);
            }
        }
        double maxR = Math.max(2.8, h * 0.31);
        int tiers = Math.max(3, h / 4);
        for (int yy = leafStart; yy <= top; yy++) {
            double t = (yy - leafStart) / (double) Math.max(1, top - leafStart);
            double tierWave = 0.65 + 0.35 * (1.0 - ((t * tiers) % 1.0));
            double rr = t > 0.94 ? 0.4 : maxR * Math.pow(1.0 - t, 0.85) * tierWave + 0.6;
            int ir = (int) Math.ceil(rr) + 1;
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    double dist = Math.hypot(dx, dz);
                    if (dist <= rr + Math.cos(Math.atan2(dz, dx) * 5 + yy * 0.4) * 0.4) {
                        if (dx == 0 && dz == 0 && yy < top - 1) continue;
                        BlockData lf = Shapes.noise2(seed, x + dx, z + dz + yy, 3.5) < 0.32
                                ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES;
                        bp.set(x + dx, yy, z + dz, lf);
                        if (!bp.solid(x + dx, yy + 1, z + dz) && dist > rr * 0.45
                                && Shapes.noise2(seed + 5, x + dx, z + dz, 3.0) > 0.44) {
                            bp.set(x + dx, yy + 1, z + dz, Palette.snowLayer(2));
                        }
                    }
                }
            }
        }
        if (h >= 24) {
            bp.set(x, top + 1, z, Palette.GOLD);
            bp.set(x, top + 2, z, Palette.OCHRE_FROGLIGHT);
            bp.set(x, top + 3, z, Palette.END_ROD_UP);
            // Glowing ornament garlands tucked along the Hero Christmas Tree boughs
            BlockData[] orn = {Palette.RED, Palette.GOLD, LIGHT_BLUE_CONCRETE};
            for (int k = 0; k < 12; k++) {
                double a = k * 1.35 + seed;
                int oy = leafStart + 3 + (k * (h - 6)) / 12;
                double t = (oy - leafStart) / (double) Math.max(1, top - leafStart);
                double rr = Math.max(1.8, maxR * Math.pow(1.0 - t, 0.85) * 0.92);
                int ox = x + (int) Math.round(Math.cos(a) * rr);
                int oz = z + (int) Math.round(Math.sin(a) * rr);
                bp.set(ox, oy, oz, orn[k % orn.length]);
                bp.set(ox, oy - 1, oz, Palette.HANGING_LANTERN);
            }
        }
    }

    /**
     * Sweeping glowing Northern Lights aurora ribbons & floating Bethlehem Sky-Star high overhead
     * (y 142..162, strictly above the arena & lobby so they frame the sky without blocking play).
     */
    private static void auroraAndSkyCrown(Blueprint bp) {
        // Grand floating 3D Star of Bethlehem at (0, 150, 0)
        int sy = 150;
        bp.set(0, sy, 0, Palette.OCHRE_FROGLIGHT);
        for (int r = 1; r <= 5; r++) {
            BlockData m = (r <= 2) ? Palette.GOLD : (r <= 4 ? Palette.OCHRE_FROGLIGHT : Palette.END_ROD_UP);
            bp.set(r, sy, 0, m); bp.set(-r, sy, 0, m);
            bp.set(0, sy, r, m); bp.set(0, sy, -r, m);
            bp.set(0, sy + r, 0, m); bp.set(0, sy - r, 0, m);
        }
        for (int sx : new int[]{-2, 2}) {
            for (int sz : new int[]{-2, 2}) {
                bp.set(sx, sy, sz, Palette.GOLD);
                bp.set(sx, sy + 2, sz, Palette.END_ROD_UP);
                bp.set(sx, sy - 2, sz, Palette.END_ROD_UP);
            }
        }
        // Two sinuous Aurora Borealis glass-and-starlight ribbons sweeping high across the crater sky!
        BlockData[] rib1 = {
                Palette.of(Material.CYAN_STAINED_GLASS),
                Palette.of(Material.LIME_STAINED_GLASS),
                Palette.of(Material.LIGHT_BLUE_STAINED_GLASS)
        };
        BlockData[] rib2 = {
                Palette.of(Material.MAGENTA_STAINED_GLASS),
                Palette.of(Material.PURPLE_STAINED_GLASS),
                Palette.of(Material.LIGHT_BLUE_STAINED_GLASS)
        };
        for (int i = -46; i <= 46; i++) {
            double t = i / 46.0;
            int ax1 = i;
            int az1 = (int) Math.round(Math.sin(t * Math.PI * 1.4) * 26.0 - 10.0);
            int ay1 = 152 + (int) Math.round(Math.cos(t * Math.PI) * 5.0);
            for (int dy = 0; dy < 5; dy++) {
                BlockData b = (dy == 2 && Math.floorMod(i, 9) == 0)
                        ? Palette.of(Material.PEARLESCENT_FROGLIGHT) : rib1[dy % rib1.length];
                bp.set(ax1, ay1 + dy, az1, b);
            }
            int ax2 = (int) Math.round(Math.cos(t * Math.PI * 1.2) * 30.0 + 8.0);
            int az2 = i;
            int ay2 = 156 + (int) Math.round(Math.sin(t * Math.PI) * 4.0);
            for (int dy = 0; dy < 4; dy++) {
                BlockData b = (dy == 1 && Math.floorMod(i, 11) == 0)
                        ? Palette.SEA_LANTERN : rib2[dy % rib2.length];
                bp.set(ax2, ay2 + dy, az2, b);
            }
        }
    }

    /** Clean even play lighting between the 5 floors so every floor is crisp and readable. */
    private static void betweenFloorLights(Blueprint bp) {
        for (int f = 1; f < FLOORS; f++) {
            int y = FLOOR_Y[f] + 5;
            for (int x = -28; x <= 28; x += 7) {
                for (int z = -28; z <= 28; z += 7) {
                    if (inFloor(f, x, z)) bp.set(x, y, z, Palette.LIGHT);
                }
            }
        }
    }
}
