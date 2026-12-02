package net.petsmc.xmas.games.sneak;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Decor;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Pattern;
import net.petsmc.xmas.build.Pos;
import net.petsmc.xmas.build.Shapes;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Fence;
import org.bukkit.block.data.type.Gate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The Christmas Eve village of Santa's Sneak, built by code. One village is built at local
 * coordinates around (0, 64, 0) and pasted once per instance at {@link #origin(int)}.
 * <pre>
 *  north (-z)   Santa's hill: plateau x -14..14, z -58..-40, top y 77 (sleigh, reindeer, start)
 *               staircase down the hill at x -1..1 (z -44 -> -32), plank bridges to the first roofs
 *  street       x -4..4 (sidewalks x +-5), z -31..24; three houses each side, doors facing the street
 *               west row (door east)  H1 z -30..-18, H3 z -13..1, H5 z 6..22   (x -16..-6)
 *               east row (door west)  H2, H4, H6 mirrored                        (x 6..16)
 *               roof ridges at y 77 (x +-11) joined by plank bridges; a cross bridge at z 8
 *  south        town square z 25..51: big tree (0, 38), frozen pond (-24, 38), giant snowman
 *  edge         spruce fence on the rectangle x +-34, z -58..52; snowy hills and forest beyond
 * </pre>
 * Everything here is pure computation (async-safe): Blueprint, Shapes, Decor, Palette only.
 */
final class SneakVillage {

    private SneakVillage() {
    }

    static final long SEED = 0x5A47A5EEL;
    /** Ground block y. */
    static final int G = 64;
    /** Fenced village rectangle. */
    static final int IX = 34, IZ0 = -58, IZ1 = 52;
    /** Whole built area of one instance. */
    static final int OX = 50, OZ0 = -74, OZ1 = 68;
    /** Instance spacing (blocks) on a 2-column grid. */
    static final int SPACING = 256;
    /** Hill plateau: height above G, rectangle. */
    static final int PLATEAU = 13, PX = 14, PZ0 = -58, PZ1 = -40;
    /** Start next to the sleigh: x, y, z, yaw. */
    static final double[] START = {0.5, G + PLATEAU + 1, -47.5, 0};
    /** Middle of the village (fireworks). */
    static final double[] CENTRE = {0.5, G + 1, -2.5};

    // --------------------------------------------------------------------------------- houses

    private static SneakHouse.WatcherSpec kid(String name, double speed, double doze, int[][] path) {
        return new SneakHouse.WatcherSpec(name, true, speed, doze, path);
    }

    private static SneakHouse.WatcherSpec parent(String name, double speed, double doze, int[][] path) {
        return new SneakHouse.WatcherSpec(name, false, speed, doze, path);
    }

    /**
     * The six houses in delivery order (difficulty ramps up). Lanes (local cells, see SneakHouse) keep
     * at least 2 blocks from the delivery spot (W-6, 5), off the island's hearth side (lz 4) and off
     * the present cells, so a hidden or delivering Santa is never bumped by a lane. A model of
     * Watcher.java (scratch sim, notice meter 10 ticks, walking hearth -> spot) gives the share of
     * moments the walk is clear: 77% / 66% / 54% / 47% / 39% / 28% for houses 1-6.
     */
    static final List<SneakHouse> HOUSES = List.of(
            new SneakHouse(0, -11, -24, Dir.EAST, 11, false, 0, List.of(
                    kid("sleepy-kid", 0.6, 0.55, new int[][]{{1, 4, 70}, {1, 7, 50}, {4, 7, 70}, {1, 7, 50}}))),
            new SneakHouse(1, 11, -24, Dir.WEST, 11, true, 1, List.of(
                    kid("tommy", 0.9, 0.25, new int[][]{{1, 3, 40}, {3, 3, 30}, {3, 7, 30}, {7, 7, 40}, {3, 7, 30}, {1, 7, 30}}))),
            new SneakHouse(2, -11, -6, Dir.EAST, 13, true, 2, List.of(
                    kid("little-sue", 0.8, 0.3, new int[][]{{2, 7, 40}, {9, 7, 40}}),
                    kid("billy", 0.6, 0.45, new int[][]{{7, 3, 60}, {10, 3, 60}}))),
            new SneakHouse(3, 11, -6, Dir.WEST, 13, false, 3, List.of(
                    kid("jimmy", 1.0, 0.2, new int[][]{{2, 3, 30}, {2, 7, 30}, {9, 7, 30}, {2, 7, 30}}),
                    kid("rosie", 0.8, 0.3, new int[][]{{7, 3, 50}, {10, 3, 50}}))),
            new SneakHouse(4, -11, 14, Dir.EAST, 15, false, 4, List.of(
                    kid("noah", 0.9, 0.25, new int[][]{{2, 3, 40}, {2, 7, 40}, {11, 7, 40}, {2, 7, 40}}),
                    parent("dad", 0.85, 0.15, new int[][]{{8, 3, 70}, {12, 3, 70}}))),
            new SneakHouse(5, 11, 14, Dir.WEST, 15, true, 5, List.of(
                    kid("ellie", 1.0, 0.2, new int[][]{{2, 7, 30}, {11, 7, 30}}),
                    kid("max", 0.8, 0.3, new int[][]{{3, 4, 50}, {3, 6, 50}}),
                    parent("mum", 1.35, 0.06, new int[][]{{8, 3, 30}, {12, 3, 30}}))));

    /** Family colour of each house (chimney crown, hotbar present): matches SantaSneakGame's present items. */
    static final String[] FAMILY_CONCRETE = {"red_concrete", "lime_concrete", "light_blue_concrete", "magenta_concrete",
            "yellow_concrete", "orange_concrete"};

    /** Instance origin {x, z}. */
    static int[] origin(int i) {
        return new int[]{(i % 2) * SPACING, (i / 2) * SPACING};
    }

    // --------------------------------------------------------------------------------- styles

    /** Wall/roof materials of one house. */
    private record Style(Pattern wall, String frameLog, BlockData frameBlock, boolean candyCorners, Pattern base,
                         String roof, Pattern gable, Pattern chimney, Pattern floor, BlockData ceiling,
                         String beds, String chairs) {
    }

    private static Pattern mix(long seed, String... ids) {
        List<BlockData> l = new ArrayList<>();
        for (String s : ids) l.add(Palette.of(s));
        return Pattern.random(seed, l);
    }

    private static Style style(int i) {
        Pattern stoneBase = mix(SEED + 1, "stone_bricks", "stone_bricks", "cobblestone", "andesite", "cracked_stone_bricks");
        return switch (i) {
            case 0 -> new Style(mix(SEED + 10, "calcite", "calcite", "white_terracotta", "smooth_quartz", "calcite"),
                    "stripped_dark_oak_log", null, false, stoneBase, "dark_oak_stairs",
                    Pattern.of(Palette.DARK_OAK_PLANKS), mix(SEED + 11, "bricks", "bricks", "bricks", "mud_bricks"),
                    mix(SEED + 12, "spruce_planks", "spruce_planks", "dark_oak_planks"), Palette.SPRUCE_PLANKS,
                    "red", "spruce_stairs");
            case 1 -> new Style(mix(SEED + 20, "spruce_planks", "spruce_planks", "spruce_planks", "stripped_spruce_wood"),
                    "stripped_dark_oak_log", null, false, stoneBase, "deepslate_tile_stairs",
                    Pattern.of(Palette.SPRUCE_PLANKS), mix(SEED + 21, "stone_bricks", "stone_bricks", "cracked_stone_bricks"),
                    mix(SEED + 22, "birch_planks", "birch_planks", "stripped_birch_wood"), Palette.of("birch_planks"),
                    "light_blue", "birch_stairs");
            case 2 -> new Style(mix(SEED + 30, "bricks", "bricks", "bricks", "bricks", "mud_bricks"),
                    null, Palette.STONE_BRICKS, false, stoneBase, "deepslate_brick_stairs",
                    mix(SEED + 31, "bricks", "bricks", "mud_bricks"), mix(SEED + 32, "stone_bricks", "cracked_stone_bricks"),
                    mix(SEED + 33, "oak_planks", "oak_planks", "stripped_oak_wood"), Palette.of("oak_planks"),
                    "green", "oak_stairs");
            case 3 -> new Style(Pattern.of(Palette.BROWN_TERRACOTTA), null, Palette.WHITE, true,
                    mix(SEED + 40, "red_nether_bricks", "nether_bricks"), "red_nether_brick_stairs",
                    Pattern.of(Palette.BROWN_TERRACOTTA), mix(SEED + 41, "bricks", "red_nether_bricks"),
                    mix(SEED + 42, "dark_oak_planks", "spruce_planks"), Palette.DARK_OAK_PLANKS,
                    "pink", "dark_oak_stairs");
            case 4 -> new Style(mix(SEED + 50, "stone_bricks", "stone_bricks", "cobblestone", "andesite", "cracked_stone_bricks", "tuff_bricks"),
                    "stripped_spruce_log", null, false, mix(SEED + 51, "cobblestone", "mossy_cobblestone", "cobblestone"),
                    "dark_oak_stairs", Pattern.of(Palette.SPRUCE_PLANKS), mix(SEED + 52, "cobblestone", "stone_bricks"),
                    mix(SEED + 53, "spruce_planks", "spruce_planks", "stripped_spruce_wood"), Palette.SPRUCE_PLANKS,
                    "yellow", "spruce_stairs");
            default -> new Style(mix(SEED + 60, "red_terracotta", "red_terracotta", "red_terracotta", "red_nether_bricks"),
                    null, Palette.of("white_concrete"), false, stoneBase, "polished_blackstone_brick_stairs",
                    Pattern.of(Palette.of("red_terracotta")), mix(SEED + 61, "bricks", "bricks", "stone_bricks"),
                    mix(SEED + 62, "dark_oak_planks", "dark_oak_planks", "stripped_dark_oak_wood"), Palette.DARK_OAK_PLANKS,
                    "white", "dark_oak_stairs");
        };
    }

    // --------------------------------------------------------------------------------- build entry

    /** The whole map: one copy of the village per instance. Runs async. */
    static Blueprint replicate(Blueprint one, int instances) {
        if (instances <= 1) return one;
        Blueprint all = new Blueprint(one.count() * instances + 64);
        for (int i = 0; i < instances; i++) {
            int[] o = origin(i);
            all.merge(one, o[0], 0, o[1]);
        }
        return all;
    }

    /** Builder context: the blueprint plus fence posts to connect at the end. */
    private static final class Ctx {
        final Blueprint bp;
        final List<int[]> fences = new ArrayList<>();

        Ctx(Blueprint bp) {
            this.bp = bp;
        }

        void set(int x, int y, int z, BlockData d) {
            bp.set(x, y, z, d);
        }

        void set(int x, int y, int z, String s) {
            bp.set(x, y, z, Palette.of(s));
        }

        void fence(int x, int y, int z, String type) {
            bp.set(x, y, z, Palette.of(type));
            fences.add(new int[]{x, y, z});
        }

        /** Connects every recorded fence to neighbouring fences, gates and full blocks. */
        void finishFences() {
            Dir[] dirs = {Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST};
            for (int[] p : fences) {
                BlockData d = bp.get(p[0], p[1], p[2]);
                if (!(d instanceof Fence)) continue;
                StringBuilder sb = new StringBuilder(d.getMaterial().getKey().getKey()).append('[');
                for (int i = 0; i < 4; i++) {
                    Dir dd = dirs[i];
                    BlockData n = bp.get(p[0] + dd.dx, p[1], p[2] + dd.dz);
                    boolean con = n != null && (n instanceof Fence || n instanceof Gate || n.getMaterial().isOccluding());
                    if (i > 0) sb.append(',');
                    sb.append(dd.id()).append('=').append(con);
                }
                bp.set(p[0], p[1], p[2], Palette.of(sb.append(']').toString()));
            }
        }
    }

    /** One village at local coordinates. Runs async. */
    static Blueprint village() {
        Ctx c = new Ctx(new Blueprint(420_000));
        ground(c);
        forest(c);
        hill(c);
        street(c);
        plaza(c);
        for (SneakHouse h : HOUSES) house(c, h, style(h.style));
        gardens(c);
        bridges(c);
        streetDecor(c);
        boundary(c);
        c.finishFences();
        return c.bp;
    }

    // --------------------------------------------------------------------------------- terrain

    static double berm(int x, int z) {
        double dx = Math.max(0, Math.abs(x) - IX), dz = Math.max(0, Math.max(IZ0 - z, z - IZ1));
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d <= 0) return 0;
        double h = Math.min(11, 0.45 * d + 0.03 * d * d);
        h += (Shapes.noise2(SEED + 3, x, z, 7) - 0.5) * 3 * Math.min(1, d / 5);
        return Math.max(0, h);
    }

    static double hillH(int x, int z) {
        double dx = Math.max(0, Math.abs(x) - PX), dz = Math.max(0, Math.max(PZ0 - z, z - PZ1));
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d == 0) return PLATEAU;
        double h = PLATEAU - d * 1.7 + (Shapes.noise2(SEED + 9, x, z, 4) - 0.5) * 2.0;
        return Math.max(0, h);
    }

    static double height(int x, int z) {
        return Math.max(berm(x, z), hillH(x, z));
    }

    /** Top solid block y at a column. */
    static int topY(int x, int z) {
        return G + (int) Math.floor(height(x, z));
    }

    private static void ground(Ctx c) {
        Pattern rock = mix(SEED + 5, "stone", "stone", "andesite", "cobblestone", "tuff", "packed_ice", "stone");
        for (int x = -OX; x <= OX; x++)
            for (int z = OZ0; z <= OZ1; z++) {
                double h = height(x, z);
                int hi = (int) Math.floor(h);
                int top = G + hi;
                double slope = Math.abs(height(x + 1, z) - height(x - 1, z)) + Math.abs(height(x, z + 1) - height(x, z - 1));
                boolean steep = slope > 2.4;
                int bottom = Math.max(G - 1, top - 6);
                for (int y = bottom; y <= top; y++) {
                    BlockData b = y == top || (!steep && y >= top - 1) ? Palette.SNOW_BLOCK : rock.at(x, y, z);
                    c.set(x, y, z, b);
                }
                if (hi > 0) {
                    int layers = (int) Math.round((h - hi) * 8);
                    if (layers >= 1) c.set(x, top + 1, z, Palette.snowLayer(Math.min(7, layers)));
                } else {
                    double n = Shapes.noise2(SEED + 7, x, z, 6);
                    if (n > 0.6) c.set(x, G + 1, z, Palette.snowLayer(n > 0.78 ? 2 : 1));
                }
            }
    }

    /** A plain snowy spruce (forest), standing on (x, y, z) = first trunk block. */
    static void spruce(Blueprint bp, int x, int y, int z, int h, long seed) {
        int trunkTop = y + h - 3;
        for (int yy = y; yy <= trunkTop; yy++) bp.set(x, yy, z, Palette.SPRUCE_LOG);
        int leafBottom = y + Math.max(2, h / 5);
        int top = y + h - 1;
        double baseR = Math.max(1.6, h * 0.27);
        int tiers = Math.max(2, h / 4);
        for (int yy = leafBottom; yy <= top; yy++) {
            double t = (yy - leafBottom) / (double) Math.max(1, top - leafBottom);
            double tierPos = (t * tiers) % 1.0;
            double r = yy == top ? 0.2 : (baseR * (1 - t) + 0.4) * (1.0 - 0.35 * tierPos);
            int ir = (int) Math.ceil(r) + 1;
            for (int dx = -ir; dx <= ir; dx++)
                for (int dz = -ir; dz <= ir; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    double jag = (Shapes.rand01(seed, x + dx, yy, z + dz) - 0.5) * 0.8;
                    if (d > r + jag && !(dx == 0 && dz == 0)) continue;
                    if (dx == 0 && dz == 0 && yy <= trunkTop) continue;
                    double q = Shapes.rand01(seed + 1, x + dx, yy, z + dz);
                    bp.set(x + dx, yy, z + dz, q < 0.08 && d > r * 0.6 ? Palette.SNOW_BLOCK
                            : q < 0.25 ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES);
                }
        }
        // snow caps on exposed tops
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++)
                for (int yy = top; yy >= leafBottom; yy--) {
                    BlockData d = bp.get(x + dx, yy, z + dz);
                    if (d == null || d.getMaterial().isAir()) continue;
                    Material m = d.getMaterial();
                    if ((m == Material.SPRUCE_LEAVES || m == Material.DARK_OAK_LEAVES || m == Material.SNOW_BLOCK)
                            && !bp.solid(x + dx, yy + 1, z + dz)
                            && Shapes.rand01(seed + 2, x + dx, yy, z + dz) < 0.7) {
                        bp.set(x + dx, yy + 1, z + dz, Palette.snowLayer(1 + (int) (Shapes.rand01(seed + 3, dx, yy, dz) * 3)));
                    }
                    break;
                }
    }

    private static void forest(Ctx c) {
        Random r = new Random(SEED + 100);
        List<int[]> pts = Shapes.scatter(r, -OX + 2, OZ0 + 2, OX - 2, OZ1 - 2, 700, 4.2);
        int lit = 0;
        for (int[] p : pts) {
            int x = p[0], z = p[1];
            double dx = Math.max(0, Math.abs(x) - IX), dz = Math.max(0, Math.max(IZ0 - z, z - IZ1));
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d < 1.8) continue;
            int h = 7 + (int) Math.min(5, d * 0.3) + r.nextInt(4);
            long s = r.nextLong();
            // now and then a decorated tree at the forest's edge, so the dark ring has some sparkle
            if (d < 7 && (Shapes.hash(s, 1, 2, 3) & 7) == 0) {
                Decor.christmasTree(c.bp, x, topY(x, z) + 1, z, h, s);
                lit++;
            } else {
                spruce(c.bp, x, topY(x, z) + 1, z, h, s);
            }
        }
        if (lit == 0) Decor.christmasTree(c.bp, -IX - 3, topY(-IX - 3, 0) + 1, 0, 9, SEED + 101);
    }

    // --------------------------------------------------------------------------------- hill + sleigh

    private static void hill(Ctx c) {
        int top = G + PLATEAU;               // 77
        // staircase cut into the hill: x -1..1, z -32 (y 65) .. -44 (y 77)
        for (int k = 0; k <= 12; k++) {
            int z = -32 - k, y = G + 1 + k;
            for (int x = -1; x <= 1; x++) {
                for (int yy = Math.max(G, y - 3); yy < y; yy++) c.set(x, yy, z, Palette.STONE_BRICKS);
                c.set(x, y, z, Palette.stairs("spruce_stairs", Dir.NORTH, false));
                for (int yy = y + 1; yy <= y + 5; yy++) c.set(x, yy, z, Palette.AIR);
            }
            // side walls of the cut: snowy stone, a lantern post every 4 steps
            for (int sx : new int[]{-2, 2}) {
                int ty = Math.max(topY(sx, z), y);
                for (int yy = y - 2; yy <= ty; yy++) c.set(sx, yy, z, yy == ty ? Palette.SNOW_BLOCK : Palette.STONE_BRICKS);
                c.set(sx, ty + 1, z, Palette.AIR);
                if (k % 4 == 1) {
                    c.fence(sx, ty + 1, z, "spruce_fence");
                    c.set(sx, ty + 2, z, Palette.LANTERN);
                }
            }
        }
        // plateau railing (fences) with openings for the stairs and both bridges
        for (int x = -PX; x <= PX; x++) {
            railing(c, x, top + 1, PZ0);
            boolean open = (x >= -2 && x <= 2) || (x >= -12 && x <= -10) || (x >= 10 && x <= 12);
            if (!open) railing(c, x, top + 1, PZ1);
        }
        for (int z = PZ0; z <= PZ1; z++) {
            railing(c, -PX, top + 1, z);
            railing(c, PX, top + 1, z);
        }
        // lantern posts on the corners and beside the openings
        for (int[] p : new int[][]{{-PX, PZ0}, {PX, PZ0}, {-PX, PZ1}, {PX, PZ1}, {-3, PZ1}, {3, PZ1}, {-9, PZ1}, {9, PZ1},
                {-13, PZ1}, {13, PZ1}}) {
            c.set(p[0], top + 1, p[1], Palette.axis("spruce_log", 'y'));
            c.set(p[0], top + 2, p[1], Palette.LANTERN);
        }
        // plateau surface texture: snow with a few snow layers
        for (int x = -PX + 1; x <= PX - 1; x++)
            for (int z = PZ0 + 1; z <= PZ1 - 1; z++) {
                if (Shapes.noise2(SEED + 70, x, z, 5) > 0.66) c.set(x, top + 1, z, Palette.snowLayer(1));
            }
        // a trodden plank path: a row past the sleigh to the stairs and branches to both bridges
        Pattern boards = mix(SEED + 71, "spruce_planks", "spruce_planks", "stripped_spruce_wood", "spruce_planks");
        List<int[]> path = new ArrayList<>();
        for (int x = -12; x <= 12; x++) for (int z = -48; z <= -46; z++) path.add(new int[]{x, z});
        for (int z = -45; z <= -41; z++) for (int o = -1; o <= 1; o++) {
            path.add(new int[]{-11 + o, z});
            path.add(new int[]{11 + o, z});
        }
        for (int x = -1; x <= 1; x++) path.add(new int[]{x, -45});
        for (int[] p : path) {
            c.set(p[0], top, p[1], boards.at(p[0], top, p[1]));
            c.set(p[0], top + 1, p[1], Shapes.rand01(SEED + 72, p[0], 0, p[1]) < 0.18 ? Palette.snowLayer(1) : Palette.AIR);
        }
        // sleigh + reindeer facing east along the back of the plateau
        sleigh(c, new Frame(-11, top + 1, -57, Dir.EAST));
        reindeer(c, new Frame(-1, top + 1, -57, Dir.EAST), false);
        reindeer(c, new Frame(-1, top + 1, -54, Dir.EAST), false);
        reindeer(c, new Frame(6, top + 1, -56, Dir.EAST), true);
        // reins of lights from the sleigh's front to the reindeer
        Decor.stringLights(c.bp, new Pos(-3, top + 4, -56), new Pos(0, top + 3, -56), 0.4, SEED + 80, 2);
        Decor.stringLights(c.bp, new Pos(-3, top + 4, -54), new Pos(0, top + 3, -54), 0.4, SEED + 81, 2);
        Decor.stringLights(c.bp, new Pos(4, top + 4, -55), new Pos(7, top + 3, -55), 0.4, SEED + 84, 2);
        // Santa's sack and spare presents beside the sleigh
        Random r = new Random(SEED + 82);
        Shapes.ellipsoid(c.bp, -6, top + 2, -51, 1.6, 1.4, 1.6, Pattern.of(Palette.RED_WOOL), false);
        c.set(-6, top + 4, -51, Palette.GOLD);
        c.set(-6, top + 1, -51, Palette.RED_WOOL);
        Decor.present(c.bp, -13, top + 1, -53, 2, 2, 2, Material.GREEN_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(c.bp, -9, top + 1, -51, 1, 1, 1, Material.LIGHT_BLUE_CONCRETE, Material.WHITE_WOOL);
        Decor.present(c.bp, -13, top + 1, -44, 1, 1, 1, r);
        Decor.present(c.bp, 5, top + 1, -51, 2, 1, 2, r);
        Decor.present(c.bp, 8, top + 1, -51, 1, 1, 1, r);
        Decor.present(c.bp, 12, top + 1, -57, 1, 2, 1, r);
        // a lit tree on the plateau, lamp posts by the bridges
        Decor.christmasTree(c.bp, 12, top + 1, -50, 9, SEED + 83);
        Decor.lampPost(c.bp, -9, top + 1, -42, 5, Dir.EAST); // outside the start view (about 57 degrees off)
        Decor.lampPost(c.bp, 9, top + 1, -42, 5, Dir.WEST);
        // candy canes either side of the bottom of the stairs
        Decor.candyCane(c.bp, -3, G + 1, -32, 5, Dir.WEST, 1);
        Decor.candyCane(c.bp, 3, G + 1, -32, 5, Dir.EAST, 1);
        // invisible lights so the plateau reads at night
        for (int[] p : new int[][]{{0, -50}, {-8, -46}, {4, -48}, {0, -44}, {-10, -41}, {10, -41}, {-6, -56}, {6, -56}})
            c.set(p[0], top + 4, p[1], Palette.light(12));
        // break up the hill's flanks: small snowy spruces, snow-capped rocks, a few lanterns
        Random fr = new Random(SEED + 85);
        Pattern stone = mix(SEED + 86, "stone", "andesite", "cobblestone", "stone", "tuff");
        int placed = 0;
        for (int[] p : Shapes.scatter(fr, -24, -60, 24, -31, 60, 3.4)) {
            int x = p[0], z = p[1];
            double hh = hillH(x, z);
            boolean plateau = Math.abs(x) <= PX && z >= PZ0 && z <= PZ1;
            boolean stairs = Math.abs(x) <= 3 && z > -46;
            boolean bridges = Math.abs(Math.abs(x) - 11) <= 2 && z > -41;
            boolean houses = z > -34 && Math.abs(x) > 3;
            if (plateau || stairs || bridges || houses || hh < 1.5 || hh > 12.2 || berm(x, z) > 0) continue;
            int ty = topY(x, z);
            int kind = placed % 3;
            if (kind == 0) {
                Shapes.ellipsoid(c.bp, x, ty, z, 1.4, 0.9, 1.1, stone, false);
                c.set(x, ty + 1, z, Palette.SNOW_BLOCK);
                c.set(x, ty + 2, z, Palette.snowLayer(2));
            } else {
                spruce(c.bp, x, ty + 1, z, 5 + fr.nextInt(3), fr.nextLong());
            }
            if (placed % 5 == 2) {
                int ly = topY(x + 2, z) + 1;
                if (!c.bp.solid(x + 2, ly, z)) {
                    c.fence(x + 2, ly, z, "spruce_fence");
                    c.set(x + 2, ly + 1, z, Palette.LANTERN);
                }
            }
            placed++;
        }
    }

    private static void railing(Ctx c, int x, int y, int z) {
        if (c.bp.solid(x, y, z)) return;
        c.fence(x, y, z, "spruce_fence");
    }

    /** A local frame: a = blocks to the right of {@code fwd}, b = blocks along it, from (x, y, z). */
    private record Frame(int x, int y, int z, Dir fwd) {
        int wx(int a, int b) {
            return x + fwd.dx * b + fwd.right().dx * a;
        }

        int wz(int a, int b) {
            return z + fwd.dz * b + fwd.right().dz * a;
        }

        void set(Ctx c, int a, int dy, int b, BlockData d) {
            c.set(wx(a, b), y + dy, wz(a, b), d);
        }
    }

    /** Santa's sleigh: 5 wide (a 0..4), 9 long (b 0..8, front = fwd), standing on the frame's y. */
    private static void sleigh(Ctx c, Frame s) {
        BlockData red = Palette.RED, gold = Palette.GOLD, wool = Palette.RED_WOOL;
        Dir fwd = s.fwd();
        for (int a : new int[]{0, 4}) {
            for (int b = 0; b <= 6; b++) s.set(c, a, 0, b, gold);
            s.set(c, a, 1, 7, gold);
            s.set(c, a, 2, 8, gold);
            s.set(c, a, 3, 8, gold);
            s.set(c, a, 3, 7, gold);
            s.set(c, a, 1, 0, gold);
        }
        for (int a = 0; a <= 4; a++)
            for (int b = 0; b <= 6; b++) {
                boolean edge = a == 0 || a == 4 || b == 0 || b == 6;
                s.set(c, a, 1, b, edge ? red : wool);
                if (edge) s.set(c, a, 2, b, red);
                if (a == 0 || a == 4) s.set(c, a, 3, b, (a + b) % 2 == 0 ? gold : red);
            }
        for (int a = 0; a <= 4; a++) {
            s.set(c, a, 3, 0, red);
            s.set(c, a, 4, 0, red);
            s.set(c, a, 5, 0, gold);
            s.set(c, a, 3, 6, gold);
        }
        s.set(c, 0, 5, 0, Palette.stairs("smooth_quartz_stairs", fwd.right(), false));
        s.set(c, 4, 5, 0, Palette.stairs("smooth_quartz_stairs", fwd.left(), false));
        for (int a = 1; a <= 3; a++) {
            s.set(c, a, 2, 1, wool);
            s.set(c, a, 2, 2, Palette.stairs("red_nether_brick_stairs", fwd.opposite(), false));
        }
        String[][] pile = {{"lime_concrete", "light_blue_concrete", "yellow_concrete"},
                {"magenta_concrete", "white_concrete", "red_concrete"}};
        for (int i = 0; i < 2; i++)
            for (int a = 1; a <= 3; a++) s.set(c, a, 2, 4 + i, Palette.of(pile[i][a - 1]));
        s.set(c, 2, 3, 4, Palette.of("green_concrete"));
        s.set(c, 3, 3, 5, Palette.of("blue_concrete"));
        s.set(c, 1, 3, 5, Palette.of("yellow_carpet"));
        s.set(c, 3, 3, 4, Palette.of("red_carpet"));
        s.set(c, 2, 4, 4, Palette.of("yellow_carpet"));
        s.set(c, 3, 4, 5, Palette.of("white_carpet"));
        s.set(c, 0, 4, 6, Palette.LANTERN);
        s.set(c, 4, 4, 6, Palette.LANTERN);
        s.set(c, 2, 6, 2, Palette.light(13));
    }

    /** A block reindeer: 2 wide (a 0..1), about 6 long (b -1..5), 8 tall; legs stand on the frame's y. */
    private static void reindeer(Ctx c, Frame r, boolean rudolph) {
        BlockData fur = Palette.of("brown_wool"), dark = Palette.BROWN_TERRACOTTA, legs = Palette.DARK_OAK_FENCE;
        for (int a = 0; a <= 1; a++) {
            r.set(c, a, 0, 0, legs);
            r.set(c, a, 0, 2, legs);
            for (int b = 0; b <= 2; b++) {
                r.set(c, a, 1, b, fur);
                r.set(c, a, 2, b, b == 1 ? Palette.RED_WOOL : fur);
            }
            r.set(c, a, 3, 2, fur);
            r.set(c, a, 4, 3, fur);
            r.set(c, a, 3, 3, dark);
            r.set(c, a, 3, 4, dark);
            r.set(c, a, 3, 5, rudolph ? Palette.RED : Palette.of("black_wool"));
            r.set(c, a, 5, 3, legs);
            r.set(c, a, 6, 3, legs);
        }
        r.set(c, 0, 2, -1, Palette.WHITE_WOOL);
        if (rudolph) r.set(c, 0, 4, 5, Palette.light(15));
        r.set(c, 0, 1, 3, Palette.of("bell[attachment=ceiling,facing=" + r.fwd().id() + ",powered=false]"));
        for (int a : new int[]{-1, 2}) {
            r.set(c, a, 6, 3, legs);
            r.set(c, a, 7, 3, legs);
        }
    }

    // --------------------------------------------------------------------------------- street + square

    private static void street(Ctx c) {
        Pattern road = mix(SEED + 200, "stone_bricks", "stone_bricks", "stone_bricks", "cobblestone", "andesite",
                "andesite", "polished_andesite", "cracked_stone_bricks");
        Pattern walk = mix(SEED + 201, "polished_andesite", "polished_andesite", "andesite", "stone");
        for (int x = -5; x <= 5; x++)
            for (int z = -31; z <= 25; z++) {
                c.set(x, G, z, Math.abs(x) == 5 ? walk.at(x, G, z) : road.at(x, G, z));
                c.set(x, G + 1, z, Palette.AIR);
                c.set(x, G + 2, z, Palette.AIR);
                double n = Shapes.noise2(SEED + 202, x, z, 4);
                if (Math.abs(x) >= 3 && n > 0.62) c.set(x, G + 1, z, Palette.snowLayer(1));
            }
    }

    static final int SQ_Z = 38;

    private static void plaza(Ctx c) {
        Pattern pave = mix(SEED + 300, "stone_bricks", "stone_bricks", "polished_andesite", "andesite", "cracked_stone_bricks");
        for (int x = -14; x <= 14; x++)
            for (int z = 24; z <= 52; z++) {
                double dx = x, dz = z - SQ_Z, d = Math.sqrt(dx * dx + dz * dz);
                boolean entry = Math.abs(x) <= 5 && z <= 30;
                if (d > 13.4 && !entry) continue;
                BlockData b;
                if (d <= 9.2) b = Palette.SNOW_BLOCK;
                else if (d <= 10.6) {
                    double a = Math.atan2(dz, dx);
                    b = ((int) Math.floor((a + Math.PI) / (Math.PI / 12))) % 2 == 0 ? Palette.RED : Palette.WHITE;
                } else b = pave.at(x, G, z);
                c.set(x, G, z, b);
                c.set(x, G + 1, z, d <= 9.2 && Shapes.noise2(SEED + 301, x, z, 3) > 0.5 ? Palette.snowLayer(1) : Palette.AIR);
            }
        Decor.christmasTree(c.bp, 0, G + 1, SQ_Z, 22, SEED + 302);
        Decor.presentsAround(c.bp, 0, G + 1, SQ_Z, 8.8, 14, SEED + 303);
        // lamp ring with string lights between the lamps
        List<int[]> ring = Shapes.circlePoints(0, SQ_Z, 12, 8, Math.PI / 8);
        for (int[] p : ring) {
            if (p[1] < SQ_Z - 9 && Math.abs(p[0]) < 6) continue;
            Decor.lampPost(c.bp, p[0], G + 1, p[1], 5);
        }
        for (int i = 0; i < ring.size(); i++) {
            int[] a = ring.get(i), b = ring.get((i + 1) % ring.size());
            if ((a[1] < SQ_Z - 9 && Math.abs(a[0]) < 6) || (b[1] < SQ_Z - 9 && Math.abs(b[0]) < 6)) continue;
            Decor.stringLights(c.bp, new Pos(a[0], G + 5, a[1]), new Pos(b[0], G + 5, b[1]), 1.5, SEED + 310 + i);
        }
        // benches facing the tree
        for (int[] p : Shapes.circlePoints(0, SQ_Z, 11, 8, 0)) {
            if (p[1] < SQ_Z - 8) continue;
            Dir face = Dir.toward(p[0], p[1], 0, SQ_Z);
            c.set(p[0], G + 1, p[1], Palette.stairs("spruce_stairs", face.opposite(), false));
        }
        // entry candy canes
        Decor.candyCane(c.bp, -7, G + 1, 26, 8, Dir.WEST, 1);
        Decor.candyCane(c.bp, 7, G + 1, 26, 8, Dir.EAST, 1);
        // frozen pond west of the square
        int pcx = -24, pcz = SQ_Z;
        Pattern ice = mix(SEED + 320, "ice", "ice", "ice", "packed_ice", "packed_ice", "blue_ice");
        for (int x = pcx - 9; x <= pcx + 9; x++)
            for (int z = pcz - 9; z <= pcz + 9; z++) {
                double d = Math.sqrt((x - pcx) * (x - pcx) + (z - pcz) * (z - pcz)) + (Shapes.noise2(SEED + 321, x, z, 3) - 0.5) * 1.4;
                if (d <= 6.5) {
                    c.set(x, G, z, ice.at(x, G, z));
                    c.set(x, G + 1, z, Palette.AIR);
                } else if (d <= 8) {
                    c.set(x, G, z, Palette.SNOW_BLOCK);
                    c.set(x, G + 1, z, Palette.snowLayer(d < 7.2 ? 1 : 3));
                }
            }
        c.set(pcx - 7, G + 1, pcz - 6, Palette.stairs("spruce_stairs", Dir.EAST, false));
        c.set(pcx - 7, G + 1, pcz - 5, Palette.stairs("spruce_stairs", Dir.EAST, false));
        Decor.lampPost(c.bp, pcx + 7, G + 1, pcz - 6, 5);
        Decor.lampPost(c.bp, pcx - 6, G + 1, pcz + 7, 5);
        Decor.iceSpikes(c.bp, pcx - 2, G + 1, pcz + 3, 2, 2, 4, false, SEED + 322);
        // giant snowman east of the square
        Decor.snowman(c.bp, 24, G + 1, SQ_Z + 2, 1, Dir.WEST);
        Decor.present(c.bp, 20, G + 1, SQ_Z + 6, 2, 2, 2, Material.RED_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(c.bp, 27, G + 1, SQ_Z - 4, 2, 1, 2, Material.LIGHT_BLUE_CONCRETE, Material.WHITE_WOOL);
        // a little hot-cocoa stall
        stall(c, 16, G + 1, 27);
        for (int[] p : new int[][]{{0, 26}, {-8, 30}, {8, 30}, {-12, 40}, {12, 40}, {0, 50}, {-24, 38}, {24, 46}})
            c.set(p[0], G + 6, p[1], Palette.light(13));
    }

    private static void stall(Ctx c, int x, int y, int z) {
        // counter 5 wide facing west
        for (int zz = z; zz <= z + 4; zz++) {
            c.set(x, y, zz, Palette.of("barrel[facing=west,open=false]"));
            c.fence(x + 3, y, zz, "spruce_fence");
            c.fence(x + 3, y + 1, zz, "spruce_fence");
        }
        c.fence(x, y + 1, z, "spruce_fence");
        c.fence(x, y + 2, z, "spruce_fence");
        c.fence(x, y + 1, z + 4, "spruce_fence");
        c.fence(x, y + 2, z + 4, "spruce_fence");
        c.set(x, y + 1, z + 2, Palette.of("red_candle[candles=3,lit=true,waterlogged=false]"));
        c.set(x, y + 1, z + 1, Palette.of("cauldron"));
        c.set(x, y + 1, z + 3, Palette.of("decorated_pot[facing=west,cracked=false,waterlogged=false]"));
        // striped awning
        for (int zz = z - 1; zz <= z + 5; zz++)
            for (int xx = x - 1; xx <= x + 3; xx++) {
                int yy = xx <= x ? y + 3 : y + 3 + (xx - x > 1 ? 1 : 0);
                c.set(xx, yy, zz, zz % 2 == 0 ? Palette.RED_WOOL : Palette.WHITE_WOOL);
            }
        c.set(x - 1, y + 2, z + 2, Palette.HANGING_LANTERN);
        c.set(x + 1, y + 2, z + 2, Palette.light(13));
    }

    // --------------------------------------------------------------------------------- houses

    private static void house(Ctx c, SneakHouse h, Style s) {
        int W = h.w, D = SneakHouse.D, F = SneakHouse.FLOOR, T = SneakHouse.TOP;
        Blueprint bp = c.bp;
        // clear the whole volume (ground drifts, anything)
        for (int lx = -2; lx <= W + 1; lx++)
            for (int lz = -2; lz <= D + 1; lz++)
                for (int y = F + 1; y <= SneakHouse.RIDGE + 3; y++) bp.set(h.x(lx, lz), y, h.z(lx, lz), Palette.AIR);

        // foundation + floor
        for (int lx = -1; lx <= W; lx++)
            for (int lz = -1; lz <= D; lz++) {
                int x = h.x(lx, lz), z = h.z(lx, lz);
                boolean wall = lx == -1 || lx == W || lz == -1 || lz == D;
                bp.set(x, F, z, wall ? s.base().at(x, F, z) : s.floor().at(x, F, z));
            }
        // walls
        BlockData beamX = s.frameLog() != null ? Palette.axis(s.frameLog(), h.axisX()) : s.frameBlock();
        BlockData beamZ = s.frameLog() != null ? Palette.axis(s.frameLog(), h.axisZ()) : s.frameBlock();
        BlockData post = s.frameLog() != null ? Palette.axis(s.frameLog(), 'y') : s.frameBlock();
        for (int y = F + 1; y <= T; y++)
            for (int lx = -1; lx <= W; lx++)
                for (int lz = -1; lz <= D; lz++) {
                    boolean xWall = lx == -1 || lx == W, zWall = lz == -1 || lz == D;
                    if (!xWall && !zWall) continue;
                    int x = h.x(lx, lz), z = h.z(lx, lz);
                    BlockData b;
                    boolean corner = xWall && zWall;
                    if (corner) {
                        b = s.candyCorners() ? ((y - F) % 2 == 0 ? Palette.RED : Palette.WHITE) : post;
                    } else if (y == T) {
                        b = zWall ? beamX : beamZ;
                    } else if (s.candyCorners() && y == F + 1) {
                        b = Palette.WHITE;
                    } else if (zWall && (lx == h.mid - 2 || lx == h.mid + 2)) {
                        b = post;
                    } else if (xWall && lz == 4) {
                        b = post;
                    } else {
                        b = s.wall().at(x, y, z);
                    }
                    bp.set(x, y, z, b);
                }
        // gingerbread icing drips under the top beam
        if (s.candyCorners()) {
            for (int lx = 0; lx < W; lx += 2) {
                bp.set(h.x(lx, -1), T - 1, h.z(lx, -1), Palette.WHITE_TERRACOTTA);
                bp.set(h.x(lx, D), T - 1, h.z(lx, D), Palette.WHITE_TERRACOTTA);
            }
        }
        // ceiling with beams
        for (int lx = 0; lx < W; lx++)
            for (int lz = 0; lz < D; lz++)
                bp.set(h.x(lx, lz), T, h.z(lx, lz), lz % 3 == 1 ? Palette.axis("stripped_spruce_log", h.axisX()) : s.ceiling());

        windows(c, h);
        door(c, h);
        roof(c, h, s);
        fireplace(c, h, s);
        interior(c, h, s);
        backside(c, h);
    }

    private static void windows(Ctx c, SneakHouse h) {
        int W = h.w, D = SneakHouse.D, F = SneakHouse.FLOOR;
        Blueprint bp = c.bp;
        BlockData glass = Palette.YELLOW_GLASS;
        // side walls
        for (int lx : new int[]{-1, W})
            for (int lz : new int[]{2, 3, 5, 6})
                for (int y = F + 2; y <= F + 3; y++) bp.set(h.x(lx, lz), y, h.z(lx, lz), glass);
        // front: two windows each side of the door, with open shutters
        BlockData shutter = Palette.of("spruce_trapdoor[facing=" + h.f.id() + ",half=bottom,open=true,powered=false,waterlogged=false]");
        for (int start : new int[]{h.mid - 4, h.mid + 3}) {
            for (int lx = start; lx <= start + 1; lx++)
                for (int y = F + 2; y <= F + 3; y++) bp.set(h.x(lx, D), y, h.z(lx, D), glass);
            for (int y = F + 2; y <= F + 3; y++) {
                bp.set(h.x(start - 1, D + 1), y, h.z(start - 1, D + 1), shutter);
                bp.set(h.x(start + 2, D + 1), y, h.z(start + 2, D + 1), shutter);
            }
            // a snowy sill under each window
            for (int lx = start; lx <= start + 1; lx++)
                bp.set(h.x(lx, D + 1), F + 1, h.z(lx, D + 1), Palette.of("spruce_trapdoor[facing=" + h.f.id()
                        + ",half=top,open=false,powered=false,waterlogged=false]"));
        }
        // back: one window above the bookshelves
        for (int y = F + 3; y <= F + 4; y++) bp.set(h.x(W - 3, -1), y, h.z(W - 3, -1), glass);
    }

    private static void door(Ctx c, SneakHouse h) {
        int D = SneakHouse.D, F = SneakHouse.FLOOR;
        Blueprint bp = c.bp;
        int m = h.mid;
        String facing = h.f.opposite().id();
        bp.set(h.x(m, D), F + 1, h.z(m, D), Palette.of("iron_door[facing=" + facing + ",half=lower,hinge=left,open=false,powered=false]"));
        bp.set(h.x(m, D), F + 2, h.z(m, D), Palette.of("iron_door[facing=" + facing + ",half=upper,hinge=left,open=false,powered=false]"));
        BlockData frame = Palette.axis("stripped_spruce_log", 'y');
        for (int y = F + 1; y <= F + 3; y++) {
            bp.set(h.x(m - 1, D), y, h.z(m - 1, D), frame);
            bp.set(h.x(m + 1, D), y, h.z(m + 1, D), frame);
        }
        bp.set(h.x(m, D), F + 3, h.z(m, D), Palette.axis("stripped_spruce_log", h.axisX()));
        // porch: doormat, lantern posts
        bp.set(h.x(m, D + 1), F + 1, h.z(m, D + 1), Palette.of("red_carpet"));
        for (int dl : new int[]{-1, 1}) {
            c.fence(h.x(m + dl, D + 1), F + 1, h.z(m + dl, D + 1), "spruce_fence");
            bp.set(h.x(m + dl, D + 1), F + 2, h.z(m + dl, D + 1), Palette.LANTERN);
        }
        // garland over the door: leaves, two bulbs, a red bow
        List<BlockData> lights = Palette.LIGHTS;
        for (int dl = -2; dl <= 2; dl++) {
            BlockData b = dl == 0 ? Palette.RED_WOOL : Math.abs(dl) == 1 ? lights.get((h.index + dl + 2) % lights.size())
                    : Palette.SPRUCE_LEAVES;
            bp.set(h.x(m + dl, D + 1), F + 4, h.z(m + dl, D + 1), b);
        }
    }

    private static void roof(Ctx c, SneakHouse h, Style s) {
        int W = h.w, D = SneakHouse.D, T = SneakHouse.TOP;
        Blueprint bp = c.bp;
        for (int i = 0; i <= 6; i++) {
            int y = T + 1 + i;
            for (int lx = -2; lx <= W + 1; lx++) {
                // the style's roof shows on the lower 4-5 rows and through the snow above, so each house
                // keeps its own colour from the hill instead of six identical white bands
                int snowStart = 4 + (int) ((Shapes.hash(SEED + 400 + h.index, lx, 0, 0) >>> 1) % 2);
                if (i == 6) {
                    bp.set(h.x(lx, 4), y, h.z(lx, 4), Palette.SNOW_BLOCK);
                    continue;
                }
                double q = Shapes.rand01(SEED + 401, h.x(lx, i), y, h.z(lx, i));
                String id = i < snowStart || q < 0.45 ? s.roof() : q < 0.6 ? "polished_diorite_stairs" : "smooth_quartz_stairs";
                if (!(lx == h.ladderX() && i == 0)) bp.set(h.x(lx, -2 + i), y, h.z(lx, -2 + i), Palette.stairs(id, h.f, false));
                bp.set(h.x(lx, D + 1 - i), y, h.z(lx, D + 1 - i), Palette.stairs(id, h.f.opposite(), false));
            }
            // gable triangles
            for (int lx : new int[]{-1, W})
                for (int lz = -1 + i; lz <= D - i; lz++) {
                    if (i == 6) break;
                    bp.set(h.x(lx, lz), y, h.z(lx, lz), s.gable().at(h.x(lx, lz), y, h.z(lx, lz)));
                }
        }
        // round attic windows in the gables, lit from inside
        for (int lx : new int[]{-1, W}) {
            bp.set(h.x(lx, 4), T + 3, h.z(lx, 4), Palette.YELLOW_GLASS);
            bp.set(h.x(lx, 4), T + 4, h.z(lx, 4), Palette.YELLOW_GLASS);
            bp.set(h.x(lx, 3), T + 3, h.z(lx, 3), Palette.YELLOW_GLASS);
            bp.set(h.x(lx, 5), T + 3, h.z(lx, 5), Palette.YELLOW_GLASS);
        }
        bp.set(h.x(0, 4), T + 3, h.z(0, 4), Palette.light(11));
        bp.set(h.x(W - 1, 4), T + 3, h.z(W - 1, 4), Palette.light(11));
        // eave bulbs (unlit until delivered) with a chain wire between them
        BlockData off = Palette.of("gray_stained_glass");
        BlockData wire = Palette.chain(h.axisX());
        for (int lx = -2; lx <= W + 1; lx++) {
            for (int lz : new int[]{-2, D + 1}) {
                if (lz == -2 && lx == h.ladderX()) continue;
                bp.set(h.x(lx, lz), T, h.z(lx, lz), Math.floorMod(lx, 2) == 0 ? off : wire);
            }
        }
    }

    private static void fireplace(Ctx c, SneakHouse h, Style s) {
        int F = SneakHouse.FLOOR, T = SneakHouse.TOP, fx = h.fx;
        Blueprint bp = c.bp;
        BlockData ladder = Palette.of("ladder[facing=" + h.f.id() + ",waterlogged=false]");
        // chimney breast inside: lx fx-2..fx+2, lz 0..1, up to the ceiling
        for (int lx = fx - 2; lx <= fx + 2; lx++)
            for (int lz = 0; lz <= 1; lz++)
                for (int y = F + 1; y < T; y++) {
                    int x = h.x(lx, lz), z = h.z(lx, lz);
                    boolean alcove = Math.abs(lx - fx) <= 1 && y <= F + 2;
                    if (alcove) continue;
                    if (lx == fx && lz == 0) continue; // shaft
                    BlockData b = lz == 1 && y == F + 3 ? Palette.axis("stripped_dark_oak_log", h.axisX()) : s.chimney().at(x, y, z);
                    bp.set(x, y, z, b);
                }
        for (int lx = fx - 1; lx <= fx + 1; lx++)
            for (int lz = 0; lz <= 1; lz++) bp.set(h.x(lx, lz), F, h.z(lx, lz), Palette.of("polished_blackstone_bricks"));
        bp.set(h.x(fx - 1, 0), F + 1, h.z(fx - 1, 0), Palette.CAMPFIRE);
        bp.set(h.x(fx + 1, 0), F + 1, h.z(fx + 1, 0), Palette.CAMPFIRE);
        // stockings above the mantel: hung on the breast at F+4 the cloth covers the mantel beam (F+3),
        // never the fireplace opening Santa looks out of (F+1..F+2)
        bp.set(h.x(fx - 1, 2), F + 4, h.z(fx - 1, 2), Palette.of("red_wall_banner[facing=" + h.f.id() + "]"));
        bp.set(h.x(fx + 1, 2), F + 4, h.z(fx + 1, 2), Palette.of("lime_wall_banner[facing=" + h.f.id() + "]"));
        // the stack: lx fx-1..fx+1, lz -1..1 from the ceiling to the chimney top
        for (int lx = fx - 1; lx <= fx + 1; lx++)
            for (int lz = -1; lz <= 1; lz++)
                for (int y = T; y <= SneakHouse.CHIMNEY; y++) {
                    if (lx == fx && lz == 0) continue;
                    bp.set(h.x(lx, lz), y, h.z(lx, lz), s.chimney().at(h.x(lx, lz), y, h.z(lx, lz)));
                }
        // shaft: ladder all the way from the hearth to the top
        for (int y = F + 1; y <= SneakHouse.CHIMNEY; y++) bp.set(h.x(fx, 0), y, h.z(fx, 0), ladder);
        // crown: four corner posts in the family's colour (= the hotbar present) with lanterns
        int ct = SneakHouse.CHIMNEY + 1;
        BlockData family = Palette.of(FAMILY_CONCRETE[h.index % FAMILY_CONCRETE.length]);
        for (int[] q : new int[][]{{fx - 1, -1}, {fx + 1, -1}, {fx - 1, 1}, {fx + 1, 1}}) {
            bp.set(h.x(q[0], q[1]), ct, h.z(q[0], q[1]), family);
            bp.set(h.x(q[0], q[1]), ct + 1, h.z(q[0], q[1]), Palette.LANTERN);
        }
        bp.set(h.x(fx, -1), ct, h.z(fx, -1), Palette.snowLayer(2));
        bp.set(h.x(fx - 1, 0), ct, h.z(fx - 1, 0), Palette.snowLayer(1));
        bp.set(h.x(fx + 1, 0), ct, h.z(fx + 1, 0), Palette.snowLayer(1));
    }

    private static String bed(SneakHouse h, String colour, boolean head) {
        return colour + "_bed[facing=" + h.dir(-1, 0).id() + ",occupied=false,part=" + (head ? "head" : "foot") + "]";
    }

    private static void interior(Ctx c, SneakHouse h, Style s) {
        int W = h.w, F = SneakHouse.FLOOR, D = SneakHouse.D;
        Blueprint bp = c.bp;
        int y1 = F + 1, y2 = F + 2;
        BlockData shelf = Palette.of("bookshelf");
        String candle3 = "candle[candles=3,lit=true,waterlogged=false]";
        String redCandle = "red_candle[candles=2,lit=true,waterlogged=false]";
        // back-left corner
        bp.set(h.x(0, 0), y1, h.z(0, 0), shelf);
        bp.set(h.x(0, 0), y2, h.z(0, 0), shelf);
        bp.set(h.x(0, 1), y1, h.z(0, 1), Palette.of("barrel[facing=up,open=false]"));
        bp.set(h.x(0, 1), y2, h.z(0, 1), Palette.of("potted_spruce_sapling"));
        // back wall bookshelves with candles and a garland of lights above
        for (int lx = h.fx + 3; lx < W; lx++) {
            bp.set(h.x(lx, 0), y1, h.z(lx, 0), shelf);
            bp.set(h.x(lx, 0), y2, h.z(lx, 0), shelf);
            int k = lx - (h.fx + 3);
            if (k % 3 == 0) bp.set(h.x(lx, 0), F + 3, h.z(lx, 0), Palette.of(k % 2 == 0 ? candle3 : redCandle));
            else if (k % 3 == 1) bp.set(h.x(lx, 0), F + 3, h.z(lx, 0), Palette.of("potted_red_tulip"));
            bp.set(h.x(lx, 0), F + 5, h.z(lx, 0), k % 2 == 0 ? Palette.LIGHTS.get((k / 2 + h.index) % Palette.LIGHTS.size())
                    : Palette.SPRUCE_LEAVES);
        }
        // right wall, back: barrel with a lantern, crafting table with a candle
        bp.set(h.x(W - 1, 1), y1, h.z(W - 1, 1), Palette.of("barrel[facing=up,open=false]"));
        bp.set(h.x(W - 1, 1), y2, h.z(W - 1, 1), Palette.LANTERN);
        bp.set(h.x(W - 1, 2), y1, h.z(W - 1, 2), Palette.of("crafting_table"));
        bp.set(h.x(W - 1, 2), y2, h.z(W - 1, 2), Palette.of("white_candle[candles=1,lit=true,waterlogged=false]"));
        // left wall
        String chairDir = h.dir(-1, 0).id();
        if (h.beds) {
            String col = s.beds();
            bp.set(h.x(0, 3), y1, h.z(0, 3), Palette.of(bed(h, col, true)));
            bp.set(h.x(1, 3), y1, h.z(1, 3), Palette.of(bed(h, col, false)));
            bp.set(h.x(0, 6), y1, h.z(0, 6), Palette.of(bed(h, "red", true)));
            bp.set(h.x(1, 6), y1, h.z(1, 6), Palette.of(bed(h, "red", false)));
            bp.set(h.x(0, 4), y1, h.z(0, 4), Palette.of("barrel[facing=up,open=false]"));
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
        // front wall: sofa under the left window, barrel + lantern, a plant, a chest
        BlockData sofa = Palette.stairs(s.chairs(), h.f, false);
        bp.set(h.x(1, D - 1), y1, h.z(1, D - 1), sofa);
        bp.set(h.x(2, D - 1), y1, h.z(2, D - 1), sofa);
        bp.set(h.x(0, D - 1), y1, h.z(0, D - 1), Palette.of("barrel[facing=up,open=false]"));
        bp.set(h.x(0, D - 1), y2, h.z(0, D - 1), Palette.of(redCandle));
        bp.set(h.x(h.mid + 2, D - 1), y1, h.z(h.mid + 2, D - 1), Palette.of("barrel[facing=up,open=false]"));
        bp.set(h.x(h.mid + 2, D - 1), y2, h.z(h.mid + 2, D - 1), Palette.LANTERN);
        bp.set(h.x(W - 2, D - 1), y1, h.z(W - 2, D - 1), Palette.of("potted_spruce_sapling"));
        bp.set(h.x(W - 1, D - 1), y1, h.z(W - 1, D - 1), Palette.of("chest[facing=" + h.f.opposite().id() + ",type=single,waterlogged=false]"));
        // island (cover)
        if (h.island >= 0) {
            for (int lx = h.island; lx <= h.island + 1; lx++) {
                bp.set(h.x(lx, 5), y1, h.z(lx, 5), shelf);
                bp.set(h.x(lx, 5), y2, h.z(lx, 5), shelf);
            }
            bp.set(h.x(h.island, 5), F + 3, h.z(h.island, 5), Palette.of(candle3));
            bp.set(h.x(h.island + 1, 5), F + 3, h.z(h.island + 1, 5), Palette.of("potted_red_tulip"));
        }
        // rug: green border, red/white checker inside
        int a = h.beds ? 2 : 1, b = W - 8; // ends two cells before the spot: a dark floor gap sets it off
        for (int lx = a; lx <= b; lx++)
            for (int lz = 3; lz <= 7; lz++) {
                int x = h.x(lx, lz), z = h.z(lx, lz);
                if (bp.solid(x, y1, z)) continue;
                boolean border = lx == a || lx == b || lz == 3 || lz == 7;
                bp.set(x, y1, z, Palette.of(border ? "green_carpet" : ((lx + lz) % 2 == 0 ? "red_carpet" : "white_carpet")));
            }
        // the tree: trunk, three leaf tiers, ornaments and lights, a glowing top
        int tx = h.tx, tz = h.tz;
        for (int y = F + 1; y <= F + 4; y++) bp.set(h.x(tx, tz), y, h.z(tx, tz), Palette.SPRUCE_LOG);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                int ax = Math.abs(dx), az = Math.abs(dz);
                int x = h.x(tx + dx, tz + dz), z = h.z(tx + dx, tz + dz);
                if (!(ax == 2 && az == 2) && !(dx == 0 && dz == 0)) leaf(bp, x, F + 3, z, h.index);
                if (ax <= 1 && az <= 1 && !(dx == 0 && dz == 0)) leaf(bp, x, F + 4, z, h.index + 7);
                if (ax + az == 1) leaf(bp, x, F + 5, z, h.index + 13);
            }
        bp.set(h.x(tx, tz), F + 5, h.z(tx, tz), Palette.GLOWSTONE);
        // the glowing delivery spot
        int[] sp = h.spot();
        bp.set(sp[0], sp[1], sp[2], Palette.PEARLESCENT_FROGLIGHT);
        // a gold plate on it (no collision: the delivery height test still passes; PHYSICAL use is cancelled)
        bp.set(sp[0], sp[1] + 1, sp[2], Palette.of("light_weighted_pressure_plate[power=0]"));
        // lights: invisible light blocks + two hanging lanterns
        int[][] lights = {{1, 3}, {1, 7}, {W - 6, 3}, {W - 6, 7}, {h.mid, 5}, {W - 2, 1}, {W - 2, D - 1}, {h.fx, 3}};
        for (int[] q : lights) {
            int x = h.x(q[0], q[1]), z = h.z(q[0], q[1]);
            if (!bp.solid(x, F + 5, z)) bp.set(x, F + 5, z, Palette.light(12));
        }
        bp.set(h.x(2, 5), F + 5, h.z(2, 5), Palette.HANGING_LANTERN);
        bp.set(h.x(W - 6, 5), F + 5, h.z(W - 6, 5), Palette.HANGING_LANTERN);
    }

    private static void leaf(Blueprint bp, int x, int y, int z, long seed) {
        double r = Shapes.rand01(SEED + 500 + seed, x, y, z);
        List<BlockData> orn = Palette.ORNAMENTS, lights = Palette.LIGHTS;
        if (r < 0.16) bp.set(x, y, z, lights.get((int) (r * 1000) % lights.size()));
        else if (r < 0.30) bp.set(x, y, z, orn.get((int) (r * 1000) % orn.size()));
        else bp.set(x, y, z, Palette.SPRUCE_LEAVES);
    }

    /** Back of a house: a ladder to the eave, a snow ramp up to the roof, firewood, a lit tree. */
    private static void backside(Ctx c, SneakHouse h) {
        int W = h.w, F = SneakHouse.FLOOR;
        Blueprint bp = c.bp;
        BlockData ladder = Palette.of("ladder[facing=" + h.f.opposite().id() + ",waterlogged=false]");
        for (int y = F + 1; y <= SneakHouse.TOP + 2; y++) bp.set(h.x(h.ladderX(), -2), y, h.z(h.ladderX(), -2), ladder);
        // snow ramp: surface 72 at lz -3 falling 0.5 per block to the ground (lz -16)
        for (int k = 0; k <= 13; k++) {
            int lz = -3 - k;
            double surf = (SneakHouse.TOP + 2) - 0.5 * k;
            for (int lx = W - 5; lx <= W - 1; lx++) {
                boolean core = lx >= W - 4 && lx <= W - 2;
                double sf = core ? surf : Math.max(F + 1, surf - 1.5 - 0.3 * Shapes.rand01(SEED + 600, lx, k, h.index));
                int x = h.x(lx, lz), z = h.z(lx, lz);
                int full = (int) Math.floor(sf);
                for (int y = F + 1; y < full; y++) bp.set(x, y, z, Palette.SNOW_BLOCK);
                int layers = (int) Math.round((sf - full) * 8);
                bp.set(x, full, z, layers > 0 ? Palette.snowLayer(layers) : Palette.AIR);
                if (layers == 0 && full > F + 1) bp.set(x, full - 1, z, Palette.SNOW_BLOCK);
            }
        }
        // firewood pile under the chimney side
        BlockData logs = Palette.axis("spruce_log", h.axisX());
        for (int lx = 0; lx <= 2; lx++) {
            bp.set(h.x(lx, -4), F + 1, h.z(lx, -4), logs);
            bp.set(h.x(lx, -5), F + 1, h.z(lx, -5), logs);
            if (lx < 2) bp.set(h.x(lx, -4), F + 2, h.z(lx, -4), logs);
        }
        bp.set(h.x(2, -4), F + 2, h.z(2, -4), Palette.snowLayer(2));
        // a lit tree in the garden and a lamp post near the fence
        Decor.christmasTree(bp, h.x(1, -11), F + 1, h.z(1, -11), 9, SEED + 700 + h.index);
        Decor.lampPost(bp, h.x(h.mid, -17), F + 1, h.z(h.mid, -17), 5);
        bp.set(h.x(h.mid, -8), F + 5, h.z(h.mid, -8), Palette.light(11));
    }

    // --------------------------------------------------------------------------------- gardens + bridges

    private static void gardens(Ctx c) {
        // low hedges between the back gardens (gaps between houses), both rows
        for (int sgn : new int[]{-1, 1})
            for (int z : new int[]{-16, 3, -32, 24}) {
                for (int ax = 17; ax <= 33; ax++) {
                    int x = sgn * ax;
                    c.set(x, G + 1, z, Palette.SPRUCE_LEAVES);
                    if (Shapes.rand01(SEED + 800, x, 0, z) < 0.6) c.set(x, G + 2, z, Palette.snowLayer(1 + (ax % 2)));
                    if (ax % 6 == 5) {
                        c.set(x, G + 2, z, Palette.SPRUCE_LEAVES);
                        c.set(x, G + 3, z, Palette.LANTERN);
                    }
                }
            }
        // a few snowy spruces and a cabin in the corners beside the hill
        Random r = new Random(SEED + 801);
        int[][] trees = {{-22, -50}, {-28, -46}, {-31, -55}, {24, -52}, {31, -52}, {31, -36},
                {-31, 28}, {-31, 47}, {30, 50}, {-18, 50}, {18, 49}, {31, 30}};
        for (int[] t : trees) spruce(c.bp, t[0], topY(t[0], t[1]) + 1, t[1], 10 + r.nextInt(6), r.nextLong());
        Decor.cabin(c.bp, 22, G, -44, 7, 6, 4, Dir.WEST, SEED + 802);
        Decor.snowman(c.bp, -25, G + 1, -38, 1, Dir.EAST);
    }

    /** A 3-wide plank bridge from (x1, z1) to (x2, z2) (one axis), walkway in the middle, fence rails. */
    private static void bridge(Ctx c, int x1, int z1, int x2, int z2, int y) {
        boolean alongX = z1 == z2;
        int a = alongX ? Math.min(x1, x2) : Math.min(z1, z2), b = alongX ? Math.max(x1, x2) : Math.max(z1, z2);
        int fixed = alongX ? z1 : x1;
        BlockData plank = Palette.SPRUCE_PLANKS;
        for (int t = a; t <= b; t++) {
            for (int o = -1; o <= 1; o++) {
                int x = alongX ? t : fixed + o, z = alongX ? fixed + o : t;
                c.set(x, y, z, o == 0 ? plank : Palette.of("stripped_spruce_log[axis=" + (alongX ? "x" : "z") + "]"));
                c.set(x, y + 2, z, Palette.AIR);
                if (o != 0) c.fence(x, y + 1, z, "spruce_fence");
                else c.set(x, y + 1, z, Palette.AIR);
            }
            if ((t - a) % 4 == 0 || t == b) {
                for (int o : new int[]{-1, 1}) {
                    int x = alongX ? t : fixed + o, z = alongX ? fixed + o : t;
                    c.set(x, y + 2, z, Palette.LANTERN);
                }
            }
        }
    }

    private static void bridges(Ctx c) {
        int y = SneakHouse.RIDGE;
        bridge(c, -11, -39, -11, -32, y);
        bridge(c, 11, -39, 11, -32, y);
        bridge(c, -11, -16, -11, -15, y);
        bridge(c, -11, 3, -11, 4, y);
        bridge(c, 11, -16, 11, -15, y);
        bridge(c, 11, 3, 11, 4, y);
        bridge(c, -10, 8, 10, 8, y);
        // candy-striped pillars under the cross bridge
        Pattern candy = Pattern.diagonal(2, Palette.RED, Palette.WHITE);
        for (int x : new int[]{-4, 4})
            for (int yy = G + 1; yy < y; yy++) c.set(x, yy, 8, candy.at(x, yy, 8));
        // lights under the bridges
        for (int z : new int[]{-36, -33})
            for (int x : new int[]{-11, 11}) c.set(x, y - 1, z, Palette.HANGING_LANTERN);
        for (int x : new int[]{-8, -2, 2, 8}) c.set(x, y - 1, 8, Palette.HANGING_LANTERN);
    }

    // --------------------------------------------------------------------------------- street decor + edge

    private static void streetDecor(Ctx c) {
        for (int z : new int[]{-31, -15, 4, 24}) {
            Decor.lampPost(c.bp, -5, G + 1, z, 5, Dir.EAST);
            Decor.lampPost(c.bp, 5, G + 1, z, 5, Dir.WEST);
        }
        // string lights across the street, high enough to walk (and jump) under
        for (int z : new int[]{-21, -3, 17})
            Decor.stringLights(c.bp, new Pos(-4, SneakHouse.TOP + 1, z), new Pos(4, SneakHouse.TOP + 1, z), 1.4, SEED + 900 + z, 3);
        // invisible street lights
        for (int z = -30; z <= 24; z += 6) c.set(0, G + 5, z, Palette.light(10));
        // presents and a snowy bench here and there on the sidewalks
        Random r = new Random(SEED + 901);
        for (int[] p : new int[][]{{-5, -18}, {5, -12}, {-5, 2}, {5, 21}, {-5, 19}}) Decor.present(c.bp, p[0], G + 1, p[1], 1, 1, 1, r);
    }

    private static void boundary(Ctx c) {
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
            if (Math.abs(x) <= PX && z == IZ0) continue; // the plateau railing does it
            int y = topY(x, z) + 1;
            c.set(x, y, z, Palette.AIR);
            boolean post = (Math.floorMod(x, 6) == 0 && (z == IZ0 || z == IZ1)) || (Math.floorMod(z, 6) == 0 && Math.abs(x) == IX);
            if (post) {
                c.set(x, y, z, Palette.axis("spruce_log", 'y'));
                c.set(x, y + 1, z, Palette.LANTERN);
            } else {
                c.fence(x, y, z, "spruce_fence");
            }
        }
    }

    // --------------------------------------------------------------------------------- checks

    /** Returns warnings for watcher paths that cross furniture (logged once after a build). */
    static List<String> checkPaths(Blueprint bp) {
        List<String> out = new ArrayList<>();
        for (SneakHouse h : HOUSES)
            for (SneakHouse.WatcherSpec s : h.watchers) {
                double[][] p = h.path(s);
                // lanes must keep clear of the delivery spot and of the island's hearth side (Santa's cover)
                List<double[]> keepOut = new ArrayList<>();
                int[] sp = h.spot();
                keepOut.add(new double[]{sp[0] + 0.5, sp[2] + 0.5, 1.9, 0});
                if (h.island >= 0) for (int lx = h.island; lx <= h.island + 1; lx++)
                    keepOut.add(new double[]{h.x(lx, 4) + 0.5, h.z(lx, 4) + 0.5, 1.3, 1});
                for (int i = 0; i < p.length; i++) {
                    double[] a = p[i], b = p[(i + 1) % p.length];
                    double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
                    for (double t = 0; t <= len; t += 0.25) {
                        double x = a[0] + (b[0] - a[0]) * t / Math.max(0.001, len), z = a[1] + (b[1] - a[1]) * t / Math.max(0.001, len);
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
                        double x = a[0] + (b[0] - a[0]) * t / Math.max(0.001, len), z = a[1] + (b[1] - a[1]) * t / Math.max(0.001, len);
                        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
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
        return out;
    }
}
