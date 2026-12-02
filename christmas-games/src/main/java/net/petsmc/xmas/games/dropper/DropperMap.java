package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Decor;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Pattern;
import net.petsmc.xmas.build.Pos;
import net.petsmc.xmas.build.Shapes;
import net.petsmc.xmas.games.dropper.DropperFairness.LayerSpec;
import net.petsmc.xmas.games.dropper.DropperLevels.Level;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static net.petsmc.xmas.games.dropper.DropperLevels.WATER_TOP;

/**
 * The Chimney Drop map: five themed shafts in a row on a snowy plain. Pure Blueprint work (runs
 * off the main thread). Every level method draws its shaft and returns its obstacle layers (top to
 * bottom) for {@link DropperFairness}. Obstacles are drawn into a scratch Blueprint and merged
 * clipped to the shaft interior, so nothing ever cuts into the walls.
 */
final class DropperMap {

    private DropperMap() {
    }

    // =====================================================================================
    // Entry
    // =====================================================================================

    /** Builds the whole map; one fairness result per level is added to {@code results}. */
    static Blueprint build(List<DropperFairness.Result> results) {
        Blueprint bp = new Blueprint(600_000);
        surroundings(bp);
        for (Level lv : DropperLevels.LEVELS) {
            List<LayerSpec> layers = switch (lv.index) {
                case 0 -> candy(bp, lv);
                case 1 -> ornament(bp, lv);
                case 2 -> gingerbread(bp, lv);
                case 3 -> presents(bp, lv);
                default -> chimney(bp, lv);
            };
            results.add(DropperFairness.verify(bp, lv, layers));
        }
        towerLinks(bp);
        return bp;
    }

    /** String lights swinging from tower top to tower top, and a big wreath on every tower's front. */
    static void towerLinks(Blueprint bp) {
        List<Level> all = DropperLevels.LEVELS;
        for (int i = 0; i + 1 < all.size(); i++) {
            Level a = all.get(i), c = all.get(i + 1);
            for (int side = -1; side <= 1; side += 2) {
                Pos from = new Pos(a.cx + a.h + 4, a.wallTop() + 2, a.cz + side * (a.h + 2));
                Pos to = new Pos(c.cx - c.h - 4, c.wallTop() + 2, c.cz + side * (c.h + 2));
                Decor.stringLights(bp, from, to, 7, 600 + i * 2 + (side + 1) / 2);
            }
        }
        for (Level lv : all) {
            bigWreath(bp, lv.cx, lv.ledgeY - 28, lv.cz + lv.h + 3, lv.index);
            plinth(bp, lv);
        }
    }

    /**
     * A 2-high stone-brick plinth round the foot of a tower (snow on top, a lit band of lanterns on the
     * south side) and a few presents piled at the south foot, so the towers stand on something.
     */
    static void plinth(Blueprint bp, Level lv) {
        int ring = lv.h + 3, y = WATER_TOP;
        for (int lx = -ring; lx <= ring; lx++)
            for (int lz = -ring; lz <= ring; lz++) {
                if (Math.max(Math.abs(lx), Math.abs(lz)) != ring) continue;
                double r = rnd(700 + lv.index, lx, 0, lz);
                at(bp, lv, lx, y + 1, lz, r < 0.8 ? Palette.STONE_BRICKS : b(Material.MOSSY_STONE_BRICKS));
                boolean lamp = lz == ring && Math.floorMod(lx, 4) == 0 && Math.abs(lx) < ring;
                at(bp, lv, lx, y + 2, lz, lamp ? Palette.SEA_LANTERN : r < 0.85 ? Palette.STONE_BRICKS : b(Material.CRACKED_STONE_BRICKS));
                at(bp, lv, lx, y + 3, lz, Palette.snowLayer(2));
            }
        Random r = new Random(800 + lv.index);
        int[][] gifts = {{-6, 2, 2, 2}, {-4, 1, 1, 1}, {3, 2, 2, 3}, {6, 1, 1, 1}, {5, 1, 2, 1}};
        for (int[] g : gifts) {
            int gx = lv.cx + g[0], gz = lv.cz + ring + 1;
            Decor.present(bp, gx, y + 1, gz, g[1], g[2], g[3], r);
        }
    }

    /** A 11-wide wreath in the x-y plane (facing south) centred on (x, y, z): needles, berries, bulbs, a bow and a bell. */
    static void bigWreath(Blueprint bp, int x, int y, int z, long seed) {
        for (int a = -6; a <= 6; a++)
            for (int c = -6; c <= 6; c++) {
                double d = Math.sqrt(a * a + c * c);
                if (d < 2.7 || d > 5.3) continue;
                double r = rnd(seed + 50, a, c, 0);
                BlockData blk = r < 0.12 ? Palette.RED : r < 0.24 ? light(seed, a, c, 1)
                        : r < 0.5 ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES;
                bp.set(x + a, y + c, z, blk);
                if (d > 3.3 && d < 4.7 && r > 0.6) bp.set(x + a, y + c, z + 1, Palette.SPRUCE_LEAVES);
            }
        for (int a = -2; a <= 2; a++) bp.set(x + a, y - 5, z + 1, Palette.RED_WOOL);
        for (int a : new int[]{-3, -2, 2, 3}) bp.set(x + a, y - 4, z + 1, Palette.RED_WOOL);
        bp.set(x - 2, y - 6, z + 1, Palette.RED_WOOL);
        bp.set(x + 2, y - 6, z + 1, Palette.RED_WOOL);
        bp.set(x, y - 6, z + 1, Palette.GOLD);
    }

    // =====================================================================================
    // Small helpers
    // =====================================================================================

    static BlockData b(String state) {
        return Palette.of(state);
    }

    static BlockData b(Material m) {
        return Palette.of(m);
    }

    static double rnd(long seed, int x, int y, int z) {
        return Shapes.rand01(seed, x, y, z);
    }

    static BlockData light(long seed, int x, int y, int z) {
        List<BlockData> l = Palette.LIGHTS;
        return l.get((int) ((Shapes.hash(seed, x, y, z) >>> 1) % l.size()));
    }

    /** Copies {@code part} into {@code bp}, keeping only blocks inside the shaft interior. */
    static void mergeInterior(Blueprint bp, Blueprint part, Level lv) {
        part.forEach((x, y, z, d) -> {
            if (Math.abs(x - lv.cx) <= lv.h && Math.abs(z - lv.cz) <= lv.h) bp.set(x, y, z, d);
        });
    }

    /** Sets a block at local coordinates. */
    static void at(Blueprint bp, Level lv, int lx, int y, int lz, BlockData d) {
        bp.set(lv.cx + lx, y, lv.cz + lz, d);
    }

    @FunctionalInterface
    interface Cells {
        boolean test(int lx, int lz);
    }

    /** Holes as {x1, z1, x2, z2} local rectangles (inclusive). */
    static boolean inHoles(int[][] holes, int lx, int lz) {
        for (int[] r : holes) {
            if (lx >= Math.min(r[0], r[2]) && lx <= Math.max(r[0], r[2]) && lz >= Math.min(r[1], r[3])
                    && lz <= Math.max(r[1], r[3])) return true;
        }
        return false;
    }

    /** A block of the 1-block frame round a hole: not in a hole, but one of its 8 neighbours is (corners too). */
    static boolean nearHole(int[][] holes, int lx, int lz) {
        if (inHoles(holes, lx, lz)) return false;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) if ((dx != 0 || dz != 0) && inHoles(holes, lx + dx, lz + dz)) return true;
        return false;
    }

    // =====================================================================================
    // Shared shaft pieces
    // =====================================================================================

    /** Foundation, floor (y 2..WATER_TOP) and the two wall rings up to the wall top. */
    static void shell(Blueprint bp, Level lv, Pattern inner, Pattern outer, Pattern floor) {
        int h = lv.h, top = lv.wallTop();
        // forget the snowy plain's drifts inside the tower footprint
        for (int lx = -h - 2; lx <= h + 2; lx++)
            for (int lz = -h - 2; lz <= h + 2; lz++)
                for (int y = WATER_TOP + 1; y <= WATER_TOP + 20; y++) bp.remove(lv.cx + lx, y, lv.cz + lz);
        bp.fill(lv.cx - h - 2, 0, lv.cz - h - 2, lv.cx + h + 2, 1, lv.cz + h + 2, outer);
        bp.fill(lv.cx - h, 2, lv.cz - h, lv.cx + h, WATER_TOP, lv.cz + h, floor);
        for (int lx = -h - 2; lx <= h + 2; lx++)
            for (int lz = -h - 2; lz <= h + 2; lz++) {
                int ring = Math.max(Math.abs(lx), Math.abs(lz));
                if (ring <= h) continue;
                Pattern p = ring == h + 1 ? inner : outer;
                for (int y = 2; y <= top; y++) bp.set(lv.cx + lx, y, lv.cz + lz, p);
            }
    }

    /**
     * Lit windows in the walls: inner face {@code glass}, outer face {@code glow}, two per side every
     * {@code every} blocks. Kept below the start room.
     */
    static void windows(Blueprint bp, Level lv, BlockData glass, BlockData glow, BlockData sill, int startY, int every) {
        int h = lv.h;
        for (int y = startY; y <= lv.ledgeY - 7; y += every) {
            for (Dir side : Dir.values()) {
                for (int off : new int[]{-h / 2 - 1, h / 2}) {
                    for (int w = 0; w < 2; w++)
                        for (int k = 0; k < 3; k++) {
                            int lat = off + w;
                            int ix = side.dx * (h + 1) + (side.alongX() ? 0 : lat);
                            int iz = side.dz * (h + 1) + (side.alongX() ? lat : 0);
                            int ox = side.dx * (h + 2) + (side.alongX() ? 0 : lat);
                            int oz = side.dz * (h + 2) + (side.alongX() ? lat : 0);
                            at(bp, lv, ix, y + k, iz, glass);
                            at(bp, lv, ox, y + k, oz, glow);
                        }
                    for (int w = -1; w < 3; w++) {
                        int lat = off + w;
                        int ox = side.dx * (h + 2) + (side.alongX() ? 0 : lat);
                        int oz = side.dz * (h + 2) + (side.alongX() ? lat : 0);
                        int ix = side.dx * (h + 1) + (side.alongX() ? 0 : lat);
                        int iz = side.dz * (h + 1) + (side.alongX() ? lat : 0);
                        at(bp, lv, ix, y - 1, iz, sill);
                        at(bp, lv, ox, y - 1, oz, sill);
                        at(bp, lv, ix, y + 3, iz, sill);
                        at(bp, lv, ox, y + 3, oz, sill);
                    }
                }
            }
        }
    }

    /** Horizontal trim bands on both wall faces every {@code every} blocks (exterior rhythm). */
    static void bands(Blueprint bp, Level lv, Pattern band, int startY, int every, boolean innerToo) {
        int h = lv.h;
        for (int y = startY; y <= lv.wallTop() - 2; y += every)
            for (int lx = -h - 2; lx <= h + 2; lx++)
                for (int lz = -h - 2; lz <= h + 2; lz++) {
                    int ring = Math.max(Math.abs(lx), Math.abs(lz));
                    if (ring == h + 2 || (innerToo && ring == h + 1)) {
                        BlockData d = band.at(lv.cx + lx, y, lv.cz + lz);
                        if (d != null) at(bp, lv, lx, y, lz, d);
                    }
                }
    }

    /**
     * The start: a doorway through the north wall, the diving board (stripes A/B, tip block), and a
     * cosy start room outside the wall (spruce cabin, carpet, fireplace, lanterns, presents, windows,
     * snowy roof) hanging on corbels.
     */
    static void ledge(Blueprint bp, Level lv, BlockData stripeA, BlockData stripeB, BlockData tip, BlockData trim) {
        int h = lv.h, y = lv.ledgeY;
        int near = lv.roomNear(), back = lv.roomBack();
        int R = Level.ROOM_HALF;
        // room shell
        for (int lx = -R - 1; lx <= R + 1; lx++)
            for (int lz = back - 1; lz <= -h - 1; lz++) {
                at(bp, lv, lx, y, lz, Palette.SPRUCE_PLANKS);
                if (lz >= -h - 2) continue; // the tower wall is the room's front wall
                boolean wall = Math.abs(lx) == R + 1 || lz == back - 1;
                for (int k = 1; k <= 4; k++) {
                    BlockData d = wall ? (Math.abs(lx) == R + 1 && lz == back - 1 ? Palette.STRIPPED_SPRUCE_LOG
                            : k == 1 ? Palette.of(Material.STONE_BRICKS) : Palette.SPRUCE_PLANKS) : Palette.AIR;
                    at(bp, lv, lx, y + k, lz, d);
                }
                at(bp, lv, lx, y + 5, lz, wall ? Palette.STRIPPED_SPRUCE_LOG : Palette.DARK_OAK_PLANKS);
            }
        // corbels under the room
        for (int lx = -R - 1; lx <= R + 1; lx++) {
            at(bp, lv, lx, y - 1, back - 1, Palette.stairs("spruce_stairs", Dir.SOUTH, true));
        }
        for (int lz = back - 1; lz <= -h - 3; lz++) {
            at(bp, lv, -R - 1, y - 1, lz, Palette.stairs("spruce_stairs", Dir.EAST, true));
            at(bp, lv, R + 1, y - 1, lz, Palette.stairs("spruce_stairs", Dir.WEST, true));
        }
        for (int k = 1; k <= 5; k++) {
            int lz = -h - 3 - Math.max(0, 6 - k);
            for (int lx : new int[]{-R - 1, R + 1}) {
                for (int z2 = lz; z2 <= -h - 3; z2++) at(bp, lv, lx, y - k, z2, Palette.SPRUCE_LOG);
            }
        }
        // roof: snowy gable, ridge along z
        for (int i = 0; i <= R + 2; i++) {
            int lxa = -R - 2 + i, lxb = R + 2 - i;
            for (int lz = back - 2; lz <= -h - 3; lz++) {
                if (lxa < lxb) {
                    at(bp, lv, lxa, y + 6 + i, lz, Palette.stairs(i == 0 ? "spruce_stairs" : "smooth_quartz_stairs", Dir.EAST, false));
                    at(bp, lv, lxb, y + 6 + i, lz, Palette.stairs(i == 0 ? "spruce_stairs" : "smooth_quartz_stairs", Dir.WEST, false));
                    for (int fx = lxa + 1; fx < lxb; fx++) {
                        if (lz == back - 2 || lz == back - 1) at(bp, lv, fx, y + 6 + i, lz, Palette.SPRUCE_PLANKS);
                    }
                } else if (lxa == lxb) {
                    at(bp, lv, lxa, y + 6 + i, lz, Palette.SNOW_BLOCK);
                    at(bp, lv, lxa, y + 7 + i, lz, Palette.snowLayer(3));
                }
            }
        }
        for (int lx = -R; lx <= R; lx += 2) at(bp, lv, lx, y + 5, back - 2, light(77, lx, y, back)); // eave lights
        // windows in the side walls
        for (int lz = near - 3; lz <= near - 2; lz++)
            for (int k = 2; k <= 3; k++) {
                at(bp, lv, -R - 1, y + k, lz, Palette.of(Material.LIGHT_BLUE_STAINED_GLASS));
                at(bp, lv, R + 1, y + k, lz, Palette.of(Material.LIGHT_BLUE_STAINED_GLASS));
            }
        // carpet runner, fireplace, presents, lanterns
        for (int lz = back; lz <= near; lz++) {
            for (int lx = -1; lx <= 1; lx++) {
                at(bp, lv, lx, y + 1, lz, Palette.of(lx == 0 ? Material.RED_CARPET : Material.WHITE_CARPET));
            }
        }
        for (int lx = -2; lx <= 2; lx++) {
            for (int k = 1; k <= 3; k++) {
                boolean opening = Math.abs(lx) <= 1 && k <= 2;
                at(bp, lv, lx, y + k, back, opening ? Palette.AIR : Palette.BRICKS);
            }
            at(bp, lv, lx, y + 4, back, Palette.of("spruce_slab[type=bottom]"));
        }
        at(bp, lv, 0, y + 1, back, Palette.CAMPFIRE);
        at(bp, lv, -1, y + 1, back, Palette.of(Material.AIR));
        at(bp, lv, -2, y + 5, back, Palette.LANTERN);
        at(bp, lv, 2, y + 5, back, Palette.LANTERN);
        at(bp, lv, -1, y + 2, back + 1, Palette.RED_WOOL); // stockings hung on the mantel
        at(bp, lv, 1, y + 2, back + 1, Palette.of(Material.LIME_WOOL));
        at(bp, lv, -1, y + 3, back + 1, Palette.WHITE_WOOL);
        at(bp, lv, 1, y + 3, back + 1, Palette.WHITE_WOOL);
        Decor.present(bp, lv.cx - R, y + 1, lv.cz + back, 2, 1, 2, Material.RED_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(bp, lv.cx + R - 1, y + 1, lv.cz + back, 2, 2, 2, Material.GREEN_CONCRETE, Material.RED_WOOL);
        Decor.present(bp, lv.cx - R, y + 1, lv.cz + back + 2, 1, 1, 1, Material.BLUE_CONCRETE, Material.WHITE_WOOL);
        // little potted trees by the door
        for (int lx : new int[]{-R, R}) {
            at(bp, lv, lx, y + 1, near, Palette.of(Material.DECORATED_POT));
            at(bp, lv, lx, y + 2, near, Palette.SPRUCE_LEAVES);
            at(bp, lv, lx, y + 3, near, light(5, lx, y, near));
            at(bp, lv, lx, y + 4, near, Palette.GOLD);
        }
        for (int lx : new int[]{-3, 3})
            for (int lz : new int[]{near - 1, back + 2}) at(bp, lv, lx, y + 4, lz, Palette.HANGING_LANTERN);
        at(bp, lv, 0, y + 4, near - 2, Palette.LIGHT);
        // a garland with bulbs along the front wall, over the doorway
        for (int lx = -R; lx <= R; lx++) {
            at(bp, lv, lx, y + 4, near, Math.floorMod(lx, 2) == 0 ? light(31, lx, y, near) : Palette.SPRUCE_LEAVES);
            if (Math.abs(lx) == 2 || Math.abs(lx) == R) at(bp, lv, lx, y + 3, near, Palette.SPRUCE_LEAVES);
        }
        at(bp, lv, 0, y + 4, near, Palette.RED_WOOL);
        // doorway through both wall rings, with a trimmed arch
        for (int lx = -1; lx <= 1; lx++)
            for (int lz = -h - 2; lz <= -h - 1; lz++) {
                at(bp, lv, lx, y, lz, Palette.SPRUCE_PLANKS);
                for (int k = 1; k <= 3; k++) at(bp, lv, lx, y + k, lz, Palette.AIR);
            }
        for (int lx = -2; lx <= 2; lx++) at(bp, lv, lx, y + 4, -h - 1, trim);
        for (int k = 1; k <= 3; k++) {
            at(bp, lv, -2, y + k, -h - 1, trim);
            at(bp, lv, 2, y + k, -h - 1, trim);
        }
        // the board: stripes from the doorway to the tip, a bright tip edge
        for (int lz = -h; lz <= Level.BOARD_TIP; lz++)
            for (int lx = -Level.BOARD_HALF; lx <= Level.BOARD_HALF; lx++) {
                BlockData d = lz == Level.BOARD_TIP ? tip : Math.floorMod(lz, 2) == 0 ? stripeA : stripeB;
                at(bp, lv, lx, y, lz, d);
            }
        // brackets under the board root (margin row only)
        for (int lx = -1; lx <= 1; lx++) {
            at(bp, lv, lx, y - 1, -h, Palette.stairs("spruce_stairs", Dir.SOUTH, true));
            at(bp, lv, lx, y - 2, -h, Palette.SPRUCE_FENCE);
        }
        // lanterns either side of the doorway inside the shaft (margin row)
        for (int lx : new int[]{-3, 3}) {
            at(bp, lv, lx, y, -h, trim);
            at(bp, lv, lx, y + 1, -h, Palette.SPRUCE_FENCE);
            at(bp, lv, lx, y + 2, -h, Palette.LANTERN);
        }
    }

    /**
     * Festive crown on the wall top: merlons, corner towers with glowing caps, snow, string lights
     * crossing over the shaft opening, icicles on the inner rim.
     */
    static void crown(Blueprint bp, Level lv, BlockData merlon, BlockData pillar, BlockData cap, long seed) {
        crown(bp, lv, merlon, Pattern.of(pillar), cap, seed);
    }

    static void crown(Blueprint bp, Level lv, BlockData merlon, Pattern pillar, BlockData cap, long seed) {
        int h = lv.h, top = lv.wallTop();
        for (int lx = -h - 2; lx <= h + 2; lx++)
            for (int lz = -h - 2; lz <= h + 2; lz++) {
                int ring = Math.max(Math.abs(lx), Math.abs(lz));
                if (ring == h + 2) {
                    boolean m = Math.floorMod(lx + lz, 2) == 0;
                    at(bp, lv, lx, top + 1, lz, m ? merlon : Palette.snowLayer(2));
                    if (m) at(bp, lv, lx, top + 2, lz, Palette.snowLayer(1));
                } else if (ring == h + 1) {
                    at(bp, lv, lx, top + 1, lz, Palette.snowLayer(3));
                }
            }
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                int px = sx * (h + 2), pz = sz * (h + 2);
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++)
                        for (int y = top - 8; y <= top + 3; y++)
                            at(bp, lv, px + dx, y, pz + dz, pillar.at(lv.cx + px + dx, y, lv.cz + pz + dz));
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++) at(bp, lv, px + dx, top + 4, pz + dz, Palette.snowLayer(2));
                at(bp, lv, px, top + 4, pz, cap);
                // a little tree on each corner tower
                Decor.christmasTree(bp, lv.cx + px, top + 5, lv.cz + pz, 7, seed + sx * 7 + sz * 13);
            }
        // a cornice ring overhanging the shaft (the icicles hang from it)
        for (int i = -h; i <= h; i++)
            for (int[] c : new int[][]{{i, -h}, {i, h}, {-h, i}, {h, i}}) {
                at(bp, lv, c[0], top + 1, c[1], merlon);
                at(bp, lv, c[0], top + 2, c[1], Palette.snowLayer(2));
            }
        Decor.stringLights(bp, new Pos(lv.cx - h - 1, top + 1, lv.cz - h - 1), new Pos(lv.cx + h + 1, top + 1, lv.cz + h + 1), 4, seed);
        Decor.stringLights(bp, new Pos(lv.cx + h + 1, top + 1, lv.cz - h - 1), new Pos(lv.cx - h - 1, top + 1, lv.cz + h + 1), 4, seed + 1);
        // icicles under the inner rim (margin ring only, above the board)
        for (int i = -h; i <= h; i++) {
            for (int[] c : new int[][]{{i, -h}, {i, h}, {-h, i}, {h, i}}) {
                int len = (int) (rnd(seed + 9, c[0], 0, c[1]) * 4);
                for (int k = 0; k < len; k++) {
                    at(bp, lv, c[0], top - k, c[1], k == len - 1 ? Palette.ICE : Palette.PACKED_ICE);
                }
                if (len == 0 && rnd(seed + 10, c[0], 0, c[1]) < 0.3) at(bp, lv, c[0], top, c[1], Palette.HANGING_LANTERN);
            }
        }
    }

    /** Landing pool: water y 3..WATER_TOP over {@code shape}, a glowing basin, flush rim lights. */
    static void pool(Blueprint bp, Level lv, Cells shape, BlockData basin, BlockData rimA, BlockData rimB) {
        int h = lv.h;
        for (int lx = -h + 1; lx <= h - 1; lx++)
            for (int lz = -h + 1; lz <= h - 1; lz++) {
                if (!shape.test(lx, lz)) continue;
                boolean glow = Math.floorMod(lx, 3) == 0 && Math.floorMod(lz, 3) == 0;
                at(bp, lv, lx, 2, lz, glow ? Palette.SEA_LANTERN : basin);
                for (int y = 3; y <= WATER_TOP; y++) at(bp, lv, lx, y, lz, Palette.WATER);
            }
        int i = 0;
        for (int lx = -h; lx <= h; lx++)
            for (int lz = -h; lz <= h; lz++) {
                if (shape.test(lx, lz)) continue;
                boolean edge = false;
                for (int dx = -1; dx <= 1 && !edge; dx++)
                    for (int dz = -1; dz <= 1 && !edge; dz++) if (shape.test(lx + dx, lz + dz)) edge = true;
                if (edge) at(bp, lv, lx, WATER_TOP, lz, Math.floorMod(lx + lz, 2) == 0 ? rimA : rimB);
            }
    }

    /** Invisible light blocks: margin ring and a sparse interior grid (no collision, lights the fall). */
    static void lights(Blueprint bp, Level lv) {
        int h = lv.h;
        BlockData l15 = Palette.light(15), l12 = Palette.light(12);
        for (int y = WATER_TOP + 2; y <= lv.ledgeY + 6; y += 5) {
            for (int i = -h + 1; i <= h - 1; i += 4) {
                bp.setIfAbsent(lv.cx + i, y, lv.cz - h, l15);
                bp.setIfAbsent(lv.cx + i, y, lv.cz + h, l15);
                bp.setIfAbsent(lv.cx - h, y, lv.cz + i, l15);
                bp.setIfAbsent(lv.cx + h, y, lv.cz + i, l15);
            }
        }
        for (int y = WATER_TOP + 4; y <= lv.ledgeY - 2; y += 8)
            for (int lx = -h / 2; lx <= h / 2; lx += Math.max(2, h / 2))
                for (int lz = -h / 2; lz <= h / 2; lz += Math.max(2, h / 2))
                    bp.setIfAbsent(lv.cx + lx, y, lv.cz + lz, l12);
    }

    /** Lamp posts in the four margin corners at the bottom and small presents along the margin. */
    static void bottomDecor(Blueprint bp, Level lv, long seed) {
        int h = lv.h;
        Random r = new Random(seed);
        // candy-striped lamps in the four margin corners (nothing sticks out of the margin)
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                for (int k = 1; k <= 4; k++) at(bp, lv, sx * h, WATER_TOP + k, sz * h, k % 2 == 0 ? Palette.RED : Palette.WHITE);
                at(bp, lv, sx * h, WATER_TOP + 5, sz * h, Palette.GOLD);
                at(bp, lv, sx * h, WATER_TOP + 6, sz * h, Palette.LANTERN);
            }
        for (int i = -h + 2; i <= h - 2; i += 3) {
            for (int[] c : new int[][]{{i, -h}, {i, h}, {-h, i}, {h, i}}) {
                if (r.nextDouble() < 0.5) continue;
                Material box = Palette.pick(Palette.PRESENT_BOXES, r);
                at(bp, lv, c[0], WATER_TOP + 1, c[1], Palette.of(box));
                at(bp, lv, c[0], WATER_TOP + 2, c[1], Palette.of(Material.YELLOW_CARPET));
            }
        }
    }

    /** Garland around the inner walls (margin ring): leaves with light bulbs, every {@code every} y. */
    static void garlands(Blueprint bp, Level lv, int startY, int every, long seed) {
        int h = lv.h;
        for (int y0 = startY; y0 <= lv.ledgeY - 4; y0 += every) {
            for (int i = -h; i <= h; i++) {
                int sag = (int) Math.round(1.5 - 1.5 * Math.cos(Math.floorMod(i + h, 6) / 6.0 * 2 * Math.PI));
                int y = y0 - sag;
                for (int[] c : new int[][]{{i, -h}, {i, h}, {-h, i}, {h, i}}) {
                    if (c[1] == -h && Math.abs(c[0]) <= 3 && y >= lv.ledgeY - 3) continue;
                    BlockData d = Math.floorMod(i, 3) == 0 ? light(seed, c[0], y, c[1]) : Palette.SPRUCE_LEAVES;
                    at(bp, lv, c[0], y, c[1], d);
                }
            }
        }
    }

    // =====================================================================================
    // Obstacle pieces
    // =====================================================================================

    /**
     * A 2-thick peppermint candy disc, white underside with a red rim. Top: small discs (r under 3.5)
     * are concentric rings (red rim, white ring, red heart: a 4-wedge pattern reads as a "+" at that
     * size); big ones are a white disc with six curved red swirl arms and a red rim.
     */
    static void peppermint(Blueprint bp, int x, int y, int z, double r) {
        int ir = (int) Math.ceil(r) + 1;
        int outer = (int) Math.floor(Math.sqrt(r * r + r * 0.6)); // the disc's outermost whole ring (Shapes.inCircle)
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++) {
                if (!Shapes.inCircle(dx, dz, r)) continue;
                double d = Math.sqrt(dx * dx + dz * dz);
                BlockData top;
                if (r < 3.5) {
                    // rings by whole distance, counted from the rim (always red) inwards
                    top = Math.floorMod(outer - (int) Math.floor(d), 2) == 0 ? Palette.RED : Palette.WHITE;
                } else if (d > r - 0.6) {
                    top = Palette.RED;
                } else {
                    double a = Math.atan2(dz + 0.01, dx + 0.01) + d * 0.6;
                    int seg = (int) Math.floor((a + 6 * Math.PI) / (Math.PI / 3));
                    top = d < 1.0 ? Palette.WHITE : seg % 2 == 0 ? Palette.RED : Palette.WHITE;
                }
                bp.set(x + dx, y + 1, z + dz, top);
                bp.set(x + dx, y, z + dz, d > r - 0.9 ? Palette.RED : Palette.of(Material.WHITE_TERRACOTTA));
            }
    }

    /** A horizontal branch (2x2 log beam) across the shaft along X (alongX) or Z, with snow and needles on top. */
    static void branch(Blueprint bp, Level lv, boolean alongX, int at, int y, long seed) {
        int h = lv.h;
        BlockData log = Palette.axis("spruce_log", alongX ? 'x' : 'z');
        for (int i = -h; i <= h; i++)
            for (int t = 0; t < 2; t++)
                for (int k = 0; k < 2; k++) {
                    int lx = alongX ? i : at + t, lz = alongX ? at + t : i;
                    at(bp, lv, lx, y + k, lz, log);
                }
        for (int i = -h; i <= h; i++)
            for (int t = 0; t < 2; t++) {
                int lx = alongX ? i : at + t, lz = alongX ? at + t : i;
                double r = rnd(seed, lx, y, lz);
                BlockData d = r < 0.35 ? Palette.SPRUCE_LEAVES : r < 0.45 ? light(seed, lx, y, lz)
                        : r < 0.8 ? Palette.snowLayer(2) : null;
                if (d != null) at(bp, lv, lx, y + 2, lz, d);
            }
    }

    /** A bauble hanging from the branch whose bottom is {@code beamBottom}: chain then ball. Returns the ball's lowest y. */
    static int bauble(Blueprint bp, Level lv, int lx, int lz, int beamBottom, int chain, double r, Material colour) {
        int capH = r >= 4 ? 2 : 1;
        int ext = (int) Math.floor(r + 0.3);
        int hook = beamBottom - 1 - chain;
        int cy = hook - 1 - capH - ext;
        Decor.ornamentBall(bp, lv.cx + lx, cy, lv.cz + lz, r, colour);
        for (int y = hook + 1; y < beamBottom; y++) at(bp, lv, lx, y, lz, Palette.CHAIN);
        return cy - ext;
    }

    /** Coloured sprinkles in the icing. */
    static final BlockData[] SPRINKLES = {Palette.of(Material.PINK_CONCRETE), Palette.of(Material.LIME_CONCRETE),
            Palette.of(Material.LIGHT_BLUE_CONCRETE), Palette.of(Material.YELLOW_CONCRETE)};

    /**
     * An icing floor across the shaft with holes (gingerbread underneath). The top is snow-white icing
     * with a piped grid every 4 blocks, a 2-block gingerbread border along the walls and about 10%
     * sprinkles, so its scale and distance read from far above; every hole has a continuous red/white
     * candy frame (8 neighbours).
     */
    static void icingFloor(Blueprint bp, Level lv, int y, int[][] holes, long seed) {
        int h = lv.h;
        for (int lx = -h; lx <= h; lx++)
            for (int lz = -h; lz <= h; lz++) {
                if (inHoles(holes, lx, lz)) continue;
                double r = rnd(seed, lx, y, lz);
                boolean rim = nearHole(holes, lx, lz);
                BlockData top;
                if (rim) top = Math.floorMod(lx + lz, 2) == 0 ? Palette.RED : Palette.WHITE;
                else if (Math.max(Math.abs(lx), Math.abs(lz)) >= h - 1) top = r < 0.85 ? Palette.BROWN_TERRACOTTA : b(Material.BROWN_CONCRETE);
                else if (r < 0.1) top = SPRINKLES[(int) (r * 1000) % SPRINKLES.length];
                else if (Math.floorMod(lx, 4) == 0 || Math.floorMod(lz, 4) == 0) top = Palette.WHITE_TERRACOTTA;
                else top = Palette.SNOW_BLOCK;
                at(bp, lv, lx, y, lz, top);
                at(bp, lv, lx, y - 1, lz, r < 0.85 ? Palette.BROWN_TERRACOTTA : b(Material.BROWN_CONCRETE));
                // icing drips hang under the hole edges (capped: always under the floor)
                if (rim && rnd(seed + 1, lx, y, lz) < 0.45) {
                    at(bp, lv, lx, y - 2, lz, Palette.WHITE_TERRACOTTA);
                }
            }
    }

    /**
     * A damper (2 thick) with openings: a stone-brick plate (it stands out from the brick walls), soot
     * underneath; every opening has a continuous glowing frame of embers (magma) and blackstone, so
     * the holes are the brightest thing on the plate.
     */
    static void baffle(Blueprint bp, Level lv, int y, int[][] holes, long seed) {
        int h = lv.h;
        for (int lx = -h; lx <= h; lx++)
            for (int lz = -h; lz <= h; lz++) {
                if (inHoles(holes, lx, lz)) continue;
                double r = rnd(seed, lx, y, lz);
                BlockData top = nearHole(holes, lx, lz)
                        ? (Math.floorMod(lx + lz, 2) == 0 ? b(Material.MAGMA_BLOCK) : b(Material.POLISHED_BLACKSTONE_BRICKS))
                        : r < 0.8 ? Palette.STONE_BRICKS : r < 0.93 ? b(Material.CRACKED_STONE_BRICKS) : b(Material.ANDESITE);
                at(bp, lv, lx, y, lz, top);
                at(bp, lv, lx, y - 1, lz, r < 0.5 ? b(Material.BLACKSTONE) : r < 0.85 ? Palette.BRICKS : Palette.COAL_BLOCK);
            }
    }

    // =====================================================================================
    // Level 1: Candy Cane Forest (easy)
    // =====================================================================================

    static List<LayerSpec> candy(Blueprint bp, Level lv) {
        long seed = 1001;
        int h = lv.h;
        // a dark fir-forest wall: needles, regular fir trunks, warm bulbs and a few red baubles
        Pattern forest = (x, y, z) -> {
            if (Math.floorMod(x + z, 6) == 0) return Palette.SPRUCE_LOG;
            double r = rnd(seed, x, y, z);
            if (r < 0.035) return light(seed, x, y, z);
            if (r < 0.05) return Palette.RED;
            if (r < 0.3) return Palette.DARK_OAK_LEAVES;
            return Palette.SPRUCE_LEAVES;
        };
        Pattern stripes = Pattern.diagonal(4, Palette.RED, Palette.WHITE);
        Pattern floor = Pattern.sprinkle(seed, Palette.SNOW_BLOCK, Palette.WHITE, 0.3);
        shell(bp, lv, forest, stripes, floor);
        bands(bp, lv, (x, y, z) -> Palette.GOLD, 24, 32, false);
        windows(bp, lv, Palette.YELLOW_GLASS, Palette.OCHRE_FROGLIGHT, Palette.WHITE, 16, 20);

        Blueprint part = new Blueprint();
        // ---- layer A: giant peppermint lollipops (sticks stand on the forest floor below)
        int yA = lv.ledgeY - 24;
        int yP = lv.ledgeY - 55;           // forest floor plate
        double[][] discs = {{1, 2, 3.5}, {-6, -4, 2.5}, {6, -6, 2.0}, {-4, 5, 3.0}};
        for (double[] d : discs) {
            int x = lv.cx + (int) d[0], z = lv.cz + (int) d[1];
            peppermint(part, x, yA, z, d[2]);
            for (int y = yA - 1; y > yP; y--) part.set(x, y, z, Math.floorMod(y, 3) == 0 ? Palette.QUARTZ : Palette.WHITE);
        }
        // ---- layer B: candy cane forest on a snowy plate with holes
        int[][] holes = {{1, -8, 5, -4}, {-5, -8, -2, -5}, {-7, 2, -5, 5}, {4, 2, 7, 5}};
        for (int lx = -h; lx <= h; lx++)
            for (int lz = -h; lz <= h; lz++) {
                if (inHoles(holes, lx, lz)) continue;
                boolean rim = nearHole(holes, lx, lz);
                double r = rnd(seed + 3, lx, yP, lz);
                part.set(lv.cx + lx, yP, lv.cz + lz, rim ? (Math.floorMod(lx + lz, 2) == 0 ? Palette.RED : Palette.WHITE)
                        : r < 0.7 ? Palette.SNOW_BLOCK : Palette.WHITE);
                part.set(lv.cx + lx, yP - 1, lv.cz + lz, Palette.of(Material.WHITE_TERRACOTTA));
                if (!rim && r < 0.4) part.set(lv.cx + lx, yP + 1, lv.cz + lz, Palette.snowLayer(1 + (int) (r * 5)));
            }
        int[][] canes = {{5, -2, 12, 3}, {-7, 1, 13, 1}, {-2, 6, 15, 3}, {2, 7, 11, 1}};
        Dir[] dirs = Dir.values();
        for (int[] c : canes) {
            Decor.candyCane(part, lv.cx + c[0], yP + 1, lv.cz + c[1], c[2], dirs[c[3]], 2);
        }
        // small snowy firs on the forest floor with lights
        Decor.christmasTree(part, lv.cx - 4, yP + 1, lv.cz - 2, 7, seed + 5);
        mergeInterior(bp, part, lv);

        pool(bp, lv, (x, z) -> Math.max(Math.abs(x), Math.abs(z)) <= 6 && Math.abs(x) + Math.abs(z) <= 10,
                Palette.of(Material.LIGHT_BLUE_CONCRETE), Palette.RED, Palette.WHITE);
        ledge(bp, lv, Palette.RED, Palette.WHITE, Palette.GOLD, Palette.RED);
        crown(bp, lv, Palette.RED, Pattern.bandsY(2, Palette.RED, Palette.WHITE), Palette.GOLD, seed);
        garlands(bp, lv, yA + 10, 16, seed);
        bottomDecor(bp, lv, seed);
        lights(bp, lv);
        return List.of(
                new LayerSpec("Start Ledge", lv.ledgeY, lv.ledgeY),
                new LayerSpec("Peppermint Lollipops", yA + 1, yA),
                new LayerSpec("Candy Cane Forest", yP + 17, yP - 1),
                new LayerSpec("Landing Pool", WATER_TOP + 2, WATER_TOP));
    }

    // =====================================================================================
    // Level 2: Ornament Drop (easy)
    // =====================================================================================

    static List<LayerSpec> ornament(Blueprint bp, Level lv) {
        long seed = 2002;
        int h = lv.h;
        Pattern trunkIn = (x, y, z) -> {
            double r = rnd(seed, x, y, z);
            if (Math.floorMod(y, 7) == 0) return r < 0.5 ? b("stripped_spruce_wood[axis=y]") : b("stripped_oak_wood[axis=y]");
            if (r < 0.015) return Palette.SHROOMLIGHT;
            if (r < 0.55) return Palette.STRIPPED_SPRUCE_LOG;
            if (r < 0.8) return b("stripped_spruce_wood[axis=y]");
            return Palette.SPRUCE_PLANKS;
        };
        Pattern bark = (x, y, z) -> {
            double r = rnd(seed + 1, x, y, z);
            if (r < 0.02) return Palette.SNOW_BLOCK;
            if (Math.floorMod(x + z + (int) (rnd(seed + 2, x, y / 5, z) * 2), 4) == 0) return b("dark_oak_log[axis=y]");
            return Palette.SPRUCE_LOG;
        };
        Pattern floor = Pattern.random(seed, List.of(b(Material.PODZOL), b(Material.MOSS_BLOCK), b(Material.ROOTED_DIRT)));
        shell(bp, lv, trunkIn, bark, floor);
        windows(bp, lv, Palette.of(Material.ORANGE_STAINED_GLASS), Palette.SHROOMLIGHT, Palette.STRIPPED_SPRUCE_LOG, 14, 18);

        Blueprint part = new Blueprint();
        Material[] cols = {Material.RED_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.PURPLE_CONCRETE,
                Material.LIME_CONCRETE, Material.MAGENTA_CONCRETE, Material.RED_STAINED_GLASS, Material.YELLOW_CONCRETE};
        // ---- A: branch along X at z 1..2
        int yA = lv.ledgeY - 22;
        branch(part, lv, true, 1, yA, seed);
        int lowA = Math.min(bauble(part, lv, -4, 1, yA, 2, 3, cols[0]), bauble(part, lv, 5, 2, yA, 1, 3.5, cols[1]));
        // ---- B: branch along Z at x -1..0
        int yB = lv.ledgeY - 52;
        branch(part, lv, false, -1, yB, seed + 1);
        int lowB = Math.min(bauble(part, lv, 0, -5, yB, 3, 2.5, cols[2]), bauble(part, lv, -1, 4, yB, 1, 3.5, cols[5]));
        // ---- C: branch along X at z -7..-6
        int yC = lv.ledgeY - 80;
        branch(part, lv, true, -7, yC, seed + 2);
        int lowC = Math.min(bauble(part, lv, -5, -7, yC, 2, 2.5, cols[3]), bauble(part, lv, 6, -6, yC, 4, 2, cols[4]));
        lowC = Math.min(lowC, bauble(part, lv, 0, -6, yC, 6, 2, cols[6]));
        mergeInterior(bp, part, lv);

        pool(bp, lv, (x, z) -> Shapes.inCircle(x, z + 2, 6.2), Palette.of(Material.LIGHT_BLUE_CONCRETE),
                Palette.OCHRE_FROGLIGHT, Palette.GOLD);
        ledge(bp, lv, Palette.SPRUCE_PLANKS, Palette.STRIPPED_SPRUCE_LOG, Palette.GOLD, Palette.SPRUCE_LOG);
        crown(bp, lv, Palette.SPRUCE_LOG, Palette.SPRUCE_WOOD, Palette.SHROOMLIGHT, seed);
        // two tiers of drooping boughs round the trunk (outside), snowy, with light bulbs
        for (int tier = 0; tier < 2; tier++) {
            int reach = tier == 0 ? 5 : 7;
            int base = lv.wallTop() - 4 - tier * 16;
            for (int lx = -h - 2 - reach; lx <= h + 2 + reach; lx++)
                for (int lz = -h - 2 - reach; lz <= h + 2 + reach; lz++) {
                    int ring = Math.max(Math.abs(lx), Math.abs(lz));
                    if (ring <= h + 2 || (lz < -h - 2 && Math.abs(lx) <= Level.ROOM_HALF + 2 && tier == 0)) continue;
                    int out = ring - h - 2;
                    double r = rnd(seed + 7 + tier, lx, 0, lz);
                    if (out > reach - 1 && r < 0.5) continue;
                    int y0 = base - out / 2;
                    at(bp, lv, lx, y0, lz, r < 0.07 ? light(seed, lx, y0, lz) : r < 0.25 ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES);
                    if (out <= 2) at(bp, lv, lx, y0 - 1, lz, Palette.SPRUCE_LEAVES);
                    if (r > 0.45) at(bp, lv, lx, y0 + 1, lz, Palette.snowLayer(r > 0.8 ? 3 : 1));
                }
        }
        garlands(bp, lv, yC + 10, 14, seed);
        bottomDecor(bp, lv, seed);
        lights(bp, lv);
        return List.of(
                new LayerSpec("Start Ledge", lv.ledgeY, lv.ledgeY),
                new LayerSpec("Red And Blue Baubles", yA + 2, lowA),
                new LayerSpec("Purple Bauble Branch", yB + 2, lowB),
                new LayerSpec("Low Branch", yC + 2, lowC),
                new LayerSpec("Landing Pool", WATER_TOP + 2, WATER_TOP));
    }

    // =====================================================================================
    // Level 3: Gingerbread Tower (medium)
    // =====================================================================================

    static List<LayerSpec> gingerbread(Blueprint bp, Level lv) {
        long seed = 3003;
        int h = lv.h;
        // gingerbread with piped icing: a white line every 10 blocks, drips under it, a row of
        // gumdrop "buttons" between the lines, and a soft bake texture
        Material[] gumC = {Material.RED_CONCRETE, Material.LIME_CONCRETE, Material.YELLOW_CONCRETE, Material.MAGENTA_CONCRETE};
        Pattern ginger = (x, y, z) -> {
            int m = Math.floorMod(y, 10);
            if (m == 0) return Palette.WHITE;
            if (m == 9 && Math.floorMod(x + z, 2) == 0) return Palette.WHITE_TERRACOTTA;
            if (m == 5 && Math.floorMod(x + z, 4) == 0) return Palette.of(gumC[Math.floorMod((x + z) / 4 + y / 10, gumC.length)]);
            return rnd(seed, x, y, z) < 0.95 ? Palette.BROWN_TERRACOTTA : b(Material.BROWN_CONCRETE);
        };
        Pattern outer = (x, y, z) -> Math.floorMod(y, 12) == 0 ? Palette.WHITE
                : Math.floorMod(y, 12) == 11 && Math.floorMod(x + z, 2) == 0 ? Palette.WHITE_TERRACOTTA : Palette.BROWN_TERRACOTTA;
        shell(bp, lv, ginger, outer, Pattern.sprinkle(seed, Palette.WHITE, Palette.QUARTZ, 0.3));
        windows(bp, lv, Palette.YELLOW_GLASS, Palette.GLOWSTONE, Palette.WHITE, 13, 20);

        Blueprint part = new Blueprint();
        int[] floorYs = {lv.ledgeY - 20, lv.ledgeY - 40, lv.ledgeY - 60, lv.ledgeY - 80, lv.ledgeY - 98};
        // route: right of the board, drift ~1 block right before the attic, then stay in that column;
        // the left hole is a trap that ends on the kitchen floor; the rest are decoys you can't reach
        int[][][] holes = {
                {{3, -7, 5, -4}, {-4, -4, -2, -3}, {-1, 3, 1, 5}, {5, 4, 6, 5}},
                {{3, -6, 4, -3}, {-4, -3, -3, -2}, {-6, 5, -5, 6}, {5, 1, 6, 2}},
                {{3, -6, 5, -3}, {2, 4, 3, 5}, {-5, -7, -4, -6}, {-1, 0, 0, 1}},
                {{3, -5, 4, -3}, {-2, 2, -1, 3}, {-6, -7, -5, -6}, {5, 5, 6, 6}},
                {{3, -5, 5, -3}, {0, 5, 1, 6}, {-6, 0, -5, 1}}};
        List<LayerSpec> layers = new ArrayList<>();
        layers.add(new LayerSpec("Start Ledge", lv.ledgeY, lv.ledgeY));
        String[] names = {"Attic Floor", "Bedroom Floor", "Kitchen Floor", "Parlour Floor", "Cellar Floor"};
        for (int f = 0; f < floorYs.length; f++) {
            int y = floorYs[f];
            icingFloor(part, lv, y, holes[f], seed + f);
            // candy lamps and gumdrops in the floor corners (part of the floor layer)
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sz = -1; sz <= 1; sz += 2) {
                    int lx = sx * (h - 1), lz = sz * (h - 1);
                    if (inHoles(holes[f], lx, lz)) continue;
                    Decor.lampPost(part, lv.cx + lx, y + 1, lv.cz + lz, 4);
                }
            Material[] gum = {Material.RED_STAINED_GLASS, Material.LIME_STAINED_GLASS, Material.YELLOW_STAINED_GLASS,
                    Material.MAGENTA_STAINED_GLASS};
            Random r = new Random(seed + f);
            for (int g = 0; g < 7; g++) {
                int lx = -h + 2 + r.nextInt(2 * h - 3), lz = -h + 2 + r.nextInt(2 * h - 3);
                boolean clear = true;
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++) if (inHoles(holes[f], lx + dx, lz + dz)) clear = false;
                if (clear) part.set(lv.cx + lx, y + 1, lv.cz + lz, Palette.of(gum[g % gum.length]));
            }
            layers.add(new LayerSpec(names[f], y + 5, y - 2));
        }
        mergeInterior(bp, part, lv);
        pool(bp, lv, (x, z) -> Shapes.inCircle(x - 4, z + 4, 3.2), Palette.of(Material.LIGHT_BLUE_CONCRETE),
                Palette.RED, Palette.WHITE);
        ledge(bp, lv, Palette.WHITE, Palette.BROWN_TERRACOTTA, Palette.RED, Palette.WHITE);
        crown(bp, lv, Palette.WHITE, Palette.BROWN_TERRACOTTA, Palette.of(Material.RED_STAINED_GLASS), seed);
        // gumdrops on the crown merlons, and a white icing cornice with drips round the top of the walls
        Material[] gumTop = {Material.RED_STAINED_GLASS, Material.LIME_STAINED_GLASS, Material.YELLOW_STAINED_GLASS,
                Material.MAGENTA_STAINED_GLASS};
        int top = lv.wallTop();
        for (int lx = -h - 2; lx <= h + 2; lx++)
            for (int lz = -h - 2; lz <= h + 2; lz++) {
                if (Math.max(Math.abs(lx), Math.abs(lz)) != h + 2 || Math.floorMod(lx + lz, 2) != 0) continue;
                if (Math.abs(lx) >= h + 1 && Math.abs(lz) >= h + 1) continue; // corner towers
                at(bp, lv, lx, top + 2, lz, b(gumTop[Math.floorMod(lx * 3 + lz * 5, gumTop.length)]));
            }
        for (int lx = -h - 3; lx <= h + 3; lx++)
            for (int lz = -h - 3; lz <= h + 3; lz++) {
                if (Math.max(Math.abs(lx), Math.abs(lz)) != h + 3) continue;
                if (lz < 0 && Math.abs(lx) <= Level.ROOM_HALF + 2) continue; // the start room's roof
                int x = lv.cx + lx, z = lv.cz + lz;
                bp.setIfAbsent(x, top, z, Palette.WHITE);
                int drip = (int) (rnd(seed + 21, lx, 0, lz) * 3);
                for (int k = 1; k <= drip; k++) bp.setIfAbsent(x, top - k, z, Palette.WHITE_TERRACOTTA);
            }
        bottomDecor(bp, lv, seed);
        lights(bp, lv);
        layers.add(new LayerSpec("Landing Pool", WATER_TOP + 2, WATER_TOP));
        return layers;
    }

    // =====================================================================================
    // Level 4: Present Avalanche (medium)
    // =====================================================================================

    /**
     * Fills the effective area at {@code y} with present boxes, leaving the open bands free:
     * {@code openX} = local x columns kept open (whole rows along z), {@code openZ} = local z rows.
     */
    static int presentPile(Blueprint bp, Level lv, int y, int[] openX, int[] openZ, long seed) {
        int h = lv.h, e = h - 1;
        List<Integer> xs = cuts(-e, e, openX), zs = cuts(-e, e, openZ);
        Random r = new Random(seed);
        int top = y;
        for (int i = 0; i + 1 < xs.size(); i += 2)
            for (int j = 0; j + 1 < zs.size(); j += 2) {
                int x1 = xs.get(i), x2 = xs.get(i + 1), z1 = zs.get(j), z2 = zs.get(j + 1);
                if (x2 < x1 || z2 < z1) continue;
                int hh = 3 + r.nextInt(4);
                // same random draws as Decor.present(.., Random), so the piles keep their colours
                Material box = Palette.pick(Palette.PRESENT_BOXES, r);
                Material ribbon = Palette.ribbonFor(box, r);
                int bw = x2 - x1 + 1, bd = z2 - z1 + 1;
                Decor.present(bp, lv.cx + x1, y, lv.cz + z1, bw, hh, bd, box, ribbon);
                top = Math.max(top, y + hh + 3);
                boolean big = bw >= 5 && bd >= 5;
                // Decor's bow is a 1-thick stepped fin: on big boxes it reads as a comb from above, so
                // big boxes get a flat two-loop bow instead (or the stacked parcel's own bow)
                if (big) {
                    for (int xx = x1; xx <= x2; xx++)
                        for (int zz = z1; zz <= z2; zz++)
                            for (int k = 0; k <= 3; k++) bp.remove(lv.cx + xx, y + hh + k, lv.cz + zz);
                }
                // a smaller present stacked on top of big boxes
                if (x2 - x1 >= 4 && z2 - z1 >= 4 && r.nextDouble() < 0.7) {
                    int w = 2 + r.nextInt(2), d = 2 + r.nextInt(2);
                    int sx = x1 + r.nextInt(x2 - x1 - w + 2), sz = z1 + r.nextInt(z2 - z1 - d + 2);
                    Decor.present(bp, lv.cx + sx, y + hh, lv.cz + sz, w, 2, d, r);
                    top = Math.max(top, y + hh + 2 + 3);
                } else if (big) {
                    bigBow(bp, lv.cx + x1, y + hh, lv.cz + z1, bw, bd, Palette.of(ribbon));
                }
            }
        return top;
    }

    /**
     * A flat bow for a big present (box min corner x, z; {@code yb} = the first block above the box):
     * a knot on the ribbon crossing and two loops that widen outwards along the long side, their outer
     * ends and edges raised one block, plus two short tails. Clipped to the box top.
     */
    static void bigBow(Blueprint bp, int x, int yb, int z, int w, int d, BlockData rb) {
        int rw = w >= 6 ? 2 : 1, rd = d >= 6 ? 2 : 1;
        int rx0 = x + (w - rw) / 2, rz0 = z + (d - rd) / 2;
        boolean alongX = w >= d;
        int len = Math.min(3, ((alongX ? w - rw : d - rd) / 2));
        for (int a = 0; a < rw; a++) for (int c = 0; c < rd; c++) {
            bp.set(rx0 + a, yb, rz0 + c, rb);
            bp.set(rx0 + a, yb + 1, rz0 + c, rb);
        }
        for (int i = 1; i <= len; i++) {
            int spread = i >= 2 ? 1 : 0;
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                int along = sgn < 0 ? -i : (alongX ? rw : rd) - 1 + i;
                int across0 = -spread, across1 = (alongX ? rd : rw) - 1 + spread;
                for (int c = across0; c <= across1; c++) {
                    int bx = alongX ? rx0 + along : rx0 + c, bz = alongX ? rz0 + c : rz0 + along;
                    if (bx < x || bx >= x + w || bz < z || bz >= z + d) continue;
                    bp.set(bx, yb, bz, rb);
                    if (i == len || c == across0 || c == across1) bp.set(bx, yb + 1, bz, rb);
                }
            }
        }
        // tails down the box top, off the knot's other side
        for (int t = 1; t <= 2; t++) {
            int bx = alongX ? rx0 - 1 + (t - 1) * (rw + 1) : rx0 + (alongX ? 0 : rw) + t - 1;
            int bz = alongX ? rz0 + rd + t - 1 : rz0 - 1 + (t - 1) * (rd + 1);
            if (bx >= x && bx < x + w && bz >= z && bz < z + d) bp.set(bx, yb, bz, rb);
        }
    }

    /** Splits [lo, hi] into filled runs around the open values: returns run start/end pairs. */
    static List<Integer> cuts(int lo, int hi, int[] open) {
        List<Integer> out = new ArrayList<>();
        int start = lo;
        for (int v = lo; v <= hi + 1; v++) {
            boolean isOpen = v > hi;
            for (int o : open) if (o == v) isOpen = true;
            if (isOpen) {
                if (v - 1 >= start) {
                    out.add(start);
                    out.add(v - 1);
                }
                start = v + 1;
            }
        }
        return out;
    }

    static List<LayerSpec> presents(Blueprint bp, Level lv) {
        long seed = 4004;
        Pattern paper = (x, y, z) -> {
            boolean dot = Math.floorMod(y, 4) == 0 && Math.floorMod(x + z, 4) == 0
                    || Math.floorMod(y, 4) == 2 && Math.floorMod(x + z, 4) == 2;
            return dot ? Palette.WHITE : Palette.RED;
        };
        Pattern outer = (x, y, z) -> {
            boolean ribbon = Math.floorMod(x, 48) == 0 || z == 0 || Math.floorMod(y, 30) < 2;
            if (ribbon) return Palette.GOLD;
            return Math.floorMod(x + z + y, 8) < 4 ? Palette.GREEN : b(Material.LIME_CONCRETE);
        };
        shell(bp, lv, paper, outer, Pattern.sprinkle(seed, Palette.WHITE, Palette.SNOW_BLOCK, 0.4));
        windows(bp, lv, Palette.of(Material.WHITE_STAINED_GLASS), Palette.SEA_LANTERN, Palette.GOLD, 15, 22);
        // gold ribbon bands down the middle of each inner wall
        for (int y = 2; y <= lv.wallTop(); y++)
            for (int k = -1; k <= 0; k++) {
                at(bp, lv, k, y, -lv.h - 1, Palette.GOLD);
                at(bp, lv, k, y, lv.h + 1, Palette.GOLD);
                at(bp, lv, -lv.h - 1, y, k, Palette.GOLD);
                at(bp, lv, lv.h + 1, y, k, Palette.GOLD);
            }

        Blueprint part = new Blueprint();
        int yA = lv.ledgeY - 34, yB = lv.ledgeY - 62, yC = lv.ledgeY - 92;
        int topA = presentPile(part, lv, yA, new int[]{2, 3}, new int[]{-6, -5}, seed);
        int topB = presentPile(part, lv, yB, new int[]{3, 4}, new int[]{-5, -4, 3}, seed + 1);
        int topC = presentPile(part, lv, yC, new int[]{3, 4, -4}, new int[]{-4, -3}, seed + 2);
        mergeInterior(bp, part, lv);
        pool(bp, lv, (x, z) -> Shapes.inCircle(x - 3, z + 3, 4.2), Palette.of(Material.LIGHT_BLUE_CONCRETE),
                Palette.GOLD, Palette.RED);
        ledge(bp, lv, Palette.RED, Palette.GREEN, Palette.GOLD, Palette.GOLD);
        crown(bp, lv, Palette.GOLD, Palette.RED, Palette.SEA_LANTERN, seed);
        // a giant gold bow on top of the south wall
        int top = lv.wallTop();
        for (int i = 1; i <= 4; i++)
            for (int j = 0; j <= i; j++) {
                at(bp, lv, i, top + 1 + j, lv.h + 2, Palette.GOLD);
                at(bp, lv, -i, top + 1 + j, lv.h + 2, Palette.GOLD);
            }
        at(bp, lv, 0, top + 1, lv.h + 2, Palette.GOLD);
        at(bp, lv, 0, top + 2, lv.h + 2, Palette.GOLD);
        bottomDecor(bp, lv, seed);
        lights(bp, lv);
        return List.of(
                new LayerSpec("Start Ledge", lv.ledgeY, lv.ledgeY),
                new LayerSpec("Top Present Pile", topA, yA),
                new LayerSpec("Middle Present Pile", topB, yB),
                new LayerSpec("Bottom Present Pile", topC, yC),
                new LayerSpec("Landing Pool", WATER_TOP + 2, WATER_TOP));
    }

    // =====================================================================================
    // Level 5: Santa's Chimney (hard)
    // =====================================================================================

    static List<LayerSpec> chimney(Blueprint bp, Level lv) {
        long seed = 5005;
        // bricks blackened by soot from the fire: soot streaks run up from the hearth, each wall
        // column to its own height, with a ragged edge and a few glowing embers in the black
        Pattern brick = (x, y, z) -> {
            double n = Shapes.noise2(seed, x + z, 0, 2.5);
            int sootTop = WATER_TOP + 6 + (int) (n * n * 46);
            double r = rnd(seed, x, y, z);
            if (y < sootTop - 2 || (y <= sootTop + 1 && r < 0.5)) {
                if (r < 0.03) return b(Material.MAGMA_BLOCK);
                return r < 0.55 ? b(Material.POLISHED_BLACKSTONE_BRICKS) : b(Material.BLACKSTONE);
            }
            return r < 0.97 ? Palette.BRICKS : b(Material.GRANITE);
        };
        // outside: plain brick with stone-brick bands and quoins, sooted at the top in even rows
        // (black, then 2/3, then 1/3) under a corbelled stone cap
        Pattern outer = (x, y, z) -> {
            double r = rnd(seed + 1, x, y, z);
            int below = lv.wallTop() - y;
            if (below < 2 || (below < 4 && r < 0.66) || (below < 6 && r < 0.33)) return b(Material.BLACKSTONE);
            boolean corner = Math.abs(x - lv.cx) == lv.h + 2 && Math.abs(z - lv.cz) == lv.h + 2;
            if (corner || Math.floorMod(y, 16) == 0) return b(Material.STONE_BRICKS);
            return r < 0.97 ? Palette.BRICKS : b(Material.GRANITE);
        };
        shell(bp, lv, brick, outer, Pattern.sprinkle(seed, b(Material.POLISHED_BLACKSTONE_BRICKS), b(Material.CRACKED_POLISHED_BLACKSTONE_BRICKS), 0.25));
        windows(bp, lv, b(Material.ORANGE_STAINED_GLASS), b(Material.MAGMA_BLOCK), b(Material.STONE_BRICKS), 14, 18);

        Blueprint part = new Blueprint();
        int[] ys = {lv.ledgeY - 22, lv.ledgeY - 44, lv.ledgeY - 66, lv.ledgeY - 88, lv.ledgeY - 108};
        // The route: get from the board over to x 3..4, z -4..-3 before the First Damper (the hard part,
        // ~2 blocks of steering in the first 23 blocks), then hold that 2x2 column: every route opening
        // has a different, offset shape, but all of them share it (a 1.4-block window, so an overshoot
        // of half a block is still fine). The other openings are decoys you can't line up for.
        int[][][] holes = {
                {{3, -5, 5, -3}, {-4, 2, -3, 3}, {-3, -5, -2, -4}},
                {{2, -4, 4, -2}, {-2, 4, -1, 5}, {-4, -3, -3, -2}},
                {{3, -5, 4, -3}, {-5, -5, -4, -4}, {0, 3, 1, 4}},
                {{3, -4, 5, -3}, {1, 4, 2, 5}, {-4, 0, -3, 1}},
                {{2, -4, 4, -3}, {-5, 3, -4, 4}, {-2, -5, -1, -4}}};
        List<LayerSpec> layers = new ArrayList<>();
        layers.add(new LayerSpec("Start Ledge", lv.ledgeY, lv.ledgeY));
        String[] names = {"First Damper", "Soot Shelf", "Ember Grate", "Smoke Shelf", "Last Damper"};
        for (int i = 0; i < ys.length; i++) {
            baffle(part, lv, ys[i], holes[i], seed + i);
            // lanterns on chains under the baffle corners (capped by the baffle)
            int low = ys[i] - 1;
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sz = -1; sz <= 1; sz += 2) {
                    int lx = sx * (lv.h - 2), lz = sz * (lv.h - 2);
                    if (inHoles(holes[i], lx, lz)) continue;
                    part.set(lv.cx + lx, ys[i] - 2, lv.cz + lz, Palette.CHAIN);
                    part.set(lv.cx + lx, ys[i] - 3, lv.cz + lz, Palette.HANGING_LANTERN);
                    low = Math.min(low, ys[i] - 3);
                }
            layers.add(new LayerSpec(names[i], ys[i], low));
        }
        mergeInterior(bp, part, lv);
        // the hearth: soot floor, log pile with campfires, and the cocoa pot (a rimmed water basin)
        // the cocoa pot is the brightest thing at the bottom: glowing basin, gold/froglight rim lights
        // flush with the water, a copper pot wall with shroomlight corners and marshmallows, and a ring of
        // invisible lights over it
        int pcx = 4, pcz = -3;
        pool(bp, lv, (x, z) -> Math.abs(x - pcx) <= 1 && Math.abs(z - pcz) <= 1, Palette.SHROOMLIGHT,
                Palette.OCHRE_FROGLIGHT, Palette.GOLD);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) at(bp, lv, pcx + dx, 2, pcz + dz, Palette.SHROOMLIGHT);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) continue;
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                BlockData wall = corner ? Palette.SHROOMLIGHT
                        : Math.floorMod(dx + dz, 2) == 0 ? Palette.OCHRE_FROGLIGHT : b(Material.WAXED_CUT_COPPER);
                at(bp, lv, pcx + dx, WATER_TOP + 1, pcz + dz, wall);
                if (!corner && rnd(seed, dx, 1, dz) < 0.3) at(bp, lv, pcx + dx, WATER_TOP + 2, pcz + dz, Palette.WHITE_WOOL);
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) at(bp, lv, pcx + dx, WATER_TOP + 4, pcz + dz, Palette.light(15));
            }
        for (int lx = -5; lx <= -2; lx++) {
            at(bp, lv, lx, WATER_TOP + 1, 3, Palette.CAMPFIRE);
            at(bp, lv, lx, WATER_TOP + 1, 4, Palette.axis("spruce_log", 'x'));
        }
        at(bp, lv, -5, WATER_TOP + 2, 4, Palette.axis("oak_log", 'x'));
        at(bp, lv, -3, WATER_TOP + 2, 4, Palette.axis("oak_log", 'x'));
        ledge(bp, lv, Palette.BRICKS, b(Material.POLISHED_BLACKSTONE_BRICKS), Palette.GOLD, b(Material.STONE_BRICKS));
        crown(bp, lv, b(Material.BLACKSTONE), Palette.BRICKS, b(Material.MAGMA_BLOCK), seed);
        // chimney smoke from the rim
        for (int lx : new int[]{-lv.h - 1, lv.h + 1})
            for (int lz : new int[]{-3, 3}) at(bp, lv, lx, lv.wallTop() + 1, lz, Palette.CAMPFIRE);
        chimneyCap(bp, lv);
        finishBalcony(bp, lv, seed);
        // stockings hung along the walls near the bottom (margin)
        for (int i = -lv.h + 2; i <= lv.h - 2; i += 3) {
            at(bp, lv, i, WATER_TOP + 6, lv.h, Palette.RED_WOOL);
            at(bp, lv, i, WATER_TOP + 7, lv.h, Palette.WHITE_WOOL);
        }
        bottomDecor(bp, lv, seed);
        lights(bp, lv);
        layers.add(new LayerSpec("Cocoa Pot", WATER_TOP + 2, WATER_TOP));
        return layers;
    }

    /** A corbelled stone-brick cap ring one block out round the chimney top (not over the start room's roof). */
    static void chimneyCap(Blueprint bp, Level lv) {
        int h = lv.h, top = lv.wallTop(), ring = h + 3;
        for (int lx = -ring; lx <= ring; lx++)
            for (int lz = -ring; lz <= ring; lz++) {
                if (Math.max(Math.abs(lx), Math.abs(lz)) != ring) continue;
                if (Math.abs(lx) == ring && Math.abs(lz) == ring) continue;
                if (lz < 0 && Math.abs(lx) <= Level.ROOM_HALF + 2) continue;
                Dir toWall = lz == -ring ? Dir.SOUTH : lz == ring ? Dir.NORTH : lx == -ring ? Dir.EAST : Dir.WEST;
                bp.setIfAbsent(lv.cx + lx, top - 1, lv.cz + lz, Palette.STONE_BRICKS);
                bp.setIfAbsent(lv.cx + lx, top - 2, lv.cz + lz, Palette.stairs("stone_brick_stairs", toWall, true));
            }
    }

    /**
     * The finish balcony on the south face of the chimney's crown (see {@link Level#finishSpot}):
     * a 7 x 4 spruce deck on corbels with a fence railing, lanterns on the corners, a little tree and
     * presents, a garland with bulbs along the railing. The finisher stands here under the open sky
     * while the fireworks go up over the village.
     */
    static void finishBalcony(Blueprint bp, Level lv, long seed) {
        int h = lv.h, top = lv.wallTop();
        int z0 = h + 3, z1 = h + 6;
        for (int lx = -3; lx <= 3; lx++)
            for (int lz = z0; lz <= z1; lz++) {
                at(bp, lv, lx, top, lz, Math.floorMod(lx, 2) == 0 ? Palette.SPRUCE_PLANKS : Palette.DARK_OAK_PLANKS);
                for (int k = 1; k <= 4; k++) at(bp, lv, lx, top + k, lz, Palette.AIR);
                boolean edge = Math.abs(lx) == 3 || lz == z1;
                if (edge) at(bp, lv, lx, top + 1, lz, Palette.SPRUCE_FENCE);
                // a garland with bulbs along the deck's front edge
                if (lz == z1) at(bp, lv, lx, top, lz + 1, Math.floorMod(lx, 2) == 1 ? light(seed + 3, lx, top, lz) : Palette.SPRUCE_LEAVES);
            }
        // corbels under the deck
        for (int lx = -3; lx <= 3; lx++) at(bp, lv, lx, top - 1, z1, Palette.stairs("spruce_stairs", Dir.NORTH, true));
        for (int lz = z0; lz <= z1; lz++) {
            at(bp, lv, -3, top - 1, lz, Palette.stairs("spruce_stairs", Dir.EAST, true));
            at(bp, lv, 3, top - 1, lz, Palette.stairs("spruce_stairs", Dir.WEST, true));
        }
        for (int k = 2; k <= 4; k++)
            for (int lx : new int[]{-3, 3}) at(bp, lv, lx, top - k, z0 + Math.max(0, 4 - k), Palette.SPRUCE_LOG);
        // lanterns on the front corners, a little tree and presents at the back corners
        for (int lx : new int[]{-3, 3}) {
            at(bp, lv, lx, top + 2, z1, Palette.GOLD);
            at(bp, lv, lx, top + 3, z1, Palette.LANTERN);
        }
        at(bp, lv, -2, top + 1, z0, Palette.of(Material.DECORATED_POT));
        at(bp, lv, -2, top + 2, z0, Palette.SPRUCE_LEAVES);
        at(bp, lv, -2, top + 3, z0, light(seed + 4, -2, top, z0));
        Decor.present(bp, lv.cx + 2, top + 1, lv.cz + z0, 1, 1, 1, Material.RED_CONCRETE, Material.WHITE_WOOL);
        at(bp, lv, 0, top + 4, z0, Palette.light(15));
    }

    // =====================================================================================
    // Surroundings: snowy plain, path, trees, houses
    // =====================================================================================

    static void surroundings(Blueprint bp) {
        long seed = 9009;
        int x1 = -56, x2 = 4 * DropperLevels.SPACING + 56, z1 = -72, z2 = 118;
        Decor.snowGround(bp, x1, z1, x2, z2, WATER_TOP, seed);
        // path along the front of the towers
        for (int x = x1 + 4; x <= x2 - 4; x++)
            for (int z = 20; z <= 23; z++) {
                double r = rnd(seed, x, 0, z);
                bp.set(x, WATER_TOP, z, r < 0.6 ? Palette.STONE_BRICKS : r < 0.85 ? Palette.of(Material.MOSSY_STONE_BRICKS) : Palette.COBBLESTONE);
                for (int y = WATER_TOP + 1; y <= WATER_TOP + 3; y++) bp.remove(x, y, z);
                if (r < 0.3) bp.set(x, WATER_TOP + 1, z, Palette.snowLayer(1));
            }
        for (int x = x1 + 8; x <= x2 - 8; x += 12) {
            Decor.lampPost(bp, x, WATER_TOP + 1, 19, 6, Dir.SOUTH);
            Decor.lampPost(bp, x + 6, WATER_TOP + 1, 24, 6, Dir.NORTH);
        }
        // big trees between and beside the towers
        for (int i = -1; i <= 4; i++) {
            int x = i * DropperLevels.SPACING + DropperLevels.SPACING / 2;
            int ht = i == -1 || i == 4 ? 30 : 22;
            Decor.christmasTree(bp, x, WATER_TOP + 1, -4, ht, seed + i);
            Decor.presentsAround(bp, x, WATER_TOP + 1, -4, 9, 7, seed + 20 + i);
        }
        // forest behind
        Random r = new Random(seed);
        for (int[] p : Shapes.scatter(r, x1 + 6, z1 + 6, x2 - 6, -30, 40, 13)) {
            if (towerZone(p[0], p[1], 6)) continue;
            Decor.christmasTree(bp, p[0], WATER_TOP + 1, p[1], 12 + r.nextInt(12), r.nextLong());
        }
        // village in front: gingerbread houses and cabins
        int[] hx = {-34, 6, 54, 102, 150, 198, 232};
        for (int i = 0; i < hx.length; i++) {
            if (i % 2 == 0) Decor.gingerbreadHouse(bp, hx[i], WATER_TOP + 1, 32, 9, 7, 5, Dir.NORTH, seed + 40 + i);
            else Decor.cabin(bp, hx[i], WATER_TOP + 1, 31, 9, 8, 5, Dir.NORTH, seed + 40 + i);
        }
        for (int[] p : Shapes.scatter(r, x1 + 6, 46, x2 - 6, z2 - 8, 26, 14)) {
            Decor.christmasTree(bp, p[0], WATER_TOP + 1, p[1], 10 + r.nextInt(10), r.nextLong());
        }
        Decor.snowman(bp, 24, WATER_TOP + 1, 30, 2, Dir.NORTH);
        Decor.snowman(bp, 120, WATER_TOP + 1, 30, 1, Dir.NORTH);
        Decor.snowman(bp, 168, WATER_TOP + 1, 29, 2, Dir.NORTH);
        Decor.iceSpikes(bp, 80, WATER_TOP + 1, 60, 6, 5, 9, false, seed + 3);
        Decor.iceSpikes(bp, 180, WATER_TOP + 1, 70, 6, 4, 8, false, seed + 4);
        // string lights between the lamp posts along the path
        for (int x = x1 + 8; x + 12 <= x2 - 8; x += 12) {
            Decor.stringLights(bp, new Pos(x, WATER_TOP + 6, 19), new Pos(x + 12, WATER_TOP + 6, 19), 1.5, seed + x);
        }
    }

    /** True when (x, z) is within {@code pad} blocks of a shaft or its start room. */
    static boolean towerZone(int x, int z, int pad) {
        for (Level lv : DropperLevels.LEVELS) {
            int r = lv.h + 2 + pad;
            if (Math.abs(x - lv.cx) <= r && z >= lv.cz + lv.roomBack() - 2 - pad && z <= lv.cz + r) return true;
        }
        return false;
    }
}
