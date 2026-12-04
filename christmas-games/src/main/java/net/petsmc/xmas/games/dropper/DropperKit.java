package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Pattern;
import net.petsmc.xmas.build.Shapes;
import net.petsmc.xmas.games.dropper.DropperLevels.Level;
import net.petsmc.xmas.games.dropper.DropperLevels.Stage;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.List;

/**
 * Shared architectural, terrain, and high-contrast obstacle builders for the 10 Chimney Drop maps.
 * <p>Uses clustered 2D/3D noise (never per-block random speckle), 1-thick underground shaft walls
 * for a tight block budget, and explicit connected-block states finished via {@code Connect.finish}.
 */
final class DropperKit {

    private DropperKit() {
    }

    // =====================================================================================
    // Common blocks (26.2 vanilla only; no gravity blocks, no portals)
    // =====================================================================================

    static final BlockData CALCITE = Palette.of(Material.CALCITE);
    static final BlockData TUFF = Palette.of(Material.TUFF);
    static final BlockData TUFF_BRICKS = Palette.of(Material.TUFF_BRICKS);
    static final BlockData STONE = Palette.of(Material.STONE);
    static final BlockData ANDESITE = Palette.of(Material.ANDESITE);
    static final BlockData DEEPSLATE = Palette.of(Material.DEEPSLATE);
    static final BlockData DEEPSLATE_TILES = Palette.of(Material.DEEPSLATE_TILES);
    static final BlockData DEEPSLATE_BRICKS = Palette.of(Material.DEEPSLATE_BRICKS);
    static final BlockData POLISHED_DEEPSLATE = Palette.of(Material.POLISHED_DEEPSLATE);
    static final BlockData COBBLED_DEEPSLATE = Palette.of(Material.COBBLED_DEEPSLATE);
    static final BlockData OBSIDIAN = Palette.of(Material.OBSIDIAN);
    static final BlockData CRYING_OBSIDIAN = Palette.of(Material.CRYING_OBSIDIAN);
    static final BlockData BLACKSTONE = Palette.of(Material.BLACKSTONE);
    static final BlockData POLISHED_BLACKSTONE = Palette.of(Material.POLISHED_BLACKSTONE);
    static final BlockData POLISHED_BLACKSTONE_BRICKS = Palette.of(Material.POLISHED_BLACKSTONE_BRICKS);
    static final BlockData SMOOTH_QUARTZ = Palette.of(Material.SMOOTH_QUARTZ);
    static final BlockData QUARTZ_PILLAR = Palette.axis("quartz_pillar", 'y');
    static final BlockData COPPER = Palette.of(Material.WAXED_COPPER_BLOCK);
    static final BlockData CUT_COPPER = Palette.of(Material.WAXED_CUT_COPPER);
    static final BlockData EXPOSED_COPPER = Palette.of(Material.WAXED_EXPOSED_CUT_COPPER);
    static final BlockData WEATHERED_COPPER = Palette.of(Material.WAXED_WEATHERED_CUT_COPPER);
    static final BlockData OXIDIZED_COPPER = Palette.of(Material.WAXED_OXIDIZED_CUT_COPPER);
    static final BlockData DARK_OAK_LOG = Palette.axis("dark_oak_log", 'y');
    static final BlockData STRIPPED_DARK_OAK = Palette.axis("stripped_dark_oak_log", 'y');
    static final BlockData OAK_PLANKS = Palette.of(Material.OAK_PLANKS);
    static final BlockData PALE_OAK_PLANKS = Palette.of(Material.PALE_OAK_PLANKS);
    static final BlockData PALE_OAK_LOG = Palette.axis("pale_oak_log", 'y');
    static final BlockData RED_TERRACOTTA = Palette.of(Material.RED_TERRACOTTA);
    static final BlockData GREEN_TERRACOTTA = Palette.of(Material.GREEN_TERRACOTTA);
    static final BlockData CYAN_TERRACOTTA = Palette.of(Material.CYAN_TERRACOTTA);
    static final BlockData BLUE_TERRACOTTA = Palette.of(Material.BLUE_TERRACOTTA);
    static final BlockData LIGHT_GRAY_TERRACOTTA = Palette.of(Material.LIGHT_GRAY_TERRACOTTA);
    static final BlockData GRAY_TERRACOTTA = Palette.of(Material.GRAY_TERRACOTTA);
    static final BlockData DARK_PRISMARINE = Palette.of(Material.DARK_PRISMARINE);
    static final BlockData PRISMARINE_BRICKS = Palette.of(Material.PRISMARINE_BRICKS);
    static final BlockData RED_NETHER_BRICKS = Palette.of(Material.RED_NETHER_BRICKS);
    static final BlockData MUD_BRICKS = Palette.of(Material.MUD_BRICKS);
    static final BlockData PACKED_MUD = Palette.of(Material.PACKED_MUD);
    static final BlockData HAY_BLOCK = Palette.axis("hay_block", 'y');
    static final BlockData IRON_BLOCK = Palette.of(Material.IRON_BLOCK);
    static final BlockData IRON_BARS = Palette.of(Material.IRON_BARS);
    static final BlockData MAGMA = Palette.of(Material.MAGMA_BLOCK);
    static final BlockData SOUL_LANTERN = Palette.of("soul_lantern[hanging=false]");
    static final BlockData HANGING_SOUL_LANTERN = Palette.of("soul_lantern[hanging=true]");
    static final BlockData AMETHYST = Palette.of(Material.AMETHYST_BLOCK);
    static final BlockData PURPLE_GLASS = Palette.of(Material.PURPLE_STAINED_GLASS);
    static final BlockData MAGENTA_GLASS = Palette.of(Material.MAGENTA_STAINED_GLASS);
    static final BlockData LIME_GLASS = Palette.of(Material.LIME_STAINED_GLASS);
    static final BlockData CYAN_GLASS = Palette.of(Material.CYAN_STAINED_GLASS);
    static final BlockData LIGHT_BLUE_GLASS = Palette.of(Material.LIGHT_BLUE_STAINED_GLASS);
    static final BlockData WHITE_GLASS = Palette.of(Material.WHITE_STAINED_GLASS);
    static final BlockData RED_GLASS = Palette.of(Material.RED_STAINED_GLASS);
    static final BlockData ORANGE_GLASS = Palette.of(Material.ORANGE_STAINED_GLASS);
    static final BlockData COPPER_LANTERN = Palette.first("waxed_copper_lantern[hanging=false]", "lantern[hanging=false]");
    static final BlockData HANGING_COPPER_LANTERN = Palette.first("waxed_copper_lantern[hanging=true]", "lantern[hanging=true]");
    static final BlockData END_ROD_DOWN = Palette.of("end_rod[facing=down]");

    static BlockData b(Material m) {
        return Palette.of(m);
    }

    static BlockData b(String s) {
        return Palette.of(s);
    }

    /** Smooth clustered noise in [0, 1] using 2D value noise over (x+z, y). */
    static double cluster(long seed, int x, int y, int z, double scale) {
        double a = Shapes.noise2(seed, x + z * 0.7, y * 1.15, scale);
        double b = Shapes.noise2(seed + 91, x - z * 0.7, y * 0.65, scale * 1.4);
        return (a + b) * 0.5;
    }

    /** Sets a block at stage-local (lx, y, lz). */
    static void at(Blueprint bp, Stage st, int lx, int y, int lz, BlockData d) {
        bp.set(st.cx + lx, y, st.cz + lz, d);
    }

    /** Merges scratch obstacle blueprint strictly inside the stage's interior [-h..h]. */
    static void mergeInterior(Blueprint bp, Blueprint part, Stage st) {
        part.forEach((x, y, z, d) -> {
            if (Math.abs(x - st.cx) <= st.h && Math.abs(z - st.cz) <= st.h) bp.set(x, y, z, d);
        });
    }

    // =====================================================================================
    // Shaft Shell, Speed Bands, Diving Board, Pool, Lighting
    // =====================================================================================

    /**
     * Builds a stage shaft shell:
     * <ul>
     *   <li>Foundation &amp; floor from {@code poolY - 5} to {@code poolY};</li>
     *   <li>1-block-thick inner wall ({@code ring == h + 1}) for the entire height;</li>
     *   <li>Outer facade wall ({@code ring == h + 2}) ONLY above {@code groundY - 2}, saving huge block count underground;</li>
     *   <li>Horizontal speed/depth-cue bands every {@code bandStep} blocks on the inner wall.</li>
     * </ul>
     */
    static void shaftShell(Blueprint bp, Stage st, int groundY, Pattern inner, Pattern outer,
                           Pattern floor, BlockData bandBlock, int bandStep) {
        int h = st.h;
        int top = st.wallTop();
        int outerMinY = Math.max(st.poolY - 2, groundY - 3);

        // Clear any terrain blocks inside the shaft interior
        for (int lx = -h; lx <= h; lx++) {
            for (int lz = -h; lz <= h; lz++) {
                for (int y = st.poolY + 1; y <= top + 12; y++) {
                    bp.remove(st.cx + lx, y, st.cz + lz);
                }
            }
        }

        // Floor & basin foundation
        bp.fill(st.cx - h - 1, st.poolY - 5, st.cz - h - 1, st.cx + h + 1, st.poolY - 4, st.cz + h + 1, floor);
        bp.fill(st.cx - h, st.poolY - 3, st.cz - h, st.cx + h, st.poolY, st.cz + h, floor);

        // Walls
        for (int lx = -h - 2; lx <= h + 2; lx++) {
            for (int lz = -h - 2; lz <= h + 2; lz++) {
                int ring = Math.max(Math.abs(lx), Math.abs(lz));
                if (ring <= h) continue;
                if (ring == h + 1) {
                    for (int y = st.poolY - 4; y <= top; y++) {
                        boolean isBand = bandBlock != null && bandStep > 0
                                && y > st.poolY + 4 && y < st.ledgeY - 2
                                && Math.floorMod(st.ledgeY - y, bandStep) == 0;
                        bp.set(st.cx + lx, y, st.cz + lz, isBand ? bandBlock : inner.at(st.cx + lx, y, st.cz + lz));
                    }
                } else {
                    for (int y = outerMinY; y <= top; y++) {
                        bp.set(st.cx + lx, y, st.cz + lz, outer.at(st.cx + lx, y, st.cz + lz));
                    }
                }
            }
        }
    }

    /**
     * Compact themed diving board inside the shaft top + 1-block recessed north alcove (no protruding box).
     */
    static void board(Blueprint bp, Stage st, BlockData stripeA, BlockData stripeB, BlockData tip, BlockData trim) {
        int h = st.h, y = st.ledgeY;
        // 1-block recessed start alcove in north wall (lx -1..1, lz -h-1)
        for (int lx = -2; lx <= 2; lx++) {
            for (int k = 0; k <= 4; k++) {
                boolean opening = Math.abs(lx) <= 1 && k >= 1 && k <= 3;
                BlockData d = k == 0 ? stripeA : opening ? Palette.AIR : trim;
                at(bp, st, lx, y + k, -h - 1, d);
            }
        }
        // Solid backing behind alcove so player never falls out the north wall
        for (int lx = -2; lx <= 2; lx++) {
            for (int k = 0; k <= 4; k++) {
                at(bp, st, lx, y + k, -h - 2, trim);
            }
        }
        // Diving board: lx -1..1, lz -h .. boardTip
        for (int lz = -h; lz <= st.boardTip; lz++) {
            for (int lx = -Stage.BOARD_HALF; lx <= Stage.BOARD_HALF; lx++) {
                BlockData d = lz == st.boardTip ? tip : (Math.floorMod(lz, 2) == 0 ? stripeA : stripeB);
                at(bp, st, lx, y, lz, d);
                for (int k = 1; k <= 4; k++) at(bp, st, lx, y + k, lz, Palette.AIR);
            }
        }
        // Brackets under board root (margin row only)
        for (int lx = -1; lx <= 1; lx++) {
            at(bp, st, lx, y - 1, -h, Palette.stairs("spruce_stairs", Dir.SOUTH, true));
        }
        // Flanking lanterns on margin row beside the board root
        for (int lx : new int[]{-3, 3}) {
            at(bp, st, lx, y, -h, trim);
            at(bp, st, lx, y + 1, -h, Palette.SPRUCE_FENCE);
            at(bp, st, lx, y + 2, -h, Palette.LANTERN);
        }
    }

    @FunctionalInterface
    interface CellPred {
        boolean test(int lx, int lz);
    }

    /**
     * Unmistakable landing pool with a glowing basin, flush bright froglight/sea-lantern rim,
     * and an end-rod halo visible from 100+ blocks up. Water fills {@code poolY-3 .. poolY}.
     */
    static void pool(Blueprint bp, Stage st, CellPred shape, BlockData basin, BlockData rimGlow, BlockData rimAccent, boolean finalStage) {
        int h = st.h, py = st.poolY;
        for (int lx = -h + 1; lx <= h - 1; lx++) {
            for (int lz = -h + 1; lz <= h - 1; lz++) {
                if (!shape.test(lx, lz)) continue;
                boolean glow = Math.floorMod(lx, 2) == 0 && Math.floorMod(lz, 2) == 0;
                at(bp, st, lx, py - 4, lz, glow ? Palette.SEA_LANTERN : basin);
                for (int y = py - 3; y <= py; y++) at(bp, st, lx, y, lz, Palette.WATER);
                for (int y = py + 1; y <= py + 4; y++) at(bp, st, lx, y, lz, Palette.AIR);
            }
        }
        // Glowing flush rim + upright end-rod beacons on cardinal edges (on margin/non-water rim)
        for (int lx = -h; lx <= h; lx++) {
            for (int lz = -h; lz <= h; lz++) {
                if (shape.test(lx, lz)) continue;
                boolean edge = false;
                for (int dx = -1; dx <= 1 && !edge; dx++)
                    for (int dz = -1; dz <= 1 && !edge; dz++)
                        if (Math.abs(lx + dx) < h && Math.abs(lz + dz) < h && shape.test(lx + dx, lz + dz)) edge = true;
                if (!edge) continue;
                boolean even = Math.floorMod(lx + lz, 2) == 0;
                at(bp, st, lx, py, lz, even ? rimGlow : rimAccent);
                // On the outer margin or corners of final stage, add non-blocking vertical end-rod beacons
                if (finalStage && Math.abs(lx) == h || Math.abs(lz) == h) {
                    if (Math.floorMod(lx + lz, 3) == 0) at(bp, st, lx, py + 1, lz, Palette.END_ROD_UP);
                }
            }
        }
        // Four glowing corner beacons in the margin ring pointing at the pool
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                at(bp, st, sx * h, py + 1, sz * h, rimAccent);
                at(bp, st, sx * h, py + 2, sz * h, rimGlow);
                at(bp, st, sx * h, py + 3, sz * h, Palette.END_ROD_UP);
                at(bp, st, sx * h, py + 4, sz * h, Palette.LANTERN);
            }
        }
        // Bright invisible light ring right over the pool so water gleams unmistakably from far above
        for (int lx = -h + 2; lx <= h - 2; lx += 3) {
            for (int lz = -h + 2; lz <= h - 2; lz += 3) {
                if (shape.test(lx, lz)) bp.setIfAbsent(st.cx + lx, py + 2, st.cz + lz, Palette.LIGHT);
            }
        }
    }

    /**
     * Gentle invisible fill lighting inside the shaft so obstacles always have crisp contrast
     * (skipped on roofed dark stages where only lanterns light the hazards).
     */
    static void shaftLights(Blueprint bp, Stage st, int level) {
        if (level <= 0) return;
        int h = st.h;
        BlockData l = Palette.light(level);
        for (int y = st.poolY + 6; y <= st.ledgeY + 4; y += 10) {
            for (int i = -h + 2; i <= h - 2; i += 6) {
                bp.setIfAbsent(st.cx + i, y, st.cz - h, l);
                bp.setIfAbsent(st.cx + i, y, st.cz + h, l);
                bp.setIfAbsent(st.cx - h, y, st.cz + i, l);
                bp.setIfAbsent(st.cx + h, y, st.cz + i, l);
            }
            bp.setIfAbsent(st.cx, y, st.cz, Palette.light(Math.max(8, level - 3)));
        }
    }

    /** Solid dark roof cap above a roofed dark-section stage (keeps skylight out). */
    static void darkRoofCap(Blueprint bp, Stage st, BlockData roof) {
        int h = st.h, y = st.wallTop() + 1;
        bp.fill(st.cx - h - 2, y, st.cz - h - 2, st.cx + h + 2, y, st.cz + h + 2, roof);
        // Warm glow around the diving board itself so player sees the jump-off
        bp.setIfAbsent(st.cx, st.ledgeY + 3, st.cz - h + 1, Palette.light(12));
    }

    // =====================================================================================
    // Hole & Plate Helpers (guarantee clean rims & zero uncapped blocks)
    // =====================================================================================

    /** Each hole is {x1, z1, x2, z2} inclusive in stage-local coords. */
    static boolean inHoles(int[][] holes, int lx, int lz) {
        for (int[] r : holes) {
            if (lx >= Math.min(r[0], r[2]) && lx <= Math.max(r[0], r[2])
                    && lz >= Math.min(r[1], r[3]) && lz <= Math.max(r[1], r[3])) return true;
        }
        return false;
    }

    static boolean nearHole(int[][] holes, int lx, int lz) {
        if (inHoles(holes, lx, lz)) return false;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if ((dx != 0 || dz != 0) && inHoles(holes, lx + dx, lz + dz)) return true;
        return false;
    }

    /**
     * Builds a 2-thick horizontal obstacle plate at y (top) and y-1 (underside) with high-contrast
     * continuous 1-block rims around every hole.
     */
    static void plate(Blueprint bp, Stage st, int y, int[][] holes, Pattern topPat, BlockData under,
                      BlockData rimA, BlockData rimB) {
        int h = st.h;
        for (int lx = -h; lx <= h; lx++) {
            for (int lz = -h; lz <= h; lz++) {
                if (inHoles(holes, lx, lz)) continue;
                boolean rim = nearHole(holes, lx, lz);
                BlockData top = rim
                        ? (Math.floorMod(lx + lz, 2) == 0 ? rimA : rimB)
                        : topPat.at(st.cx + lx, y, st.cz + lz);
                at(bp, st, lx, y, lz, top);
                at(bp, st, lx, y - 1, lz, under);
            }
        }
    }

    /** Builds a solid horizontal beam across the shaft (alongX: runs X at lz in [at..at+w-1], height thk). */
    static void beam(Blueprint bp, Stage st, boolean alongX, int at, int width, int yBottom, int thickness,
                     Pattern body, BlockData edge) {
        int h = st.h;
        for (int i = -h; i <= h; i++) {
            for (int w = 0; w < width; w++) {
                int lx = alongX ? i : at + w;
                int lz = alongX ? at + w : i;
                for (int dy = 0; dy < thickness; dy++) {
                    boolean isRim = dy == thickness - 1 && (w == 0 || w == width - 1) && edge != null;
                    at(bp, st, lx, yBottom + dy, lz, isRim ? edge : body.at(st.cx + lx, yBottom + dy, st.cz + lz));
                }
            }
        }
    }

    /** Builds a concentric horizontal ring obstacle with radial spokes/gaps (for Frosted Pines etc.). */
    static void ringLayer(Blueprint bp, Stage st, int y, double rOuter, double rInner, int gapCount,
                          double gapPhase, double gapHalfAngle, Pattern body, BlockData rim) {
        int h = st.h;
        for (int lx = -h + 1; lx <= h - 1; lx++) {
            for (int lz = -h + 1; lz <= h - 1; lz++) {
                double d = Math.hypot(lx, lz);
                if (d > rOuter || d < rInner) continue;
                double a = Math.atan2(lz, lx);
                boolean inGap = false;
                for (int g = 0; g < gapCount; g++) {
                    double ga = gapPhase + g * (2 * Math.PI / gapCount);
                    double diff = Math.atan2(Math.sin(a - ga), Math.cos(a - ga));
                    if (Math.abs(diff) < gapHalfAngle) { inGap = true; break; }
                }
                if (inGap) continue;
                boolean edge = d > rOuter - 1.1 || d < rInner + 1.1;
                at(bp, st, lx, y, lz, edge && rim != null ? rim : body.at(st.cx + lx, y, st.cz + lz));
                at(bp, st, lx, y - 1, lz, body.at(st.cx + lx, y - 1, st.cz + lz));
            }
        }
    }

    /** Floating disc/island with tapered underside (always capped from top so zero stray blocks). */
    static void floatingIsland(Blueprint bp, int cx, int topY, int cz, double r, int depth,
                               Pattern topPat, Pattern underPat, BlockData rim) {
        int ir = (int) Math.ceil(r) + 1;
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > r) continue;
                boolean edge = d > r - 1.05;
                bp.set(cx + dx, topY, cz + dz, edge && rim != null ? rim : topPat.at(cx + dx, topY, cz + dz));
                int colDepth = Math.max(1, (int) Math.round(depth * Math.pow(1.0 - d / (r + 0.6), 0.75)));
                for (int k = 1; k <= colDepth; k++) {
                    bp.set(cx + dx, topY - k, cz + dz, underPat.at(cx + dx, topY - k, cz + dz));
                }
            }
        }
    }

    // =====================================================================================
    // Architectural Exterior Helpers (distinct silhouettes, custom trees, valley & mountains)
    // =====================================================================================

    /**
     * Custom organic snow-draped pine tree: tapering/slightly leaning trunk, irregular layered
     * drooping boughs, warm lanterns tucked into branches (no random single-cube concrete clutter).
     */
    static void organicPine(Blueprint bp, int x, int y, int z, int height, long seed) {
        int h = Math.max(9, height);
        double leanX = (Shapes.rand01(seed, x, 1, z) - 0.5) * 1.4;
        double leanZ = (Shapes.rand01(seed, x, 2, z) - 0.5) * 1.4;
        int leafStart = y + Math.max(2, h / 5);
        int top = y + h;

        // Trunk with root flare
        for (int dy = 0; dy <= h - 2; dy++) {
            double t = dy / (double) h;
            int tx = x + (int) Math.round(leanX * t);
            int tz = z + (int) Math.round(leanZ * t);
            bp.set(tx, y + dy, tz, Palette.SPRUCE_LOG);
            if (h >= 18 && dy < h / 3) {
                for (Dir d : Dir.values()) bp.set(tx + d.dx, y + dy, tz + d.dz, Palette.SPRUCE_WOOD);
            }
        }
        if (h >= 14) {
            for (Dir d : Dir.values()) {
                bp.set(x + d.dx, y, z + d.dz, Palette.SPRUCE_WOOD);
                if (h >= 20) bp.set(x + d.dx * 2, y, z + d.dz * 2, Palette.stairs("spruce_stairs", d.opposite(), false));
            }
        }

        // Layered organic boughs
        double maxR = Math.max(2.6, h * 0.30);
        int tiers = Math.max(3, h / 4);
        for (int yy = leafStart; yy <= top; yy++) {
            double t = (yy - leafStart) / (double) Math.max(1, top - leafStart);
            int cx = x + (int) Math.round(leanX * ((yy - y) / (double) h));
            int cz = z + (int) Math.round(leanZ * ((yy - y) / (double) h));
            double tierWave = 0.65 + 0.35 * (1.0 - ((t * tiers) % 1.0));
            double rr = t > 0.94 ? 0.4 : maxR * Math.pow(1.0 - t, 0.85) * tierWave + 0.6;
            int ir = (int) Math.ceil(rr) + 1;
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    double dist = Math.hypot(dx, dz);
                    double ang = Math.atan2(dz, dx);
                    double lobe = Math.cos(ang * 5 + seed * 0.3 + yy * 0.4) * 0.45;
                    if (dist <= rr + lobe) {
                        if (dx == 0 && dz == 0 && yy < top - 1) continue;
                        BlockData leaf = cluster(seed + 7, cx + dx, yy, cz + dz, 3.5) < 0.32
                                ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES;
                        bp.set(cx + dx, yy, cz + dz, leaf);
                        if (!bp.solid(cx + dx, yy + 1, cz + dz) && dist > rr * 0.42
                                && Shapes.noise2(seed + 19, cx + dx, cz + dz, 3.0) > 0.44) {
                            bp.set(cx + dx, yy + 1, cz + dz, Palette.snowLayer(dist > rr * 0.72 ? 1 : 2));
                        }
                    }
                }
            }
        }
        // Subtle warm hanging lanterns at mid-tier tips (3-4 per tall tree)
        if (h >= 15) {
            int ly = leafStart + (top - leafStart) / 3;
            int lr = (int) Math.round(maxR * 0.72);
            for (Dir d : Dir.values()) {
                int lx = x + d.dx * lr, lz = z + d.dz * lr;
                if (bp.solid(lx, ly + 1, lz) && !bp.solid(lx, ly, lz)) {
                    bp.set(lx, ly, lz, Palette.HANGING_LANTERN);
                }
            }
        }
    }

    /**
     * Composed snowy valley, sculpted rolling hills, foreground frozen lake with pier &amp; lanterns,
     * winding stone paths connecting all 10 maps, and a dramatic alpine mountain backdrop.
     * Kept to a 2-3-block shell for a tight block budget.
     */
    static void valleyAndMountains(Blueprint bp) {
        int minX = -196, maxX = 196, minZ = -152, maxZ = 94;

        // 1. Sculpted terrain heightmap + 2-3 block shell
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                // Skip inside the frozen lake water surface first (handled below)
                double h = terrainHeight(x, z);
                int topY = (int) Math.round(h);

                // Frozen lake basin (foreground x -60..60, z 34..74)
                double lakeNorm = Math.pow((x) / 58.0, 2) + Math.pow((z - 54.0) / 21.0, 2);
                double lakeWave = (Shapes.noise2(411, x, z, 14.0) - 0.5) * 0.25;
                if (lakeNorm + lakeWave < 1.0) {
                    int lakeY = 8;
                    double edge = lakeNorm + lakeWave;
                    double iceNoise = Shapes.noise2(412, x, z, 7.0);
                    BlockData surf = edge > 0.88 ? Palette.SNOW_BLOCK
                            : iceNoise < 0.22 ? Palette.BLUE_ICE
                            : iceNoise < 0.72 ? Palette.PACKED_ICE : Palette.ICE;
                    bp.set(x, lakeY, z, surf);
                    bp.set(x, lakeY - 1, z, edge > 0.80 ? TUFF : Palette.PACKED_ICE);
                    if (edge > 0.88) bp.set(x, lakeY + 1, z, Palette.snowLayer(2));
                    continue;
                }

                // Compute slope for rock strata vs snow cap
                double hx = terrainHeight(x + 2, z) - h;
                double hz = terrainHeight(x, z + 2) - h;
                double slope = Math.hypot(hx, hz) * 0.5;
                double n = Shapes.noise2(303, x, z, 9.0);

                // Winding village path between Row 1 and Row 2 and along the lakefront
                boolean onPath = isPath(x, z);

                BlockData topBlk, subBlk;
                if (onPath) {
                    topBlk = n < 0.35 ? Palette.STONE_BRICKS : n < 0.72 ? ANDESITE : Palette.COBBLESTONE;
                    subBlk = TUFF;
                } else if (slope > 1.25) {
                    // Steep alpine cliff face: real rock strata (snow -> calcite -> stone/andesite -> tuff/deepslate)
                    if (topY > 95) { topBlk = n < 0.55 ? Palette.SNOW_BLOCK : CALCITE; subBlk = STONE; }
                    else if (topY > 60) { topBlk = n < 0.45 ? STONE : ANDESITE; subBlk = TUFF; }
                    else { topBlk = n < 0.45 ? TUFF : DEEPSLATE; subBlk = DEEPSLATE; }
                } else if (slope > 0.75) {
                    topBlk = n < 0.5 ? Palette.SNOW_BLOCK : CALCITE;
                    subBlk = ANDESITE;
                } else {
                    topBlk = Palette.SNOW_BLOCK;
                    subBlk = n < 0.4 ? CALCITE : STONE;
                }

                // Vertical shell thickness covers steep mountain jumps without gaps
                int drop = Math.max(2, Math.min(8, (int) Math.ceil(slope * 2.2) + 1));
                bp.set(x, topY, z, topBlk);
                for (int k = 1; k <= drop; k++) {
                    bp.set(x, topY - k, z, k == 1 ? subBlk : (topY - k > 45 ? STONE : TUFF));
                }
                if (!onPath && slope < 0.65 && topBlk == Palette.SNOW_BLOCK) {
                    int layers = 1 + (int) (Shapes.noise2(309, x, z, 11.0) * 3.2);
                    bp.set(x, topY + 1, z, Palette.snowLayer(layers));
                }
            }
        }

        // 2. Wooden viewing pier + warm lanterns jutting into the frozen lake from the south bank
        for (int z = 67; z <= 79; z++) {
            for (int x = -2; x <= 2; x++) {
                bp.set(x, 9, z, Math.abs(x) == 2 ? Palette.STRIPPED_SPRUCE_LOG : Palette.SPRUCE_PLANKS);
                if (Math.abs(x) == 2 && (z == 67 || z == 73 || z == 79)) {
                    for (int y = 7; y <= 11; y++) bp.set(x, y, z, y <= 9 ? Palette.SPRUCE_LOG : Palette.SPRUCE_FENCE);
                    bp.set(x, 12, z, Palette.LANTERN);
                }
            }
        }

        // 3. Warm lantern posts along the main valley path
        for (int x = -152; x <= 152; x += 22) {
            int z1 = (int) Math.round(30 + Math.sin(x * 0.025) * 4);
            int y1 = (int) Math.round(terrainHeight(x, z1));
            pathLamp(bp, x, y1 + 1, z1);
            int z2 = (int) Math.round(-44 + Math.cos(x * 0.022) * 5);
            int y2 = (int) Math.round(terrainHeight(x, z2));
            pathLamp(bp, x, y2 + 1, z2);
        }

        // 4. Custom organic spruce forest framing the valley and between buildings
        for (int x = -188; x <= 188; x += 13) {
            for (int z = -126; z <= 86; z += 13) {
                int jx = x + (int) Math.round((Shapes.rand01(701, x, 0, z) - 0.5) * 8);
                int jz = z + (int) Math.round((Shapes.rand01(702, x, 0, z) - 0.5) * 8);
                if (nearAnyMap(jx, jz, 33)) continue;
                if (isPath(jx, jz)) continue;
                double lakeNorm = Math.pow(jx / 63.0, 2) + Math.pow((jz - 54.0) / 26.0, 2);
                if (lakeNorm < 1.0) continue;
                double h = terrainHeight(jx, jz);
                if (h > 58) continue;
                if (Shapes.rand01(703, jx, 0, jz) > 0.52) continue;
                int treeH = 11 + (int) (Shapes.rand01(704, jx, 0, jz) * 14);
                organicPine(bp, jx, (int) Math.round(h) + 1, jz, treeH, Shapes.hash(705, jx, 0, jz));
            }
        }
    }

    /** Clean wrought-timber lantern post (no gaudy candy concrete). */
    private static void pathLamp(Blueprint bp, int x, int y, int z) {
        bp.set(x, y, z, Palette.of(Material.COBBLESTONE_WALL));
        bp.set(x, y + 1, z, Palette.SPRUCE_FENCE);
        bp.set(x, y + 2, z, Palette.SPRUCE_FENCE);
        bp.set(x, y + 3, z, Palette.SPRUCE_FENCE);
        bp.set(x, y + 4, z, Palette.SPRUCE_FENCE);
        bp.set(x + 1, y + 4, z, Palette.SPRUCE_FENCE);
        bp.set(x + 1, y + 3, z, Palette.HANGING_LANTERN);
    }

    private static boolean nearAnyMap(int x, int z, double rad) {
        for (Level lv : DropperLevels.LEVELS) {
            if (Math.abs(x - lv.mx) <= rad && Math.abs(z - lv.mz) <= rad) return true;
        }
        return false;
    }

    private static boolean isPath(int x, int z) {
        // Front promenade between Row 1 and lake
        double p1 = 30.0 + Math.sin(x * 0.025) * 4.0;
        if (Math.abs(x) <= 160 && Math.abs(z - p1) <= 2.3) return true;
        // Mid terrace path between Row 1 and Row 2
        double p2 = -44.0 + Math.cos(x * 0.022) * 5.0;
        if (Math.abs(x) <= 160 && Math.abs(z - p2) <= 2.3) return true;
        // Cross paths between columns
        for (int cx : new int[]{-108, -36, 36, 108}) {
            if (z >= -44 && z <= 32 && Math.abs(x - cx) <= 2.0) return true;
        }
        return false;
    }

    /** Smooth rolling terrain height + terraced back row + dramatic northern/flank alpine ridge. */
    static double terrainHeight(double x, double z) {
        // Base gentle valley slope rising northward from y=10 (Row 1) to y=22 (Row 2)
        double base = 10.5 + clamp((10.0 - z) / 96.0, 0.0, 1.0) * 11.5;
        // Soft rolling hills
        double hills = (Shapes.noise2(201, x, z, 38.0) - 0.5) * 6.5
                + (Shapes.noise2(202, x, z, 16.0) - 0.5) * 2.2;

        // Flatten gently near each map's building pad so footprints sit cleanly on ground
        double padWeight = 0.0;
        double padTarget = base;
        for (Level lv : DropperLevels.LEVELS) {
            double d = Math.max(Math.abs(x - lv.mx), Math.abs(z - lv.mz));
            if (d < 36.0) {
                double w = clamp((36.0 - d) / 14.0, 0.0, 1.0);
                w = w * w * (3 - 2 * w);
                if (w > padWeight) {
                    padWeight = w;
                    padTarget = lv.groundY;
                }
            }
        }
        double h = (base + hills) * (1.0 - padWeight) + padTarget * padWeight;

        // Northern alpine mountain backdrop (z < -112)
        if (z < -112) {
            double mt = clamp((-112.0 - z) / 36.0, 0.0, 1.0);
            double ridge = Math.pow(mt, 1.35) * (62.0 + 48.0 * Shapes.noise2(210, x, z * 0.4, 34.0)
                    + 18.0 * Shapes.noise2(211, x, z, 13.0));
            // Three hero peaks framing the skyline
            double peaks = 28.0 * Math.exp(-Math.pow((x + 110) / 42.0, 2))
                    + 36.0 * Math.exp(-Math.pow((x - 5) / 46.0, 2))
                    + 30.0 * Math.exp(-Math.pow((x - 120) / 40.0, 2));
            h += ridge + peaks * mt * mt;
        }
        // Subtle flanking ridges on far east/west edges (|x| > 168)
        double ax = Math.abs(x);
        if (ax > 168 && z < 45) {
            double ft = clamp((ax - 168.0) / 28.0, 0.0, 1.0);
            double fadeSouth = clamp((45.0 - z) / 60.0, 0.0, 1.0);
            h += ft * ft * fadeSouth * (32.0 + 26.0 * Shapes.noise2(215, x, z, 22.0));
        }
        // Gentle dip toward lake edge
        double lakeD = Math.hypot(x / 68.0, (z - 54.0) / 27.0);
        if (lakeD < 1.35) {
            double lw = clamp((1.35 - lakeD) / 0.35, 0.0, 1.0);
            h = h * (1.0 - lw) + 9.0 * lw;
        }
        return h;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // =====================================================================================
    // Generic Pitched Roof / Dome / Spire Exterior Silhouette Helpers
    // =====================================================================================

    /** Stepped conical spruce/stone spire or dome atop a stage's outer rim. */
    static void domeCap(Blueprint bp, Stage st, int startY, int height, Pattern shell, BlockData finial) {
        int r0 = st.h + 2;
        for (int dy = 0; dy <= height; dy++) {
            double t = dy / (double) Math.max(1, height);
            double r = r0 * Math.sqrt(Math.max(0.0, 1.0 - t * t));
            if (r < 1.0) break;
            Shapes.ring(bp, st.cx, startY + dy, st.cz, r, Math.max(0, r - 1.3), shell);
        }
        if (finial != null) {
            for (int k = 0; k < 5; k++) bp.set(st.cx, startY + height + k, st.cz, k == 4 ? Palette.END_ROD_UP : finial);
        }
    }

    /** Tall pointed corner buttresses around a stage's above-ground exterior (gives crisp Gothic/alpine silhouette). */
    static void cornerButtresses(Blueprint bp, Stage st, int minY, int maxY, BlockData main, BlockData cap) {
        int r = st.h + 3;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int bx = st.cx + sx * r, bz = st.cz + sz * r;
                for (int y = minY; y <= maxY; y++) {
                    bp.set(bx, y, bz, main);
                    if (y < minY + (maxY - minY) / 2) {
                        bp.set(bx - sx, y, bz, main);
                        bp.set(bx, y, bz - sz, main);
                    }
                }
                bp.set(bx, maxY + 1, bz, cap);
                bp.set(bx, maxY + 2, bz, Palette.LANTERN);
            }
        }
    }
}
