package net.petsmc.xmas.games.sneak;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The rebuilt Christmas Eve village of Santa's Sneak (MAP_VERSION = 5, pure computation off-thread).
 * <p>Features a curving cobblestone street with stone curbs, staggered houses with varied heights and
 * architectural massing (dormers, bay windows, cross-gables, jettied eaves, shaped snow roofs and
 * icicles), four landmark buildings (Clock-Tower Church, Holly-Bough Inn, Santa's Workshop, Reindeer
 * Stable), in-world rooftop bridges (rope suspension, arched stone bridge, braced timber skywalks — no
 * street candy pillars), partitioned interiors with 2-block cover in every house, moody warm-window
 * night lighting, and a hollow alpine mountain &amp; North Pole silhouette backdrop.
 */
final class SneakVillage {

    private SneakVillage() {
    }

    static final long SEED = 0x5A47A5EEL;
    /** Ground block y (house floors and watcher lanes stay flat at G = 64). */
    static final int G = 64;
    /** Fenced village perimeter. */
    static final int IX = 38, IZ0 = -60, IZ1 = 56;
    /** Outer terrain + hollow mountain backdrop extents (well inside 256-block grid cell). */
    static final int OX = 68, OZ0 = -80, OZ1 = 76;
    /** Instance spacing (blocks) on a 2-column grid. */
    static final int SPACING = 256;
    /** Santa's hill plateau: height above G, rectangle. */
    static final int PLATEAU = 13, PX = 16, PZ0 = -60, PZ1 = -40;
    /** Start next to the sleigh: x, y, z, yaw. */
    static final double[] START = {0.5, G + PLATEAU + 1, -47.5, 0};
    /** Middle of the village (fireworks). */
    static final double[] CENTRE = {0.5, G + 1, -2.5};
    /** Village square centre Z (focal tree &amp; church plaza). */
    static final int SQ_Z = 34;

    // --------------------------------------------------------------------------------- houses

    private static SneakHouse.WatcherSpec kid(String name, double speed, double doze, int[][] path) {
        return new SneakHouse.WatcherSpec(name, true, speed, doze, path);
    }

    private static SneakHouse.WatcherSpec parent(String name, double speed, double doze, int[][] path) {
        return new SneakHouse.WatcherSpec(name, false, speed, doze, path);
    }

    /**
     * Six staggered houses along the curving street, each with varied setback, ridge/chimney height,
     * partitioned interior, 2-block-tall cover (all 6 houses!), and retuned watcher lanes.
     */
    static final List<SneakHouse> HOUSES = List.of(
            // House 1: The Hollys (West, set slightly back, ridge 76, chimney 75)
            new SneakHouse(0, -13, -25, Dir.EAST, 11, false, 0, 76, 75, List.of(
                    kid("sleepy-kid", 0.6, 0.55, new int[][]{{1, 4, 70}, {1, 7, 50}, {4, 7, 70}, {1, 7, 50}}))),
            // House 2: The Frosts (East, shifted south +2, ridge 78, chimney 77) — retuned around (3,5) cover!
            new SneakHouse(1, 13, -23, Dir.WEST, 11, true, 1, 78, 77, List.of(
                    kid("tommy", 0.9, 0.25, new int[][]{{1, 3, 40}, {1, 7, 30}, {7, 7, 40}, {1, 7, 30}}))),
            // House 3: The Pines (West, pushed forward to street bend, ridge 77, chimney 76)
            new SneakHouse(2, -11, -6, Dir.EAST, 13, true, 2, 77, 76, List.of(
                    kid("little-sue", 0.8, 0.3, new int[][]{{2, 7, 40}, {9, 7, 40}}),
                    kid("billy", 0.6, 0.45, new int[][]{{7, 3, 60}, {10, 3, 60}}))),
            // House 4: The Jollys (East, set back with courtyard, tall bakery roof ridge 79, chimney 77)
            new SneakHouse(3, 15, -4, Dir.WEST, 13, false, 3, 79, 77, List.of(
                    kid("jimmy", 1.0, 0.2, new int[][]{{2, 3, 30}, {2, 7, 30}, {9, 7, 30}, {2, 7, 30}}),
                    kid("rosie", 0.8, 0.3, new int[][]{{7, 3, 50}, {10, 3, 50}}))),
            // House 5: The Snows (West, set back overlooking bend, ridge 78, chimney 76)
            new SneakHouse(4, -15, 14, Dir.EAST, 15, false, 4, 78, 76, List.of(
                    kid("noah", 0.9, 0.25, new int[][]{{2, 3, 40}, {2, 7, 40}, {11, 7, 40}, {2, 7, 40}}),
                    parent("dad", 0.85, 0.15, new int[][]{{8, 3, 70}, {12, 3, 70}}))),
            // House 6: The Merrys (East, pushed forward toward square, ridge 77, chimney 75)
            new SneakHouse(5, 11, 16, Dir.WEST, 15, true, 5, 77, 75, List.of(
                    kid("ellie", 1.0, 0.2, new int[][]{{2, 7, 30}, {11, 7, 30}}),
                    kid("max", 0.8, 0.3, new int[][]{{3, 4, 50}, {3, 6, 50}}),
                    parent("mum", 1.35, 0.06, new int[][]{{8, 3, 30}, {12, 3, 30}}))));

    /** Family colour of each house (chimney crown, hotbar present). */
    static final String[] FAMILY_CONCRETE = {"red_concrete", "lime_concrete", "light_blue_concrete",
            "magenta_concrete", "yellow_concrete", "orange_concrete"};

    /** Instance origin {x, z}. */
    static int[] origin(int i) {
        return new int[]{(i % 2) * SPACING, (i / 2) * SPACING};
    }

    /** Curved street centreline X at a given village-local Z (-34..+28). */
    static int streetCenterX(int z) {
        return (int) Math.round(-2.6 * Math.sin((z + 8.0) * 0.082));
    }

    // --------------------------------------------------------------------------------- styles

    private record Style(Pattern wall, String frameLog, BlockData frameBlock, boolean gingerTrim, Pattern base,
                         String roof, String roofSlab, Pattern gable, Pattern chimney, Pattern floor,
                         BlockData ceiling, String beds, String chairs) {
    }

    private static Pattern mix(long seed, String... ids) {
        List<BlockData> l = new ArrayList<>();
        for (String s : ids) l.add(Palette.of(s));
        return Pattern.random(seed, l);
    }

    private static Style style(int i) {
        Pattern stoneBase = mix(SEED + 1, "stone_bricks", "stone_bricks", "tuff_bricks", "andesite", "cracked_stone_bricks");
        return switch (i) {
            case 0 -> new Style(mix(SEED + 10, "calcite", "calcite", "white_terracotta", "smooth_quartz"),
                    "stripped_dark_oak_log", null, false, stoneBase, "dark_oak_stairs", "dark_oak_slab",
                    Pattern.of(Palette.DARK_OAK_PLANKS), mix(SEED + 11, "bricks", "bricks", "mud_bricks"),
                    mix(SEED + 12, "spruce_planks", "spruce_planks", "dark_oak_planks"), Palette.SPRUCE_PLANKS,
                    "red", "spruce_stairs");
            case 1 -> new Style(mix(SEED + 20, "spruce_planks", "spruce_planks", "stripped_spruce_wood"),
                    "stripped_dark_oak_log", null, false, stoneBase, "deepslate_tile_stairs", "deepslate_tile_slab",
                    Pattern.of(Palette.SPRUCE_PLANKS), mix(SEED + 21, "stone_bricks", "tuff_bricks", "cracked_stone_bricks"),
                    mix(SEED + 22, "pale_oak_planks", "birch_planks", "birch_planks"), Palette.of("birch_planks"),
                    "light_blue", "birch_stairs");
            case 2 -> new Style(mix(SEED + 30, "bricks", "bricks", "bricks", "mud_bricks"),
                    null, Palette.STONE_BRICKS, false, stoneBase, "deepslate_brick_stairs", "deepslate_brick_slab",
                    mix(SEED + 31, "bricks", "bricks", "mud_bricks"), mix(SEED + 32, "stone_bricks", "cracked_stone_bricks"),
                    mix(SEED + 33, "oak_planks", "oak_planks", "stripped_oak_wood"), Palette.of("oak_planks"),
                    "green", "oak_stairs");
            case 3 -> new Style(Pattern.of(Palette.BROWN_TERRACOTTA), null, Palette.of("calcite"), true,
                    mix(SEED + 40, "red_nether_bricks", "mud_bricks"), "red_nether_brick_stairs", "red_nether_brick_slab",
                    Pattern.of(Palette.BROWN_TERRACOTTA), mix(SEED + 41, "bricks", "red_nether_bricks"),
                    mix(SEED + 42, "dark_oak_planks", "spruce_planks"), Palette.DARK_OAK_PLANKS,
                    "pink", "dark_oak_stairs");
            case 4 -> new Style(mix(SEED + 50, "stone_bricks", "stone_bricks", "tuff_bricks", "andesite", "cracked_stone_bricks"),
                    "stripped_spruce_log", null, false, mix(SEED + 51, "deepslate_bricks", "tuff_bricks", "cobblestone"),
                    "spruce_stairs", "spruce_slab", Pattern.of(Palette.SPRUCE_PLANKS), mix(SEED + 52, "cobblestone", "stone_bricks"),
                    mix(SEED + 53, "spruce_planks", "spruce_planks", "stripped_spruce_wood"), Palette.SPRUCE_PLANKS,
                    "yellow", "spruce_stairs");
            default -> new Style(mix(SEED + 60, "red_terracotta", "red_terracotta", "red_terracotta", "red_nether_bricks"),
                    null, Palette.of("pale_oak_planks"), false, stoneBase, "polished_blackstone_brick_stairs", "polished_blackstone_brick_slab",
                    Pattern.of(Palette.of("red_terracotta")), mix(SEED + 61, "bricks", "stone_bricks"),
                    mix(SEED + 62, "dark_oak_planks", "dark_oak_planks", "stripped_dark_oak_wood"), Palette.DARK_OAK_PLANKS,
                    "white", "dark_oak_stairs");
        };
    }

    // --------------------------------------------------------------------------------- entry

    static Blueprint replicate(Blueprint one, int instances) {
        if (instances <= 1) return one;
        Blueprint all = new Blueprint(one.count() * instances + 64);
        for (int i = 0; i < instances; i++) {
            int[] o = origin(i);
            all.merge(one, o[0], 0, o[1]);
        }
        return all;
    }

    /** Builds one village copy at local coordinates, then resolves all connected block states. */
    static Blueprint village() {
        Blueprint bp = new Blueprint(185_000);
        groundAndBackdrop(bp);
        forest(bp);
        hillAndSleigh(bp);
        curvedStreet(bp);
        focalSquareAndChurch(bp);
        landmarks(bp);
        // Houses clear their own footprints; build before bridges & decor!
        for (SneakHouse h : HOUSES) house(bp, h, style(h.style));
        gardensAndBackRoutes(bp);
        rooftopBridges(bp);
        streetLamps(bp);
        boundaryFence(bp);
        Connect.finish(bp);
        return bp;
    }

    // --------------------------------------------------------------------------------- terrain & backdrop

    private static double n2(long seed, double x, double z, double scale) {
        return Shapes.noise2(seed, x, z, scale) * 2.0 - 1.0;
    }

    static double berm(int x, int z) {
        double dx = Math.max(0, Math.abs(x) - IX), dz = Math.max(0, Math.max(IZ0 - z, z - IZ1));
        double d = Math.hypot(dx, dz);
        if (d <= 0) return 0;
        // Hollow alpine mountain backdrop rising outside the village fence
        double h = Math.min(28.0, 0.55 * d + 0.025 * d * d);
        h += n2(SEED + 3, x, z, 11) * 5.5 * Math.min(1, d / 8.0);
        h += n2(SEED + 4, x, z, 4.5) * 2.0 * Math.min(1, d / 6.0);
        return Math.max(0, h);
    }

    static double hillH(int x, int z) {
        double dx = Math.max(0, Math.abs(x) - PX), dz = Math.max(0, Math.max(PZ0 - z, z - PZ1));
        double d = Math.hypot(dx, dz);
        if (d == 0) return PLATEAU;
        double h = PLATEAU - d * 1.65 + n2(SEED + 9, x, z, 5) * 1.4;
        return Math.max(0, h);
    }

    /** Gentle snowbank contour inside the village AWAY from houses, street, square and landmarks. */
    private static double gentleDrift(int x, int z) {
        if (Math.abs(x) <= 23 && z >= -36 && z <= 48) return 0;
        if (Math.abs(x) >= 18 && z <= -33 && z >= -52) return 0; // Workshop & Stable pads
        if (x >= 18 && z >= 25 && z <= 45) return 0; // Holly-Bough Inn pad
        if (x <= -17 && z >= 28 && z <= 46) return 0; // Frozen pond
        double d = Math.max(0, Math.min(IX - Math.abs(x), Math.min(z - IZ0, IZ1 - z)));
        double fade = Math.min(1.0, d / 5.0);
        double w = Shapes.noise2(SEED + 15, x, z, 9);
        return Math.max(0, (w - 0.55) * 4.5 * fade);
    }

    static double height(int x, int z) {
        return Math.max(Math.max(berm(x, z), hillH(x, z)), gentleDrift(x, z));
    }

    static int topY(int x, int z) {
        return G + (int) Math.floor(height(x, z));
    }

    private static void groundAndBackdrop(Blueprint bp) {
        Pattern rock = mix(SEED + 5, "stone", "andesite", "tuff", "stone", "deepslate");
        for (int x = -OX; x <= OX; x++) {
            for (int z = OZ0; z <= OZ1; z++) {
                double h = height(x, z);
                int hi = (int) Math.floor(h);
                int top = G + hi;
                // Hollow shell outside the village fence so 4 instances stay fast & lightweight!
                boolean outside = Math.abs(x) > IX + 2 || z < IZ0 - 2 || z > IZ1 + 2;
                int bottom = outside ? Math.max(G - 1, top - 3) : Math.max(G - 1, top - 5);
                if (Math.abs(x) == OX || z == OZ0 || z == OZ1) bottom = G - 1;
                double slope = Math.abs(height(x + 1, z) - height(x - 1, z))
                        + Math.abs(height(x, z + 1) - height(x, z - 1));
                boolean steep = slope > 2.2;
                for (int y = bottom; y <= top; y++) {
                    BlockData b = (y == top || (!steep && y >= top - 1))
                            ? (top >= G + 18 || y == top ? Palette.SNOW_BLOCK : Palette.of(Material.CALCITE))
                            : rock.at(x, y, z);
                    bp.set(x, y, z, b);
                }
                if (hi > 0 && hi < 24) {
                    int layers = (int) Math.round((h - hi) * 8);
                    if (layers >= 1) bp.set(x, top + 1, z, Palette.snowLayer(Math.min(7, layers)));
                } else if (hi == 0) {
                    double n = Shapes.noise2(SEED + 7, x, z, 7);
                    if (n > 0.65) bp.set(x, G + 1, z, Palette.snowLayer(n > 0.82 ? 2 : 1));
                }
            }
        }
        // Distant North Pole silhouette on the far northern ridge (z = -74, visible above the sleigh!)
        int py = topY(0, -73);
        for (int dy = 1; dy <= 18; dy++) {
            BlockData b = (dy % 2 == 0) ? Palette.RED : Palette.WHITE;
            bp.set(0, py + dy, -73, b);
            if (dy <= 6) {
                bp.set(-1, py + dy, -73, Palette.of(Material.POLISHED_DEEPSLATE));
                bp.set(1, py + dy, -73, Palette.of(Material.POLISHED_DEEPSLATE));
            }
        }
        bp.set(0, py + 19, -73, Palette.GOLD);
        bp.set(0, py + 20, -73, Palette.SEA_LANTERN);
        bp.set(-1, py + 19, -73, Palette.SEA_LANTERN);
        bp.set(1, py + 19, -73, Palette.SEA_LANTERN);
        bp.set(0, py + 21, -73, Palette.GOLD);
    }

    /** Custom leaning alpine spruce (persistent leaves, clustered snow caps). */
    static void spruce(Blueprint bp, int x, int y, int z, int h, long seed) {
        Random rnd = new Random(seed);
        double leanX = (rnd.nextDouble() - 0.5) * 0.12;
        double leanZ = (rnd.nextDouble() - 0.5) * 0.12;
        int trunkTop = y + h - 3;
        for (int yy = y; yy <= trunkTop; yy++) {
            int tx = x + (int) Math.round(leanX * (yy - y));
            int tz = z + (int) Math.round(leanZ * (yy - y));
            bp.set(tx, yy, tz, Palette.SPRUCE_LOG);
        }
        int leafBottom = y + Math.max(2, h / 5);
        int top = y + h - 1;
        double baseR = Math.max(1.7, h * 0.27);
        int tiers = Math.max(2, h / 4);
        for (int yy = leafBottom; yy <= top; yy++) {
            double t = (yy - leafBottom) / (double) Math.max(1, top - leafBottom);
            double tierPos = (t * tiers) % 1.0;
            double r = yy == top ? 0.2 : (baseR * (1 - t) + 0.4) * (1.0 - 0.34 * tierPos);
            int tx = x + (int) Math.round(leanX * (yy - y));
            int tz = z + (int) Math.round(leanZ * (yy - y));
            int ir = (int) Math.ceil(r) + 1;
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    double d = Math.hypot(dx, dz);
                    double jag = (Shapes.rand01(seed, tx + dx, yy, tz + dz) - 0.5) * 0.7;
                    if (d > r + jag && !(dx == 0 && dz == 0)) continue;
                    if (dx == 0 && dz == 0 && yy <= trunkTop) continue;
                    double q = Shapes.rand01(seed + 1, tx + dx, yy, tz + dz);
                    bp.set(tx + dx, yy, tz + dz, q < 0.22 ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES);
                    if (d > r * 0.55 && q < 0.45 && !bp.solid(tx + dx, yy + 1, tz + dz)) {
                        bp.set(tx + dx, yy + 1, tz + dz, Palette.snowLayer(2));
                    }
                }
            }
        }
    }

    private static void forest(Blueprint bp) {
        Random r = new Random(SEED + 100);
        List<int[]> pts = Shapes.scatter(r, -OX + 4, OZ0 + 6, OX - 4, OZ1 - 6, 460, 5.2);
        for (int[] p : pts) {
            int x = p[0], z = p[1];
            double dx = Math.max(0, Math.abs(x) - IX), dz = Math.max(0, Math.max(IZ0 - z, z - IZ1));
            double d = Math.hypot(dx, dz);
            if (d < 2.5 || d > 22.0) continue;
            if (Math.abs(x) < 6 && z < -62) continue; // keep North Pole spire sightline open
            int h = 8 + (int) Math.min(6, d * 0.25) + r.nextInt(4);
            spruce(bp, x, topY(x, z) + 1, z, h, r.nextLong());
        }
    }

    // --------------------------------------------------------------------------------- Santa's hill + sleigh

    private static void hillAndSleigh(Blueprint bp) {
        int top = G + PLATEAU; // 77
        // Stone-walled staircase descending from plateau to curving street
        for (int k = 0; k <= 12; k++) {
            int z = -32 - k, y = G + 1 + k;
            for (int x = -1; x <= 1; x++) {
                for (int yy = Math.max(G, y - 3); yy < y; yy++) bp.set(x, yy, z, Palette.STONE_BRICKS);
                bp.set(x, y, z, Palette.stairs("spruce_stairs", Dir.NORTH, false));
                for (int yy = y + 1; yy <= y + 5; yy++) bp.set(x, yy, z, Palette.AIR);
            }
            for (int sx : new int[]{-2, 2}) {
                int ty = Math.max(topY(sx, z), y);
                for (int yy = y - 2; yy <= ty; yy++) {
                    bp.set(sx, yy, z, yy == ty ? Palette.SNOW_BLOCK : Palette.of(Material.TUFF_BRICKS));
                }
                bp.set(sx, ty + 1, z, Palette.AIR);
                if (k % 4 == 1) {
                    bp.set(sx, ty + 1, z, Palette.of("spruce_fence"));
                    bp.set(sx, ty + 2, z, Palette.LANTERN);
                }
            }
        }
        // Plateau railings with openings for stairs (x -2..2) and rope bridges (x -14..-12 and x +12..+14)
        for (int x = -PX; x <= PX; x++) {
            bp.set(x, top + 1, PZ0, Palette.of("spruce_fence"));
            boolean open = (x >= -2 && x <= 2) || (x >= -14 && x <= -12) || (x >= 12 && x <= 14);
            if (!open) bp.set(x, top + 1, PZ1, Palette.of("spruce_fence"));
        }
        for (int z = PZ0; z <= PZ1; z++) {
            bp.set(-PX, top + 1, z, Palette.of("spruce_fence"));
            bp.set(PX, top + 1, z, Palette.of("spruce_fence"));
        }
        for (int[] p : new int[][]{{-PX, PZ0}, {PX, PZ0}, {-PX, PZ1}, {PX, PZ1},
                {-3, PZ1}, {3, PZ1}, {-11, PZ1}, {11, PZ1}, {-15, PZ1}, {15, PZ1}}) {
            bp.set(p[0], top + 1, p[1], Palette.axis("dark_oak_log", 'y'));
            bp.set(p[0], top + 2, p[1], Palette.LANTERN);
        }
        // Trodden timber plank walkway linking sleigh -> stairs -> both rope bridge heads (-13 & +13)
        Pattern boards = mix(SEED + 71, "spruce_planks", "spruce_planks", "stripped_spruce_wood");
        for (int x = -14; x <= 14; x++) {
            for (int z = -48; z <= -46; z++) {
                bp.set(x, top, z, boards.at(x, top, z));
                bp.set(x, top + 1, z, Palette.AIR);
            }
        }
        for (int z = -45; z <= -40; z++) {
            for (int o = -1; o <= 1; o++) {
                bp.set(-13 + o, top, z, boards.at(-13 + o, top, z));
                bp.set(-13 + o, top + 1, z, Palette.AIR);
                bp.set(13 + o, top, z, boards.at(13 + o, top, z));
                bp.set(13 + o, top + 1, z, Palette.AIR);
            }
        }
        for (int x = -1; x <= 1; x++) {
            bp.set(x, top, -45, boards.at(x, top, -45));
            bp.set(x, top + 1, -45, Palette.AIR);
        }

        // Santa's sleigh + 3 reindeer facing east along the north rim
        sleigh(bp, new Frame(-12, top + 1, -58, Dir.EAST));
        reindeer(bp, new Frame(-2, top + 1, -58, Dir.EAST), false);
        reindeer(bp, new Frame(-2, top + 1, -55, Dir.EAST), false);
        reindeer(bp, new Frame(5, top + 1, -57, Dir.EAST), true);
        Decor.stringLights(bp, new Pos(-4, top + 4, -57), new Pos(-1, top + 3, -57), 0.4, SEED + 80, 2);
        Decor.stringLights(bp, new Pos(-4, top + 4, -55), new Pos(-1, top + 3, -55), 0.4, SEED + 81, 2);

        // Santa's gift sack & warm plateau lanterns (minimal ambient light for cozy night feel)
        Random r = new Random(SEED + 82);
        Shapes.ellipsoid(bp, -7, top + 2, -52, 1.5, 1.3, 1.5, Pattern.of(Palette.RED_WOOL), false);
        bp.set(-7, top + 4, -52, Palette.GOLD);
        Decor.present(bp, -14, top + 1, -53, 2, 2, 2, Material.GREEN_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(bp, 6, top + 1, -52, 2, 1, 2, r);
        spruce(bp, 13, top + 1, -52, 9, SEED + 83);
        // Subtle plateau light only right over the sleigh and spawn
        bp.set(0, top + 4, -47, Palette.light(11));
        bp.set(-6, top + 5, -56, Palette.light(11));
    }

    private record Frame(int x, int y, int z, Dir fwd) {
        int wx(int a, int b) {
            return x + fwd.dx * b + fwd.right().dx * a;
        }

        int wz(int a, int b) {
            return z + fwd.dz * b + fwd.right().dz * a;
        }

        void set(Blueprint bp, int a, int dy, int b, BlockData d) {
            bp.set(wx(a, b), y + dy, wz(a, b), d);
        }
    }

    private static void sleigh(Blueprint bp, Frame s) {
        BlockData red = Palette.of(Material.RED_TERRACOTTA), darkRed = Palette.of(Material.RED_NETHER_BRICKS);
        BlockData gold = Palette.GOLD, wool = Palette.RED_WOOL;
        Dir fwd = s.fwd();
        for (int a : new int[]{0, 4}) {
            for (int b = 0; b <= 6; b++) s.set(bp, a, 0, b, gold);
            s.set(bp, a, 1, 7, gold);
            s.set(bp, a, 2, 8, gold);
            s.set(bp, a, 3, 8, gold);
            s.set(bp, a, 3, 7, gold);
            s.set(bp, a, 1, 0, gold);
        }
        for (int a = 0; a <= 4; a++) {
            for (int b = 0; b <= 6; b++) {
                boolean edge = a == 0 || a == 4 || b == 0 || b == 6;
                s.set(bp, a, 1, b, edge ? darkRed : wool);
                if (edge) s.set(bp, a, 2, b, red);
                if (a == 0 || a == 4) s.set(bp, a, 3, b, (b == 0 || b == 6) ? gold : red);
            }
        }
        for (int a = 0; a <= 4; a++) {
            s.set(bp, a, 3, 0, red);
            s.set(bp, a, 4, 0, red);
            s.set(bp, a, 5, 0, gold);
            s.set(bp, a, 3, 6, gold);
        }
        for (int a = 1; a <= 3; a++) {
            s.set(bp, a, 2, 1, wool);
            s.set(bp, a, 2, 2, Palette.stairs("red_nether_brick_stairs", fwd.opposite(), false));
        }
        s.set(bp, 0, 4, 6, Palette.LANTERN);
        s.set(bp, 4, 4, 6, Palette.LANTERN);
    }

    private static void reindeer(Blueprint bp, Frame r, boolean rudolph) {
        BlockData fur = Palette.of("brown_wool"), dark = Palette.BROWN_TERRACOTTA, legs = Palette.DARK_OAK_FENCE;
        for (int a = 0; a <= 1; a++) {
            r.set(bp, a, 0, 0, legs);
            r.set(bp, a, 0, 2, legs);
            for (int b = 0; b <= 2; b++) {
                r.set(bp, a, 1, b, fur);
                r.set(bp, a, 2, b, b == 1 ? Palette.RED_WOOL : fur);
            }
            r.set(bp, a, 3, 2, fur);
            r.set(bp, a, 4, 3, fur);
            r.set(bp, a, 3, 3, dark);
            r.set(bp, a, 3, 4, dark);
            r.set(bp, a, 3, 5, rudolph ? Palette.RED : Palette.of("black_wool"));
            r.set(bp, a, 5, 3, legs);
            r.set(bp, a, 6, 3, legs);
        }
        r.set(bp, 0, 2, -1, Palette.WHITE_WOOL);
        for (int a : new int[]{-1, 2}) {
            r.set(bp, a, 6, 3, legs);
            r.set(bp, a, 7, 3, legs);
        }
    }

    // --------------------------------------------------------------------------------- curved street

    private static void curvedStreet(Blueprint bp) {
        Pattern cobble = mix(SEED + 200, "stone_bricks", "tuff_bricks", "andesite", "cobblestone", "cracked_stone_bricks");
        Pattern walk = mix(SEED + 201, "polished_andesite", "tuff_bricks", "andesite");
        BlockData curb = Palette.of("stone_brick_slab[type=bottom]");
        for (int z = -33; z <= 27; z++) {
            int cx = streetCenterX(z);
            for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx;
                boolean edge = Math.abs(dx) == 4;
                bp.set(x, G, z, edge ? walk.at(x, G, z) : cobble.at(x, G, z));
                bp.set(x, G + 1, z, Palette.AIR);
                bp.set(x, G + 2, z, Palette.AIR);
                // Crisp raised stone curbs along the curving road edge (leaving house front paths clear)
                if (edge && Math.abs(z) % 4 != 0) {
                    bp.set(x, G + 1, z, curb);
                } else if (Math.abs(dx) == 3 && Shapes.noise2(SEED + 202, x, z, 4) > 0.68) {
                    bp.set(x, G + 1, z, Palette.snowLayer(1));
                }
            }
        }
        // Trodden gravel/stone paths from the curving street straight to each house's front door!
        for (SneakHouse h : HOUSES) {
            int doorX = h.x(h.mid, SneakHouse.D + 1);
            int doorZ = h.z(h.mid, SneakHouse.D + 1);
            int roadX = streetCenterX(doorZ);
            int x0 = Math.min(doorX, roadX), x1 = Math.max(doorX, roadX);
            for (int x = x0; x <= x1; x++) {
                for (int dz = -1; dz <= 1; dz++) {
                    bp.set(x, G, doorZ + dz, walk.at(x, G, doorZ + dz));
                    bp.set(x, G + 1, doorZ + dz, Palette.AIR);
                }
            }
        }
    }

    // --------------------------------------------------------------------------------- focal square & church

    private static void focalSquareAndChurch(Blueprint bp) {
        Pattern pave = mix(SEED + 300, "tuff_bricks", "stone_bricks", "polished_andesite", "andesite");
        // Circular cobblestone focal plaza centred at (0, SQ_Z = 34)
        for (int x = -16; x <= 16; x++) {
            for (int z = 23; z <= 46; z++) {
                double d = Math.hypot(x, z - SQ_Z);
                if (d > 14.2) continue;
                BlockData b = (d <= 6.2) ? Palette.SNOW_BLOCK
                        : (d <= 7.4) ? Palette.of(Material.POLISHED_DEEPSLATE) : pave.at(x, G, z);
                bp.set(x, G, z, b);
                bp.set(x, G + 1, z, Palette.AIR);
            }
        }

        // Illuminated centerpiece alpine pine in the square (slightly offset west so church spire shines!)
        spruce(bp, -2, G + 1, SQ_Z - 1, 18, SEED + 302);
        bp.set(-2, G + 20, SQ_Z - 1, Palette.GOLD);
        Decor.presentsAround(bp, -2, G + 1, SQ_Z - 1, 5.2, 8, SEED + 303);
        // Warm spruce lantern posts around the square (no red/white concrete posts!)
        for (int[] p : Shapes.circlePoints(0, SQ_Z, 11, 6, Math.PI / 6)) {
            if (p[1] > SQ_Z + 8) continue; // keep church entry clear
            timberLamp(bp, p[0], G + 1, p[1], Dir.toward(p[0], p[1], 0, SQ_Z));
        }

        // LANDMARK 1: Village Clock-Tower Church (focal anchor at South of square, z = 42..53, spire to y 95!)
        buildClockChurch(bp, 0, G, 47);

        // Frozen skating pond west of the square (x = -26, z = 36)
        int pcx = -26, pcz = 36;
        for (int x = pcx - 9; x <= pcx + 9; x++) {
            for (int z = pcz - 8; z <= pcz + 8; z++) {
                double d = Math.hypot((x - pcx) / 1.1, z - pcz) + n2(SEED + 321, x, z, 3.5) * 1.1;
                if (d <= 6.4) {
                    bp.set(x, G, z, d < 3.5 ? Palette.BLUE_ICE : Palette.PACKED_ICE);
                    bp.set(x, G + 1, z, Palette.AIR);
                } else if (d <= 7.8) {
                    bp.set(x, G, z, Palette.SNOW_BLOCK);
                    bp.set(x, G + 1, z, Palette.snowLayer(2));
                }
            }
        }
        timberLamp(bp, pcx + 7, G + 1, pcz - 5, Dir.WEST);
        timberLamp(bp, pcx - 7, G + 1, pcz + 5, Dir.EAST);
    }

    private static void buildClockChurch(Blueprint bp, int cx, int baseY, int cz) {
        BlockData wall = Palette.of(Material.CALCITE);
        BlockData trim = Palette.of(Material.TUFF_BRICKS);
        BlockData darkStone = Palette.of(Material.DEEPSLATE_BRICKS);
        BlockData glow = Palette.of(Material.OCHRE_FROGLIGHT);
        BlockData glass = Palette.YELLOW_GLASS;
        BlockData copper = Palette.of(Material.WAXED_OXIDIZED_CUT_COPPER);

        // Sanctuary nave (x -7..7, z cz-5..cz+5, height 8)
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                bp.set(cx + dx, baseY, cz + dz, darkStone);
                boolean edge = Math.abs(dx) == 7 || Math.abs(dz) == 5;
                boolean corner = Math.abs(dx) == 7 && Math.abs(dz) == 5;
                if (!edge) {
                    for (int dy = 1; dy <= 7; dy++) bp.set(cx + dx, baseY + dy, cz + dz, Palette.AIR);
                    continue;
                }
                for (int dy = 1; dy <= 8; dy++) {
                    BlockData b;
                    if (corner) b = darkStone;
                    else if (dy <= 2) b = trim;
                    else if (dy >= 3 && dy <= 6 && (Math.abs(dx) == 4 || Math.abs(dx) == 1 || Math.abs(dz) == 2)) {
                        b = (dy == 4 || dy == 5) ? glow : glass;
                    } else b = wall;
                    bp.set(cx + dx, baseY + dy, cz + dz, b);
                }
            }
        }
        // Arched north portal facing the square (dz = -5)
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = 1; dy <= 4; dy++) {
                boolean arch = Math.abs(dx) <= 1 && dy <= 3;
                bp.set(cx + dx, baseY + dy, cz - 5, arch ? Palette.DARK_OAK_PLANKS : darkStone);
            }
        }
        bp.set(cx - 2, baseY + 3, cz - 6, Palette.HANGING_LANTERN);
        bp.set(cx + 2, baseY + 3, cz - 6, Palette.HANGING_LANTERN);

        // Pitched snow-draped deepslate-tile nave roof
        for (int row = 0; row <= 6; row++) {
            int ry = baseY + 8 + row;
            int span = 6 - row;
            for (int dx = -8; dx <= 8; dx++) {
                if (span == 0) {
                    bp.set(cx + dx, ry, cz, Palette.SNOW_BLOCK);
                } else {
                    bp.set(cx + dx, ry, cz - span, Palette.stairs("deepslate_tile_stairs", Dir.SOUTH, false));
                    bp.set(cx + dx, ry, cz + span, Palette.stairs("deepslate_tile_stairs", Dir.NORTH, false));
                    if (row >= 3) {
                        bp.set(cx + dx, ry + 1, cz - span, Palette.snowLayer(3));
                        bp.set(cx + dx, ry + 1, cz + span, Palette.snowLayer(3));
                    }
                }
            }
        }

        // Soaring Clock Tower rising from the north front (x -3..3, z cz-6..cz, y baseY+1 .. baseY+31 = y 95!)
        int tcz = cz - 3;
        for (int dy = 9; dy <= 23; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    boolean edge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                    boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                    if (!edge) continue;
                    BlockData b = corner ? darkStone : (dy == 16 || dy == 23) ? trim : wall;
                    // Four warm illuminated clock faces at dy 18..20!
                    if (dy >= 18 && dy <= 20 && (Math.abs(dx) <= 1 || Math.abs(dz) <= 1)) {
                        boolean center = (dy == 19 && (dx == 0 || dz == 0));
                        b = center ? Palette.of(Material.BLACK_CONCRETE) : glow;
                    }
                    // Belfry arches at dy 13..15
                    if (dy >= 13 && dy <= 15 && (dx == 0 || dz == 0)) b = Palette.AIR;
                    bp.set(cx + dx, baseY + dy, tcz + dz, b);
                }
            }
        }
        // Hanging brass bell inside belfry + subtle lantern glow
        bp.set(cx, baseY + 15, tcz, Palette.of("bell[attachment=ceiling,facing=north,powered=false]"));
        bp.set(cx, baseY + 14, tcz, Palette.LANTERN);

        // Oxidized copper spire tapering cleanly to y 95!
        for (int s = 0; s < 8; s++) {
            int rad = Math.max(0, 3 - s / 2);
            int sy = baseY + 24 + s;
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    if (Math.abs(dx) == rad || Math.abs(dz) == rad) {
                        bp.set(cx + dx, sy, tcz + dz, copper);
                    }
                }
            }
        }
        bp.set(cx, baseY + 32, tcz, Palette.GOLD);
        bp.set(cx, baseY + 33, tcz, Palette.SEA_LANTERN);
    }

    // --------------------------------------------------------------------------------- other 3 landmarks

    private static void landmarks(Blueprint bp) {
        // LANDMARK 2: Holly-Bough Inn (East of Focal Square, x 22..33, z 29..41, jettied 2-story timber inn!)
        buildInn(bp, 27, G, 35);
        // LANDMARK 3: Santa's Workshop (West of Santa's Hill, x -33..-21, z -47..-37)
        buildWorkshop(bp, -27, G, -42);
        // LANDMARK 4: Reindeer Stable (East of Santa's Hill, x 21..33, z -48..-39)
        buildStable(bp, 27, G, -44);
    }

    private static void buildInn(Blueprint bp, int cx, int baseY, int cz) {
        // Ground story (11x11: dx -5..5, dz -5..5, y +1..+4)
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                bp.set(cx + dx, baseY, cz + dz, Palette.of(Material.TUFF_BRICKS));
                boolean edge = Math.abs(dx) == 5 || Math.abs(dz) == 5;
                boolean corner = Math.abs(dx) == 5 && Math.abs(dz) == 5;
                if (!edge) continue;
                for (int dy = 1; dy <= 4; dy++) {
                    BlockData b = corner ? Palette.axis("dark_oak_log", 'y')
                            : (dy == 1) ? Palette.of(Material.STONE_BRICKS)
                            : (dy == 2 || dy == 3) && (Math.abs(dz) == 2 || Math.abs(dx) == 2)
                            ? Palette.of(Material.OCHRE_FROGLIGHT) : Palette.SPRUCE_PLANKS;
                    bp.set(cx + dx, baseY + dy, cz + dz, b);
                }
            }
        }
        // Jettied upper story overhanging 1 block on all sides (dx -6..6, dz -6..6, y +5..+8)
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                boolean edge = Math.abs(dx) == 6 || Math.abs(dz) == 6;
                boolean corner = Math.abs(dx) == 6 && Math.abs(dz) == 6;
                if (!edge) continue;
                for (int dy = 5; dy <= 8; dy++) {
                    BlockData b = corner ? Palette.axis("dark_oak_log", 'y')
                            : (dy == 5) ? Palette.DARK_OAK_PLANKS
                            : (dy == 6 || dy == 7) && (dz == 0 || dx == 0)
                            ? Palette.of(Material.OCHRE_FROGLIGHT) : Palette.of(Material.CALCITE);
                    bp.set(cx + dx, baseY + dy, cz + dz, b);
                }
            }
        }
        // Steep snow-draped dark-oak gable roof
        for (int row = 0; row <= 6; row++) {
            int ry = baseY + 9 + row;
            int span = 6 - row;
            for (int dx = -7; dx <= 7; dx++) {
                if (span == 0) {
                    bp.set(cx + dx, ry, cz, Palette.SNOW_BLOCK);
                } else {
                    bp.set(cx + dx, ry, cz - span, Palette.stairs("dark_oak_stairs", Dir.SOUTH, false));
                    bp.set(cx + dx, ry, cz + span, Palette.stairs("dark_oak_stairs", Dir.NORTH, false));
                    if (row >= 3) {
                        bp.set(cx + dx, ry + 1, cz - span, Palette.snowLayer(3));
                        bp.set(cx + dx, ry + 1, cz + span, Palette.snowLayer(3));
                    }
                }
            }
        }
        // Smoking brick chimney + swinging inn sign facing west onto square
        for (int dy = 1; dy <= 16; dy++) bp.set(cx + 3, baseY + dy, cz - 2, Palette.of(Material.BRICKS));
        bp.set(cx + 3, baseY + 17, cz - 2, Palette.of(Material.WHITE_STAINED_GLASS));
        bp.set(cx - 6, baseY + 4, cz, Palette.of("spruce_fence"));
        bp.set(cx - 7, baseY + 4, cz, Palette.of("spruce_fence"));
        bp.set(cx - 7, baseY + 3, cz, Palette.HANGING_LANTERN);
    }

    private static void buildWorkshop(Blueprint bp, int cx, int baseY, int cz) {
        // Warm brick & timber toyshop (11x9) with big glowing windows & striped awning
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                bp.set(cx + dx, baseY, cz + dz, Palette.of(Material.STONE_BRICKS));
                boolean edge = Math.abs(dx) == 5 || Math.abs(dz) == 4;
                boolean corner = Math.abs(dx) == 5 && Math.abs(dz) == 4;
                if (!edge) continue;
                for (int dy = 1; dy <= 5; dy++) {
                    BlockData b = corner ? Palette.axis("stripped_dark_oak_log", 'y')
                            : (dy == 1) ? Palette.of(Material.TUFF_BRICKS)
                            : (dy == 2 || dy == 3) && (Math.abs(dx) <= 2 || Math.abs(dz) <= 1)
                            ? Palette.of(Material.OCHRE_FROGLIGHT) : Palette.of(Material.RED_TERRACOTTA);
                    bp.set(cx + dx, baseY + dy, cz + dz, b);
                }
            }
        }
        for (int row = 0; row <= 5; row++) {
            int ry = baseY + 6 + row;
            int span = 5 - row;
            for (int dx = -6; dx <= 6; dx++) {
                if (span == 0) bp.set(cx + dx, ry, cz, Palette.SNOW_BLOCK);
                else {
                    bp.set(cx + dx, ry, cz - span, Palette.stairs("deepslate_brick_stairs", Dir.SOUTH, false));
                    bp.set(cx + dx, ry, cz + span, Palette.stairs("deepslate_brick_stairs", Dir.NORTH, false));
                    if (row >= 2) {
                        bp.set(cx + dx, ry + 1, cz - span, Palette.snowLayer(3));
                        bp.set(cx + dx, ry + 1, cz + span, Palette.snowLayer(3));
                    }
                }
            }
        }
        // Tall smoking workshop chimney
        for (int dy = 1; dy <= 14; dy++) {
            bp.set(cx - 3, baseY + dy, cz - 2, Palette.of(Material.BRICKS));
            bp.set(cx - 2, baseY + dy, cz - 2, Palette.of(Material.BRICKS));
        }
        bp.set(cx - 3, baseY + 15, cz - 2, Palette.of(Material.WHITE_STAINED_GLASS));
        bp.set(cx - 2, baseY + 16, cz - 2, Palette.of(Material.WHITE_STAINED_GLASS));
        // Striped loading awning + toy crates on the south facade
        for (int dx = -3; dx <= 3; dx++) {
            bp.set(cx + dx, baseY + 4, cz + 5, (dx % 2 == 0) ? Palette.RED_WOOL : Palette.WHITE_WOOL);
            bp.set(cx + dx, baseY + 4, cz + 6, (dx % 2 == 0) ? Palette.RED_WOOL : Palette.WHITE_WOOL);
        }
        bp.set(cx - 3, baseY + 3, cz + 6, Palette.HANGING_LANTERN);
        bp.set(cx + 3, baseY + 3, cz + 6, Palette.HANGING_LANTERN);
        Decor.present(bp, cx - 2, baseY + 1, cz + 5, 1, 1, 1, Material.LIME_CONCRETE, Material.RED_WOOL);
        Decor.present(bp, cx + 1, baseY + 1, cz + 5, 2, 1, 1, Material.LIGHT_BLUE_CONCRETE, Material.WHITE_WOOL);
    }

    private static void buildStable(Blueprint bp, int cx, int baseY, int cz) {
        // Reindeer barn with open timber stalls, hay bales & fenced paddock (11x9)
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                bp.set(cx + dx, baseY, cz + dz, Palette.SPRUCE_PLANKS);
                boolean edge = Math.abs(dx) == 5 || Math.abs(dz) == 4;
                boolean corner = Math.abs(dx) == 5 && Math.abs(dz) == 4;
                if (!edge) {
                    // Hay bales inside stalls
                    if (dz == -3 && Math.abs(dx) % 3 == 1) bp.set(cx + dx, baseY + 1, cz + dz, Palette.of(Material.HAY_BLOCK));
                    continue;
                }
                for (int dy = 1; dy <= 4; dy++) {
                    if (dz == 4 && dy <= 3 && Math.abs(dx) <= 3 && dx != 0) continue; // open stall bays facing south!
                    BlockData b = corner ? Palette.axis("dark_oak_log", 'y')
                            : (dy == 1) ? Palette.of(Material.COBBLESTONE) : Palette.SPRUCE_PLANKS;
                    bp.set(cx + dx, baseY + dy, cz + dz, b);
                }
            }
        }
        for (int row = 0; row <= 5; row++) {
            int ry = baseY + 5 + row;
            int span = 5 - row;
            for (int dx = -6; dx <= 6; dx++) {
                if (span == 0) bp.set(cx + dx, ry, cz, Palette.SNOW_BLOCK);
                else {
                    bp.set(cx + dx, ry, cz - span, Palette.stairs("spruce_stairs", Dir.SOUTH, false));
                    bp.set(cx + dx, ry, cz + span, Palette.stairs("spruce_stairs", Dir.NORTH, false));
                    if (row >= 2) {
                        bp.set(cx + dx, ry + 1, cz - span, Palette.snowLayer(3));
                        bp.set(cx + dx, ry + 1, cz + span, Palette.snowLayer(3));
                    }
                }
            }
        }
        bp.set(cx - 2, baseY + 3, cz + 4, Palette.HANGING_LANTERN);
        bp.set(cx + 2, baseY + 3, cz + 4, Palette.HANGING_LANTERN);
        // Fenced snow paddock in front
        for (int dx = -5; dx <= 5; dx++) bp.set(cx + dx, baseY + 1, cz + 8, Palette.of("spruce_fence"));
        for (int dz = 5; dz <= 8; dz++) {
            bp.set(cx - 5, baseY + 1, cz + dz, Palette.of("spruce_fence"));
            bp.set(cx + 5, baseY + 1, cz + dz, Palette.of("spruce_fence"));
        }
        bp.set(cx - 5, baseY + 2, cz + 8, Palette.LANTERN);
        bp.set(cx + 5, baseY + 2, cz + 8, Palette.LANTERN);
    }

    // --------------------------------------------------------------------------------- houses

    private static void house(Blueprint bp, SneakHouse h, Style s) {
        int W = h.w, D = SneakHouse.D, F = SneakHouse.FLOOR, T = SneakHouse.TOP;
        // Clear full bounding volume cleanly (respecting build order!)
        for (int lx = -2; lx <= W + 1; lx++) {
            for (int lz = -2; lz <= D + 2; lz++) {
                for (int y = F + 1; y <= h.ridgeY + 4; y++) {
                    bp.set(h.x(lx, lz), y, h.z(lx, lz), Palette.AIR);
                }
            }
        }

        // Foundation + flat floor at y = 64 (watchable lanes!)
        for (int lx = -1; lx <= W; lx++) {
            for (int lz = -1; lz <= D; lz++) {
                int x = h.x(lx, lz), z = h.z(lx, lz);
                boolean wall = lx == -1 || lx == W || lz == -1 || lz == D;
                bp.set(x, F, z, wall ? s.base().at(x, F, z) : s.floor().at(x, F, z));
            }
        }

        // Exterior walls (with weathering darker at base y = F + 1)
        BlockData beamX = s.frameLog() != null ? Palette.axis(s.frameLog(), h.axisX()) : s.frameBlock();
        BlockData beamZ = s.frameLog() != null ? Palette.axis(s.frameLog(), h.axisZ()) : s.frameBlock();
        BlockData post = s.frameLog() != null ? Palette.axis(s.frameLog(), 'y') : s.frameBlock();
        for (int y = F + 1; y <= T; y++) {
            for (int lx = -1; lx <= W; lx++) {
                for (int lz = -1; lz <= D; lz++) {
                    boolean xWall = lx == -1 || lx == W, zWall = lz == -1 || lz == D;
                    if (!xWall && !zWall) continue;
                    int x = h.x(lx, lz), z = h.z(lx, lz);
                    boolean corner = xWall && zWall;
                    BlockData b;
                    if (corner) b = post;
                    else if (y == T) b = zWall ? beamX : beamZ;
                    else if (y == F + 1) b = s.gingerTrim() ? Palette.of(Material.CALCITE) : s.base().at(x, y, z);
                    else if (zWall && (lx == h.mid - 2 || lx == h.mid + 2)) b = post;
                    else if (xWall && lz == 4) b = post;
                    else b = s.wall().at(x, y, z);
                    bp.set(x, y, z, b);
                }
            }
        }
        // Subtle scalloped trim under top beam on gingerbread bakery
        if (s.gingerTrim()) {
            for (int lx = 0; lx < W; lx += 2) {
                bp.set(h.x(lx, -1), T - 1, h.z(lx, -1), Palette.of(Material.CALCITE));
                bp.set(h.x(lx, D), T - 1, h.z(lx, D), Palette.of(Material.CALCITE));
            }
        }
        // Ceiling with exposed timber beams
        for (int lx = 0; lx < W; lx++) {
            for (int lz = 0; lz < D; lz++) {
                bp.set(h.x(lx, lz), T, h.z(lx, lz),
                        lz % 3 == 1 ? Palette.axis("stripped_spruce_log", h.axisX()) : s.ceiling());
            }
        }

        windowsAndMassing(bp, h, s);
        door(bp, h);
        detailedRoof(bp, h, s);
        fireplace(bp, h, s);
        partitionedInterior(bp, h, s);
        backside(bp, h);
    }

    /** Warm-glowing windows + exterior architectural massing (bay windows, jettied upper gable!). */
    private static void windowsAndMassing(Blueprint bp, SneakHouse h, Style s) {
        int W = h.w, D = SneakHouse.D, F = SneakHouse.FLOOR, T = SneakHouse.TOP;
        BlockData glass = Palette.YELLOW_GLASS;
        BlockData warmBack = Palette.of(Material.OCHRE_FROGLIGHT);

        // Side wall windows
        for (int lx : new int[]{-1, W}) {
            for (int lz : new int[]{2, 3, 5, 6}) {
                for (int y = F + 2; y <= F + 3; y++) bp.set(h.x(lx, lz), y, h.z(lx, lz), glass);
            }
        }
        // Front wall windows with deep reveals, shutters & sills (plus bay window projection on H1, H4, H5!)
        boolean hasBay = (h.index == 0 || h.index == 3 || h.index == 4);
        BlockData shutter = Palette.of("spruce_trapdoor[facing=" + h.f.id() + ",half=bottom,open=true,powered=false,waterlogged=false]");
        BlockData sill = Palette.stairs("spruce_stairs", h.f.opposite(), true);
        for (int wi = 0; wi < 2; wi++) {
            int start = (wi == 0) ? (h.mid - 4) : (h.mid + 3);
            for (int lx = start; lx <= start + 1; lx++) {
                for (int y = F + 2; y <= F + 3; y++) bp.set(h.x(lx, D), y, h.z(lx, D), glass);
            }
            if (hasBay && wi == 0) {
                // Exterior-only projecting bay window on the front-left!
                for (int lx = start; lx <= start + 1; lx++) {
                    bp.set(h.x(lx, D + 1), F + 1, h.z(lx, D + 1), sill);
                    bp.set(h.x(lx, D + 1), F + 2, h.z(lx, D + 1), glass);
                    bp.set(h.x(lx, D + 1), F + 3, h.z(lx, D + 1), glass);
                    bp.set(h.x(lx, D + 1), F + 4, h.z(lx, D + 1), Palette.stairs(s.roof(), h.f.opposite(), false));
                }
            } else {
                for (int y = F + 2; y <= F + 3; y++) {
                    bp.set(h.x(start - 1, D + 1), y, h.z(start - 1, D + 1), shutter);
                    bp.set(h.x(start + 2, D + 1), y, h.z(start + 2, D + 1), shutter);
                }
                for (int lx = start; lx <= start + 1; lx++) {
                    bp.set(h.x(lx, D + 1), F + 1, h.z(lx, D + 1), sill);
                }
            }
        }
        // Back window above shelves
        for (int y = F + 3; y <= F + 4; y++) bp.set(h.x(W - 3, -1), y, h.z(W - 3, -1), glass);

        // Exterior-only jettied upper overhang on Houses 2 & 5 (above y = TOP so interior stays exact!)
        if (h.index == 1 || h.index == 4) {
            for (int lx = -1; lx <= W; lx++) {
                if (Math.abs(lx - h.mid) <= 1) continue; // keep door name plate clear!
                bp.set(h.x(lx, D + 1), T - 1, h.z(lx, D + 1), Palette.stairs("dark_oak_stairs", h.f.opposite(), true));
            }
        }
        // Warm window light pool on the dark snowy street outside the front windows!
        bp.set(h.x(h.mid - 3, D + 2), F + 2, h.z(h.mid - 3, D + 2), Palette.light(9));
        bp.set(h.x(h.mid + 3, D + 2), F + 2, h.z(h.mid + 3, D + 2), Palette.light(9));
        // Subtle glowstone/ochre attic glow
        bp.set(h.x(0, 4), T + 3, h.z(0, 4), warmBack);
        bp.set(h.x(W - 1, 4), T + 3, h.z(W - 1, 4), warmBack);
    }

    private static void door(Blueprint bp, SneakHouse h) {
        int D = SneakHouse.D, F = SneakHouse.FLOOR;
        int m = h.mid;
        String facing = h.f.opposite().id();
        bp.set(h.x(m, D), F + 1, h.z(m, D), Palette.of("iron_door[facing=" + facing + ",half=lower,hinge=left,open=false,powered=false]"));
        bp.set(h.x(m, D), F + 2, h.z(m, D), Palette.of("iron_door[facing=" + facing + ",half=upper,hinge=left,open=false,powered=false]"));
        BlockData frame = Palette.axis("stripped_dark_oak_log", 'y');
        for (int y = F + 1; y <= F + 3; y++) {
            bp.set(h.x(m - 1, D), y, h.z(m - 1, D), frame);
            bp.set(h.x(m + 1, D), y, h.z(m + 1, D), frame);
        }
        bp.set(h.x(m, D), F + 3, h.z(m, D), Palette.axis("stripped_dark_oak_log", h.axisX()));
        bp.set(h.x(m, D + 1), F + 1, h.z(m, D + 1), Palette.of("red_carpet"));
        for (int dl : new int[]{-1, 1}) {
            bp.set(h.x(m + dl, D + 1), F + 1, h.z(m + dl, D + 1), Palette.of("spruce_fence"));
            bp.set(h.x(m + dl, D + 1), F + 2, h.z(m + dl, D + 1), Palette.LANTERN);
        }
        // Restrained holly garland over door
        for (int dl = -2; dl <= 2; dl++) {
            BlockData b = (dl == 0) ? Palette.RED_WOOL : Palette.SPRUCE_LEAVES;
            bp.set(h.x(m + dl, D + 1), F + 4, h.z(m + dl, D + 1), b);
        }
    }

    /**
     * Detailed playable roof: varied ridge heights (76..79), shaped snow caps, bargeboard eaves,
     * overhanging snow &amp; icicles, front dormers/cross-gables (away from chimney), explicit eave bulbs.
     */
    private static void detailedRoof(Blueprint bp, SneakHouse h, Style s) {
        int W = h.w, D = SneakHouse.D, T = SneakHouse.TOP;
        int extraPeak = h.ridgeY - (T + 7); // -1, 0, +1, or +2!
        for (int i = 0; i <= 6; i++) {
            int y = T + 1 + i;
            if (extraPeak < 0 && i == 6) y = T + 6; // flatter cottage crest at y 76
            for (int lx = -2; lx <= W + 1; lx++) {
                if (i == 6) {
                    int ry = h.ridgeY;
                    // Fill support block under tall ridges (78..79) so ridge is solid
                    for (int sy = T + 7; sy < ry; sy++) bp.set(h.x(lx, 4), sy, h.z(lx, 4), s.gable().at(h.x(lx, 4), sy, h.z(lx, 4)));
                    bp.set(h.x(lx, 4), ry, h.z(lx, 4), Palette.SNOW_BLOCK);
                    // Shaped ridge snow crest
                    double dr = Shapes.noise2(SEED + 410 + h.index, lx, 4, 3.5);
                    if (dr > 0.55) bp.set(h.x(lx, 4), ry + 1, h.z(lx, 4), Palette.snowLayer(2));
                    continue;
                }
                // Clustered organic snow cap on upper slopes (never random speckle!)
                double sn = Shapes.noise2(SEED + 405 + h.index, lx, i, 3.2);
                boolean snowy = (i >= 4 && sn > 0.35) || (i == 3 && sn > 0.68);
                String stairId = snowy ? "smooth_quartz_stairs" : s.roof();
                boolean gableEdge = (lx == -2 || lx == W + 1);
                if (gableEdge) stairId = s.roof(); // crisp dark eave bargeboard frame!

                // Back slope (lz = -2 + i)
                if (!(lx == h.ladderX() && i == 0)) {
                    int by = (extraPeak > 0 && i == 5) ? y + 1 : y;
                    if (by > y) bp.set(h.x(lx, -2 + i), y, h.z(lx, -2 + i), s.gable().at(h.x(lx, -2 + i), y, h.z(lx, -2 + i)));
                    bp.set(h.x(lx, -2 + i), by, h.z(lx, -2 + i), Palette.stairs(stairId, h.f, false));
                    if (snowy && !gableEdge && i >= 4 && Math.abs(lx - h.fx) > 1) {
                        bp.set(h.x(lx, -2 + i), by + 1, h.z(lx, -2 + i), Palette.snowLayer(2));
                    }
                    // Inverted bargeboard stair underneath the gable overhangs!
                    if (gableEdge && i > 0) {
                        bp.set(h.x(lx, -2 + i), by - 1, h.z(lx, -2 + i), Palette.stairs(s.roof(), h.f.opposite(), true));
                    }
                }
                // Front slope (lz = D + 1 - i)
                int fy = (extraPeak > 0 && i == 5) ? y + 1 : y;
                if (fy > y) bp.set(h.x(lx, D + 1 - i), y, h.z(lx, D + 1 - i), s.gable().at(h.x(lx, D + 1 - i), y, h.z(lx, D + 1 - i)));
                bp.set(h.x(lx, D + 1 - i), fy, h.z(lx, D + 1 - i), Palette.stairs(stairId, h.f.opposite(), false));
                if (snowy && !gableEdge && i >= 4) {
                    bp.set(h.x(lx, D + 1 - i), fy + 1, h.z(lx, D + 1 - i), Palette.snowLayer(2));
                }
                if (gableEdge && i > 0) {
                    bp.set(h.x(lx, D + 1 - i), fy - 1, h.z(lx, D + 1 - i), Palette.stairs(s.roof(), h.f, true));
                }
            }
            // Gable end walls
            if (i < 6) {
                for (int lx : new int[]{-1, W}) {
                    for (int lz = -1 + i; lz <= D - i; lz++) {
                        bp.set(h.x(lx, lz), y, h.z(lx, lz), s.gable().at(h.x(lx, lz), y, h.z(lx, lz)));
                    }
                }
            }
        }
        // Fill tall gable apex if ridgeY > 77
        if (h.ridgeY > T + 7) {
            for (int lx : new int[]{-1, W}) {
                for (int sy = T + 7; sy < h.ridgeY; sy++) {
                    bp.set(h.x(lx, 4), sy, h.z(lx, 4), s.gable().at(h.x(lx, 4), sy, h.z(lx, 4)));
                }
            }
        }

        // Front-slope dormers / cross-gable accents on Houses 1, 3, 4, 6 (never touches chimney or eave bulbs!)
        if (h.index == 0 || h.index == 2 || h.index == 3 || h.index == 5) {
            int dx0 = h.mid - 1;
            for (int lx = dx0; lx <= dx0 + 2; lx++) {
                boolean side = (lx == dx0 || lx == dx0 + 2);
                bp.set(h.x(lx, D - 1), T + 3, h.z(lx, D - 1), side ? s.gable().at(h.x(lx, D - 1), T + 3, h.z(lx, D - 1)) : Palette.YELLOW_GLASS);
                bp.set(h.x(lx, D - 1), T + 4, h.z(lx, D - 1), side ? s.gable().at(h.x(lx, D - 1), T + 4, h.z(lx, D - 1)) : Palette.YELLOW_GLASS);
                for (int lz = D - 3; lz <= D; lz++) {
                    bp.set(h.x(lx, lz), T + 5, h.z(lx, lz), side ? Palette.stairs(s.roof(), lx == dx0 ? h.side() : h.side().opposite(), false) : Palette.SNOW_BLOCK);
                }
            }
        }

        // Attic gable windows
        for (int lx : new int[]{-1, W}) {
            bp.set(h.x(lx, 4), T + 3, h.z(lx, 4), Palette.YELLOW_GLASS);
            bp.set(h.x(lx, 4), T + 4, h.z(lx, 4), Palette.YELLOW_GLASS);
            bp.set(h.x(lx, 3), T + 3, h.z(lx, 3), Palette.YELLOW_GLASS);
            bp.set(h.x(lx, 5), T + 3, h.z(lx, 5), Palette.YELLOW_GLASS);
        }

        // Eave bulbs (STRICTLY gray_stained_glass on even lx!) + chain wire + delicate icicles on odd cells!
        BlockData off = Palette.of("gray_stained_glass");
        BlockData wire = Palette.chain(h.axisX());
        for (int lx = -2; lx <= W + 1; lx++) {
            for (int lz : new int[]{-2, D + 1}) {
                if (lz == -2 && lx == h.ladderX()) continue;
                if (Math.floorMod(lx, 2) == 0) {
                    bp.set(h.x(lx, lz), T, h.z(lx, lz), off);
                } else {
                    bp.set(h.x(lx, lz), T, h.z(lx, lz), wire);
                    // Hanging icicle off odd eave slots (never collides with gray_stained_glass bulb!)
                    if (Shapes.rand01(SEED + 422, h.x(lx, lz), h.index, h.z(lx, lz)) < 0.35) {
                        bp.set(h.x(lx, lz), T - 1, h.z(lx, lz), Palette.of(Material.LIGHT_BLUE_STAINED_GLASS_PANE));
                    }
                }
            }
        }
    }

    /** Chimney &amp; fireplace (shaft strictly closed above y 66 for ladder hide spot!). */
    private static void fireplace(Blueprint bp, SneakHouse h, Style s) {
        int F = SneakHouse.FLOOR, T = SneakHouse.TOP, fx = h.fx;
        BlockData ladder = Palette.of("ladder[facing=" + h.f.id() + ",waterlogged=false]");
        for (int lx = fx - 2; lx <= fx + 2; lx++) {
            for (int lz = 0; lz <= 1; lz++) {
                for (int y = F + 1; y < T; y++) {
                    boolean alcove = Math.abs(lx - fx) <= 1 && y <= F + 2;
                    if (alcove || (lx == fx && lz == 0)) continue;
                    BlockData b = (lz == 1 && y == F + 3)
                            ? Palette.axis("stripped_dark_oak_log", h.axisX())
                            : s.chimney().at(h.x(lx, lz), y, h.z(lx, lz));
                    bp.set(h.x(lx, lz), y, h.z(lx, lz), b);
                }
            }
        }
        for (int lx = fx - 1; lx <= fx + 1; lx++) {
            for (int lz = 0; lz <= 1; lz++) {
                bp.set(h.x(lx, lz), F, h.z(lx, lz), Palette.of("polished_blackstone_bricks"));
            }
        }
        bp.set(h.x(fx - 1, 0), F + 1, h.z(fx - 1, 0), Palette.CAMPFIRE);
        bp.set(h.x(fx + 1, 0), F + 1, h.z(fx + 1, 0), Palette.CAMPFIRE);
        bp.set(h.x(fx - 1, 2), F + 4, h.z(fx - 1, 2), Palette.of("red_wall_banner[facing=" + h.f.id() + "]"));
        bp.set(h.x(fx + 1, 2), F + 4, h.z(fx + 1, 2), Palette.of("lime_wall_banner[facing=" + h.f.id() + "]"));

        // Exterior chimney stack up to h.chimneyY (varied per house!)
        for (int lx = fx - 1; lx <= fx + 1; lx++) {
            for (int lz = -1; lz <= 1; lz++) {
                for (int y = T; y <= h.chimneyY; y++) {
                    if (lx == fx && lz == 0) continue;
                    bp.set(h.x(lx, lz), y, h.z(lx, lz), s.chimney().at(h.x(lx, lz), y, h.z(lx, lz)));
                }
            }
        }
        // Solid landing step uphill of the chimney at (fx, 2) for roofSpot!
        for (int y = T + 1; y <= h.chimneyY; y++) {
            bp.set(h.x(fx, 2), y, h.z(fx, 2), y == h.chimneyY ? Palette.SNOW_BLOCK : s.gable().at(h.x(fx, 2), y, h.z(fx, 2)));
        }
        bp.set(h.x(fx, 2), h.chimneyY + 1, h.z(fx, 2), Palette.AIR);
        bp.set(h.x(fx, 2), h.chimneyY + 2, h.z(fx, 2), Palette.AIR);

        // Shaft ladder all the way from hearth to chimney top
        for (int y = F + 1; y <= h.chimneyY; y++) bp.set(h.x(fx, 0), y, h.z(fx, 0), ladder);

        // Family-coloured crown corners + warm lanterns
        int ct = h.chimneyY + 1;
        BlockData family = Palette.of(FAMILY_CONCRETE[h.index % FAMILY_CONCRETE.length]);
        for (int[] q : new int[][]{{fx - 1, -1}, {fx + 1, -1}, {fx - 1, 1}, {fx + 1, 1}}) {
            bp.set(h.x(q[0], q[1]), ct, h.z(q[0], q[1]), family);
            bp.set(h.x(q[0], q[1]), ct + 1, h.z(q[0], q[1]), Palette.LANTERN);
        }
        bp.set(h.x(fx, -1), ct, h.z(fx, -1), Palette.snowLayer(2));
    }

    private static String bed(SneakHouse h, String colour, boolean head) {
        return colour + "_bed[facing=" + h.dir(-1, 0).id() + ",occupied=false,part=" + (head ? "head" : "foot") + "]";
    }

    /**
     * Distinct partitioned interior per house:
     *  - H1: Parlor &amp; reading corner + partial timber partition + 2-high armoire cover at (3,5)
     *  - H2: Alpine kitchen (smoker, cauldron, barrels) + 2-high pantry divider cover at (3,5)
     *  - H3: Study &amp; twin bedroom alcove with partition wall + 2-high library island at (4..5,5)
     *  - H4: Gingerbread bakery (ovens, pastry counter, cake) + 2-high display shelf cover at (4..5,5)
     *  - H5: Manor dining hall &amp; bedroom wing + timber arch divider + 2-high bookcase cover at (5..6,5)
     *  - H6: Nordic lodge great room + kitchen + beam divider + 2-high armoire cover at (5..6,5)
     */
    private static void partitionedInterior(Blueprint bp, SneakHouse h, Style s) {
        int W = h.w, F = SneakHouse.FLOOR, D = SneakHouse.D;
        int y1 = F + 1, y2 = F + 2;
        BlockData shelf = Palette.of("bookshelf");
        BlockData barrel = Palette.of("barrel[facing=up,open=false]");
        String candle3 = "candle[candles=3,lit=true,waterlogged=false]";
        String redCandle = "red_candle[candles=2,lit=true,waterlogged=false]";

        // Back-left corner furniture
        bp.set(h.x(0, 0), y1, h.z(0, 0), shelf);
        bp.set(h.x(0, 0), y2, h.z(0, 0), shelf);
        bp.set(h.x(0, 1), y1, h.z(0, 1), barrel);
        bp.set(h.x(0, 1), y2, h.z(0, 1), Palette.of("potted_spruce_sapling"));

        // Partial room-divider partition wall separating hearth alcove from left wing (lx=0, lz=2 — clear of all lanes!)
        bp.set(h.x(0, 2), y1, h.z(0, 2), Palette.axis("stripped_dark_oak_log", 'y'));
        bp.set(h.x(0, 2), y2, h.z(0, 2), Palette.of("spruce_fence"));
        bp.set(h.x(0, 2), F + 3, h.z(0, 2), Palette.SPRUCE_PLANKS);
        bp.set(h.x(0, 2), F + 4, h.z(0, 2), Palette.SPRUCE_PLANKS);
        // Overhead timber arch beam on larger houses (y = F + 4, well above head height!)
        if (W >= 13) {
            for (int lx = 1; lx <= 2; lx++) bp.set(h.x(lx, 2), F + 4, h.z(lx, 2), Palette.SPRUCE_PLANKS);
        }

        // Back-right wall themed per house (kitchen / bakery / library / Nordic hearth)!
        boolean kitchen = (h.index == 1 || h.index == 3 || h.index == 5);
        for (int lx = h.fx + 3; lx < W; lx++) {
            int k = lx - (h.fx + 3);
            if (kitchen) {
                if (k == 0) {
                    bp.set(h.x(lx, 0), y1, h.z(lx, 0), Palette.of("smoker[facing=" + h.f.id() + ",lit=true]"));
                    bp.set(h.x(lx, 0), y2, h.z(lx, 0), Palette.of("cobblestone_wall"));
                } else if (k == 1) {
                    bp.set(h.x(lx, 0), y1, h.z(lx, 0), Palette.of("cauldron"));
                } else if (k == 2) {
                    bp.set(h.x(lx, 0), y1, h.z(lx, 0), Palette.of("crafting_table"));
                    bp.set(h.x(lx, 0), y2, h.z(lx, 0), Palette.of("cake[bites=0]"));
                } else {
                    bp.set(h.x(lx, 0), y1, h.z(lx, 0), barrel);
                    bp.set(h.x(lx, 0), y2, h.z(lx, 0), shelf);
                }
            } else {
                bp.set(h.x(lx, 0), y1, h.z(lx, 0), shelf);
                bp.set(h.x(lx, 0), y2, h.z(lx, 0), shelf);
                if (k % 3 == 0) bp.set(h.x(lx, 0), F + 3, h.z(lx, 0), Palette.of(k % 2 == 0 ? candle3 : redCandle));
                else if (k % 3 == 1) bp.set(h.x(lx, 0), F + 3, h.z(lx, 0), Palette.of("potted_red_tulip"));
            }
        }
        // Right wall back pantry
        bp.set(h.x(W - 1, 1), y1, h.z(W - 1, 1), barrel);
        bp.set(h.x(W - 1, 1), y2, h.z(W - 1, 1), Palette.LANTERN);
        bp.set(h.x(W - 1, 2), y1, h.z(W - 1, 2), Palette.of("crafting_table"));
        bp.set(h.x(W - 1, 2), y2, h.z(W - 1, 2), Palette.of("white_candle[candles=1,lit=true,waterlogged=false]"));

        // Left wall: bedroom wing (H3-H6) or cozy parlor/kitchen nook (H1-H2)
        String chairDir = h.dir(-1, 0).id();
        if (h.beds) {
            String col = s.beds();
            bp.set(h.x(0, 3), y1, h.z(0, 3), Palette.of(bed(h, col, true)));
            bp.set(h.x(1, 3), y1, h.z(1, 3), Palette.of(bed(h, col, false)));
            bp.set(h.x(0, 6), y1, h.z(0, 6), Palette.of(bed(h, "red", true)));
            bp.set(h.x(1, 6), y1, h.z(1, 6), Palette.of(bed(h, "red", false)));
            bp.set(h.x(0, 4), y1, h.z(0, 4), barrel);
            bp.set(h.x(0, 4), y2, h.z(0, 4), Palette.of(candle3));
            bp.set(h.x(0, 5), y1, h.z(0, 5), Palette.of("chest[facing=" + h.dir(1, 0).id() + ",type=single,waterlogged=false]"));
            bp.set(h.x(0, 7), y1, h.z(0, 7), Palette.of("potted_azalea_bush"));
        } else {
            BlockData chair = Palette.stairs(s.chairs(), Dir.valueOf(chairDir.toUpperCase(java.util.Locale.ROOT)), false);
            bp.set(h.x(0, 3), y1, h.z(0, 3), chair);
            bp.set(h.x(0, 5), y1, h.z(0, 5), chair);
            bp.set(h.x(0, 4), y1, h.z(0, 4), Palette.of("spruce_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]"));
            bp.set(h.x(0, 4), y2, h.z(0, 4), Palette.of(candle3));
            bp.set(h.x(0, 7), y1, h.z(0, 7), Palette.of("chest[facing=" + h.dir(1, 0).id() + ",type=single,waterlogged=false]"));
        }

        // Front wall sofa / dining nook (clear of lz = 7 watcher lane!)
        BlockData sofa = Palette.stairs(s.chairs(), h.f, false);
        bp.set(h.x(1, D - 1), y1, h.z(1, D - 1), sofa);
        bp.set(h.x(2, D - 1), y1, h.z(2, D - 1), sofa);
        bp.set(h.x(0, D - 1), y1, h.z(0, D - 1), barrel);
        bp.set(h.x(0, D - 1), y2, h.z(0, D - 1), Palette.of(redCandle));
        bp.set(h.x(h.mid + 2, D - 1), y1, h.z(h.mid + 2, D - 1), barrel);
        bp.set(h.x(h.mid + 2, D - 1), y2, h.z(h.mid + 2, D - 1), Palette.LANTERN);
        bp.set(h.x(W - 2, D - 1), y1, h.z(W - 2, D - 1), Palette.of("potted_spruce_sapling"));
        bp.set(h.x(W - 1, D - 1), y1, h.z(W - 1, D - 1), Palette.of("chest[facing=" + h.f.opposite().id() + ",type=single,waterlogged=false]"));

        // 2-BLOCK-TALL COVER ISLAND IN EVERY SINGLE HOUSE (including H1 & H2!)
        BlockData coverBottom = kitchen ? barrel : shelf;
        for (int lx = h.island; lx < h.island + h.islandW; lx++) {
            bp.set(h.x(lx, 5), y1, h.z(lx, 5), coverBottom);
            bp.set(h.x(lx, 5), y2, h.z(lx, 5), shelf);
            bp.set(h.x(lx, 5), F + 3, h.z(lx, 5), Palette.of((lx == h.island) ? candle3 : "potted_red_tulip"));
        }

        // Secondary room-divider pillar in large houses (H5 & H6 at lx = 5, lz = 2 — strictly clear of all lanes!)
        if (W >= 15) {
            bp.set(h.x(5, 2), y1, h.z(5, 2), Palette.axis("stripped_dark_oak_log", 'y'));
            bp.set(h.x(5, 2), y2, h.z(5, 2), Palette.of("spruce_fence"));
            bp.set(h.x(5, 2), F + 3, h.z(5, 2), Palette.of("spruce_fence"));
            bp.set(h.x(5, 2), F + 4, h.z(5, 2), Palette.axis("stripped_dark_oak_log", 'y'));
        }

        // Cozy rug (stops 2 cells short of delivery spot!)
        int a = h.beds ? 2 : 1, b = W - 8;
        for (int lx = a; lx <= b; lx++) {
            for (int lz = 3; lz <= 7; lz++) {
                int x = h.x(lx, lz), z = h.z(lx, lz);
                if (bp.solid(x, y1, z)) continue;
                boolean border = lx == a || lx == b || lz == 3 || lz == 7;
                bp.set(x, y1, z, Palette.of(border ? "green_carpet" : ((lx + lz) % 2 == 0 ? "red_carpet" : "white_carpet")));
            }
        }

        // Family Christmas tree (strictly preserving the 6 empty present cells around (tx, tz) at y 65..66!)
        int tx = h.tx, tz = h.tz;
        for (int y = F + 1; y <= F + 4; y++) bp.set(h.x(tx, tz), y, h.z(tx, tz), Palette.SPRUCE_LOG);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int ax = Math.abs(dx), az = Math.abs(dz);
                int x = h.x(tx + dx, tz + dz), z = h.z(tx + dx, tz + dz);
                if (!(ax == 2 && az == 2) && !(dx == 0 && dz == 0)) leaf(bp, x, F + 3, z, h.index);
                if (ax <= 1 && az <= 1 && !(dx == 0 && dz == 0)) leaf(bp, x, F + 4, z, h.index + 7);
                if (ax + az == 1) leaf(bp, x, F + 5, z, h.index + 13);
            }
        }
        bp.set(h.x(tx, tz), F + 5, h.z(tx, tz), Palette.GLOWSTONE);

        // Glowing delivery spot (standable full block + gold pressure plate)
        int[] sp = h.spot();
        bp.set(sp[0], sp[1], sp[2], Palette.PEARLESCENT_FROGLIGHT);
        bp.set(sp[0], sp[1] + 1, sp[2], Palette.of("light_weighted_pressure_plate[power=0]"));

        // Warm interior hanging lanterns + soft ambient ceiling lights for stealth readability
        bp.set(h.x(2, 5), F + 5, h.z(2, 5), Palette.HANGING_LANTERN);
        bp.set(h.x(W - 6, 5), F + 5, h.z(W - 6, 5), Palette.HANGING_LANTERN);
        for (int[] q : new int[][]{{1, 4}, {W - 6, 4}, {h.mid, 6}, {h.fx, 3}}) {
            int x = h.x(q[0], q[1]), z = h.z(q[0], q[1]);
            if (!bp.solid(x, F + 5, z)) bp.set(x, F + 5, z, Palette.light(11));
        }
    }

    private static void leaf(Blueprint bp, int x, int y, int z, long seed) {
        double r = Shapes.rand01(SEED + 500 + seed, x, y, z);
        List<BlockData> orn = Palette.ORNAMENTS, lights = Palette.LIGHTS;
        if (r < 0.14) bp.set(x, y, z, lights.get((int) (r * 1000) % lights.size()));
        else if (r < 0.26) bp.set(x, y, z, orn.get((int) (r * 1000) % orn.size()));
        else bp.set(x, y, z, Palette.SPRUCE_LEAVES);
    }

    /** Back ladder to eave, smooth snow ramp onto roof, firewood &amp; garden tree. */
    private static void backside(Blueprint bp, SneakHouse h) {
        int W = h.w, F = SneakHouse.FLOOR;
        BlockData ladder = Palette.of("ladder[facing=" + h.f.opposite().id() + ",waterlogged=false]");
        for (int y = F + 1; y <= SneakHouse.TOP + 2; y++) bp.set(h.x(h.ladderX(), -2), y, h.z(h.ladderX(), -2), ladder);
        // Back snow ramp up to the eave (smooth climbable route)
        for (int k = 0; k <= 11; k++) {
            int lz = -3 - k;
            double surf = (SneakHouse.TOP + 2) - 0.6 * k;
            for (int lx = W - 4; lx <= W - 1; lx++) {
                boolean core = lx >= W - 3 && lx <= W - 2;
                double sf = core ? surf : Math.max(F + 1, surf - 1.2);
                int x = h.x(lx, lz), z = h.z(lx, lz);
                int full = (int) Math.floor(sf);
                for (int y = F + 1; y < full; y++) bp.set(x, y, z, Palette.SNOW_BLOCK);
                int layers = (int) Math.round((sf - full) * 8);
                bp.set(x, full, z, layers > 0 ? Palette.snowLayer(layers) : Palette.AIR);
            }
        }
        // Firewood stack
        BlockData logs = Palette.axis("spruce_log", h.axisX());
        for (int lx = 0; lx <= 2; lx++) {
            bp.set(h.x(lx, -4), F + 1, h.z(lx, -4), logs);
            if (lx < 2) bp.set(h.x(lx, -4), F + 2, h.z(lx, -4), logs);
        }
        spruce(bp, h.x(1, -10), F + 1, h.z(1, -10), 9, SEED + 700 + h.index);
    }

    // --------------------------------------------------------------------------------- gardens & back loops

    private static void gardensAndBackRoutes(Blueprint bp) {
        // Trodden back-garden snow paths behind West (x ~ -25) & East (x ~ +25) rows forming a ground loop!
        Pattern path = mix(SEED + 780, "coarse_dirt", "gravel", "andesite");
        for (int z = -34; z <= 32; z++) {
            for (int bx : new int[]{-25, 25}) {
                for (int dx = -1; dx <= 0; dx++) {
                    int x = bx + dx;
                    if (!bp.solid(x, G + 1, z)) {
                        bp.set(x, G, z, path.at(x, G, z));
                        bp.set(x, G + 1, z, Palette.AIR);
                    }
                }
            }
        }
        // Subtle garden spruce pines tucked near perimeter corners
        Random r = new Random(SEED + 801);
        int[][] trees = {{-34, -52}, {34, -52}, {-34, 24}, {34, 22}, {-33, 50}, {33, 50}, {-19, 51}, {19, 51}};
        for (int[] t : trees) spruce(bp, t[0], topY(t[0], t[1]) + 1, t[1], 10 + r.nextInt(5), r.nextLong());
    }

    // --------------------------------------------------------------------------------- in-world rooftop bridges (NO street candy pillars!)

    private static void rooftopBridges(Blueprint bp) {
        // 1. Rope Suspension Bridges from Santa's Hill (z = -40, y = 77) onto H1 (x=-13, z=-31, y=76) & H2 (x=+13, z=-29, y=78)
        ropeBridgeZ(bp, -13, -40, -31, 77, 76);
        ropeBridgeZ(bp, 13, -40, -29, 77, 78);

        // 2. Stepped Timber Skywalks along West spine (H1 -> H3 -> H5) and East spine (H2 -> H4 -> H6)
        //    Handles both X-offset (staggered setbacks!) and Y-height changes cleanly with 3-wide landings!
        steppedSkywalk(bp, -13, -19, 76, -11, -13, 77); // H1 -> H3
        steppedSkywalk(bp, -11, 1, 77, -15, 6, 78);     // H3 -> H5
        steppedSkywalk(bp, 13, -17, 78, 15, -11, 79);   // H2 -> H4
        steppedSkywalk(bp, 15, 3, 79, 11, 8, 77);       // H4 -> H6

        // 3. Cross Bridge A (North-Mid, z = -15): Arched Stone Bridge spanning high over curving street (ZERO pillars!)
        archedStoneBridgeX(bp, -12, 14, -15, 77);

        // 4. Cross Bridge B (South-Mid, z = +5): Covered Timber Skywalk truss spanning cleanly over street (ZERO pillars!)
        coveredTimberSkywalkX(bp, -13, 13, 5, 78);

        // 5. Second Route / South Loop: Open Timber Catwalk Terrace linking H5 (-15, z=22) -> Square Arch -> H6 (+11, z=24)
        archedStoneBridgeX(bp, -15, 11, 24, 77);
    }

    /** In-world rope suspension bridge along Z with sagging chain ropes &amp; timber planks. */
    private static void ropeBridgeZ(Blueprint bp, int x, int z1, int z2, int y1, int y2) {
        int a = Math.min(z1, z2), b = Math.max(z1, z2);
        int len = Math.max(1, b - a);
        for (int z = a; z <= b; z++) {
            double frac = (double) (z - a) / len;
            double sag = -0.8 * Math.sin(frac * Math.PI);
            int y = (int) Math.round(y1 + (y2 - y1) * frac + sag);
            for (int o = -1; o <= 1; o++) {
                bp.set(x + o, y, z, o == 0 ? Palette.SPRUCE_PLANKS : Palette.of("stripped_spruce_log[axis=z]"));
                bp.set(x + o, y + 1, z, o == 0 ? Palette.AIR : Palette.of("spruce_fence"));
                bp.set(x + o, y + 2, z, Palette.AIR);
                bp.set(x + o, y + 3, z, Palette.AIR);
            }
            if (z == a || z == b) {
                for (int o : new int[]{-1, 1}) {
                    bp.set(x + o, y + 2, z, Palette.of("spruce_fence"));
                    bp.set(x + o, y + 3, z, Palette.LANTERN);
                }
            } else {
                // Overhead rope chain cable sagging between bridge posts
                int ropeY = (int) Math.round(y1 + (y2 - y1) * frac + 2.4 - 0.8 * Math.sin(frac * Math.PI));
                for (int o : new int[]{-1, 1}) bp.set(x + o, ropeY, z, Palette.chain('z'));
            }
        }
    }

    /** Braced timber skywalk connecting two staggered roof ridges with smooth X-bend &amp; Y-step. */
    private static void steppedSkywalk(Blueprint bp, int x1, int z1, int y1, int x2, int z2, int y2) {
        int zMin = Math.min(z1, z2), zMax = Math.max(z1, z2);
        int steps = Math.max(1, zMax - zMin);
        int prevX = x1;
        for (int z = zMin; z <= zMax; z++) {
            double frac = (double) (z - zMin) / steps;
            int cx = (int) Math.round(x1 + (x2 - x1) * frac);
            int cy = (int) Math.round(y1 + (y2 - y1) * frac);
            int xLo = Math.min(cx, prevX) - 1, xHi = Math.max(cx, prevX) + 1;
            for (int x = xLo; x <= xHi; x++) {
                boolean rail = (x == xLo || x == xHi);
                bp.set(x, cy, z, rail ? Palette.DARK_OAK_PLANKS : Palette.SPRUCE_PLANKS);
                bp.set(x, cy + 1, z, rail ? Palette.of("spruce_fence") : Palette.AIR);
                bp.set(x, cy + 2, z, Palette.AIR);
                bp.set(x, cy + 3, z, Palette.AIR);
                if (rail && (z == zMin || z == zMax)) bp.set(x, cy + 2, z, Palette.LANTERN);
            }
            // Braced timber knee-strut underneath bridge ends
            if (z == zMin + 1 || z == zMax - 1) {
                bp.set(cx, cy - 1, z, Palette.DARK_OAK_PLANKS);
                bp.set(cx, cy - 2, z, Palette.HANGING_LANTERN);
            }
            prevX = cx;
        }
    }

    /** Arched stone bridge spanning cleanly across the street with zero street pillars! */
    private static void archedStoneBridgeX(Blueprint bp, int x1, int x2, int z, int baseY) {
        int a = Math.min(x1, x2), b = Math.max(x1, x2);
        int span = Math.max(1, b - a);
        for (int x = a; x <= b; x++) {
            double frac = (double) (x - a) / span;
            int arch = (int) Math.round(2.0 * Math.sin(frac * Math.PI));
            int y = baseY + arch;
            for (int o = -1; o <= 1; o++) {
                boolean edge = (o != 0);
                bp.set(x, y, z + o, edge ? Palette.of(Material.TUFF_BRICKS) : Palette.of(Material.STONE_BRICKS));
                bp.set(x, y - 1, z + o, edge ? Palette.of(Material.DEEPSLATE_BRICKS) : Palette.of(Material.STONE_BRICKS));
                bp.set(x, y + 1, z + o, edge ? Palette.of("stone_brick_wall") : Palette.AIR);
                bp.set(x, y + 2, z + o, Palette.AIR);
                bp.set(x, y + 3, z + o, Palette.AIR);
            }
            // Hanging lanterns under the arch rib (high above street!)
            if (x == (a + b) / 2 || Math.abs(x - (a + b) / 2) == 6) {
                bp.set(x, y - 2, z, Palette.HANGING_LANTERN);
                bp.set(x, y + 2, z - 1, Palette.LANTERN);
                bp.set(x, y + 2, z + 1, Palette.LANTERN);
            }
        }
    }

    /** Covered timber skywalk truss spanning across the street with zero street pillars! */
    private static void coveredTimberSkywalkX(Blueprint bp, int x1, int x2, int z, int y) {
        int a = Math.min(x1, x2), b = Math.max(x1, x2);
        for (int x = a; x <= b; x++) {
            for (int o = -1; o <= 1; o++) {
                boolean edge = (o != 0);
                bp.set(x, y, z + o, edge ? Palette.DARK_OAK_PLANKS : Palette.SPRUCE_PLANKS);
                bp.set(x, y + 1, z + o, edge ? Palette.of("spruce_fence") : Palette.AIR);
                bp.set(x, y + 2, z + o, Palette.AIR);
                bp.set(x, y + 3, z + o, Palette.AIR);
            }
            // Overhead open timber truss frame every 4 blocks
            if ((x - a) % 4 == 0) {
                for (int o : new int[]{-1, 1}) {
                    bp.set(x, y + 2, z + o, Palette.of("spruce_fence"));
                    bp.set(x, y + 3, z + o, Palette.DARK_OAK_PLANKS);
                }
                bp.set(x, y + 4, z, Palette.DARK_OAK_PLANKS);
                bp.set(x, y + 4, z - 1, Palette.stairs("spruce_stairs", Dir.SOUTH, false));
                bp.set(x, y + 4, z + 1, Palette.stairs("spruce_stairs", Dir.NORTH, false));
                bp.set(x, y + 5, z, Palette.snowLayer(3));
                bp.set(x, y + 3, z, Palette.HANGING_LANTERN);
            }
            // Underside truss beam
            if ((x - a) % 6 == 3) bp.set(x, y - 1, z, Palette.HANGING_LANTERN);
        }
    }

    // --------------------------------------------------------------------------------- street lamps & boundary

    private static void timberLamp(Blueprint bp, int x, int y, int z, Dir arm) {
        bp.set(x, y, z, Palette.of("deepslate_brick_wall"));
        bp.set(x, y + 1, z, Palette.of("spruce_fence"));
        bp.set(x, y + 2, z, Palette.of("spruce_fence"));
        bp.set(x, y + 3, z, Palette.of("spruce_fence"));
        bp.set(x, y + 4, z, Palette.of("spruce_slab[type=bottom]"));
        bp.set(x + arm.dx, y + 3, z + arm.dz, Palette.of("spruce_fence"));
        bp.set(x + arm.dx, y + 2, z + arm.dz, Palette.HANGING_LANTERN);
    }

    private static void streetLamps(Blueprint bp) {
        // Warm timber-and-stone bracket lanterns hugging the curving street curbs (NO red/white poles, NO light spam!)
        for (int z : new int[]{-28, -16, -2, 12, 24}) {
            int cx = streetCenterX(z);
            timberLamp(bp, cx - 4, G + 1, z, Dir.EAST);
            timberLamp(bp, cx + 4, G + 1, z, Dir.WEST);
        }
        // Delicate warm festoon garlands across the curving street
        for (int z : new int[]{-20, -4, 15}) {
            int cx = streetCenterX(z);
            Decor.stringLights(bp, new Pos(cx - 4, SneakHouse.TOP + 1, z),
                    new Pos(cx + 4, SneakHouse.TOP + 1, z), 1.3, SEED + 900 + z, 3);
        }
    }

    private static void boundaryFence(Blueprint bp) {
        List<int[]> line = new ArrayList<>();
        for (int x = -IX; x <= IX; x++) {
            line.add(new int[]{x, IZ0});
            line.add(new int[]{x, IZ1});
        }
        for (int z = IZ0 + 1; z < IZ1; z++) {
            line.add(new int[]{-IX, z});
            line.add(new int[]{IX, z});
        }
        for (int[] p : line) {
            int x = p[0], z = p[1];
            if (Math.abs(x) <= PX && z == IZ0) continue;
            int y = topY(x, z) + 1;
            boolean post = (Math.floorMod(x, 8) == 0 && (z == IZ0 || z == IZ1))
                    || (Math.floorMod(z, 8) == 0 && Math.abs(x) == IX);
            if (post) {
                bp.set(x, y, z, Palette.axis("dark_oak_log", 'y'));
                bp.set(x, y + 1, z, Palette.LANTERN);
            } else {
                bp.set(x, y, z, Palette.of("spruce_fence"));
            }
        }
    }

    // --------------------------------------------------------------------------------- path safety checks

    /** Returns warnings if any watcher lane or runtime cell (spot, presents, eave bulbs, chimney hide) is broken. */
    static List<String> checkPaths(Blueprint bp) {
        List<String> out = new ArrayList<>();
        for (SneakHouse h : HOUSES) {
            // Runtime cell checks: delivery spot, 6 present cells (y 65-66), eave bulbs (gray_stained_glass), closed shaft (> y 66)
            int[] sp = h.spot();
            if (!bp.solid(sp[0], sp[1], sp[2])) {
                out.add("house " + (h.index + 1) + " delivery spot not solid at " + sp[0] + "," + sp[1] + "," + sp[2]);
            }
            for (int[] pr : h.presents()) {
                for (int y = pr[1]; y <= pr[1] + 1; y++) {
                    BlockData d = bp.get(pr[0], y, pr[2]);
                    if (d != null && !d.getMaterial().isAir()) {
                        out.add("house " + (h.index + 1) + " present cell blocked by " + d.getMaterial() + " at " + pr[0] + "," + y + "," + pr[2]);
                    }
                }
            }
            for (int[] rl : h.roofLights()) {
                BlockData d = bp.get(rl[0], rl[1], rl[2]);
                if (d == null || d.getMaterial() != Material.GRAY_STAINED_GLASS) {
                    out.add("house " + (h.index + 1) + " eave bulb not gray_stained_glass at " + rl[0] + "," + rl[1] + "," + rl[2]
                            + " (got " + (d == null ? "null" : d.getMaterial()) + ")");
                }
            }
            // Chimney shaft closed above y 66 (y 67..69)
            for (int y = SneakHouse.FLOOR + 3; y < SneakHouse.TOP; y++) {
                for (int[] nb : new int[][]{{h.fx - 1, 0}, {h.fx + 1, 0}, {h.fx, -1}, {h.fx, 1}}) {
                    if (!bp.solid(h.x(nb[0], nb[1]), y, h.z(nb[0], nb[1]))) {
                        out.add("house " + (h.index + 1) + " chimney shaft open at y=" + y);
                        break;
                    }
                }
            }
            for (SneakHouse.WatcherSpec s : h.watchers) {
                double[][] p = h.path(s);
                List<double[]> keepOut = new ArrayList<>();
                keepOut.add(new double[]{sp[0] + 0.5, sp[2] + 0.5, 1.9, 0});
                if (h.island >= 0) {
                    for (int lx = h.island; lx < h.island + h.islandW; lx++) {
                        keepOut.add(new double[]{h.x(lx, 4) + 0.5, h.z(lx, 4) + 0.5, 1.3, 1});
                    }
                }
                for (int i = 0; i < p.length; i++) {
                    double[] a = p[i], b = p[(i + 1) % p.length];
                    double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
                    for (double t = 0; t <= len; t += 0.25) {
                        double x = a[0] + (b[0] - a[0]) * t / Math.max(0.001, len);
                        double z = a[1] + (b[1] - a[1]) * t / Math.max(0.001, len);
                        boolean hit = false;
                        for (double[] k : keepOut) {
                            if (Math.hypot(x - k[0], z - k[1]) < k[2]) {
                                out.add("house " + (h.index + 1) + " " + s.nameKey() + " walks within " + k[2] + " of the "
                                        + (k[3] == 0 ? "delivery spot" : "island cover"));
                                hit = true;
                                break;
                            }
                        }
                        if (hit) {
                            i = p.length;
                            break;
                        }
                    }
                }
                for (int i = 0; i < p.length; i++) {
                    double[] a = p[i], b = p[(i + 1) % p.length];
                    double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
                    for (double t = 0; t <= len; t += 0.25) {
                        double x = a[0] + (b[0] - a[0]) * t / Math.max(0.001, len);
                        double z = a[1] + (b[1] - a[1]) * t / Math.max(0.001, len);
                        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
                        // Also verify flat solid floor at y = 64!
                        if (!bp.solid(bx, SneakHouse.FLOOR, bz)) {
                            out.add("house " + (h.index + 1) + " " + s.nameKey() + " missing floor at " + bx + "," + SneakHouse.FLOOR + "," + bz);
                            t = len + 1;
                            break;
                        }
                        for (int y = SneakHouse.FLOOR + 1; y <= SneakHouse.FLOOR + 2; y++) {
                            BlockData d = bp.get(bx, y, bz);
                            if (d != null && !d.getMaterial().isAir() && !d.getMaterial().name().endsWith("_CARPET")
                                    && d.getMaterial() != Material.LIGHT && d.getMaterial() != Material.PEARLESCENT_FROGLIGHT) {
                                out.add("house " + (h.index + 1) + " " + s.nameKey() + " crosses " + d.getMaterial() + " at " + bx + "," + y + "," + bz);
                                t = len + 1;
                                break;
                            }
                        }
                    }
                }
            }
        }
        return out;
    }
}
