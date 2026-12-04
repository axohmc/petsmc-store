package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Decor;
import net.petsmc.xmas.build.Dir;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Pattern;
import net.petsmc.xmas.build.Shapes;
import net.petsmc.xmas.games.dropper.DropperFairness.LayerSpec;
import net.petsmc.xmas.games.dropper.DropperFairness.OpeningSpec;
import net.petsmc.xmas.games.dropper.DropperLevels.Level;
import net.petsmc.xmas.games.dropper.DropperLevels.Stage;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.List;

import static net.petsmc.xmas.games.dropper.DropperKit.*;

/**
 * Hard Chimney Drop maps (9-10): Northern Lights Abyss and Santa's Last Chimney (with the Finish Balcony).
 * Uses {@link OpeningSpec#OPEN_1X1} and diagonal threading with at least 2 valid safe lines per stage.
 */
final class DropperHardMaps {

    private DropperHardMaps() {
    }

    // =====================================================================================
    // Map 9: Northern Lights Abyss (hard) — Night sky, aurora ribbons, floating islands, moon, 1x1 threading
    // STRICT BLUE RULE: zero blue ice or aurora colours in the last 65 blocks above each pool!
    // =====================================================================================

    static List<List<LayerSpec>> aurora(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        BlockData[] auroraBands = {LIME_GLASS, CYAN_GLASS, PURPLE_GLASS, MAGENTA_GLASS};

        for (int si = 0; si < lv.stageCount(); si++) {
            final int stageIdx = si;
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            int blueCutoff = st.poolY + 65;

            Pattern innerNight = (x, y, z) -> {
                double c = cluster(901, x, y, z, 6.0);
                if (y <= blueCutoff) {
                    // Strictly dark neutral stone/obsidian near the pool so water stands out unmistakably
                    return c < 0.35 ? OBSIDIAN : c < 0.72 ? POLISHED_DEEPSLATE : DEEPSLATE_TILES;
                }
                // Sweeping diagonal aurora ribbons on the calm dark night walls
                double wave = Math.sin((x + z) * 0.18 + y * 0.08 + stageIdx * 1.4);
                if (wave > 0.78) {
                    int idx = Math.floorMod((int) Math.floor((y + x * 0.5) / 8.0), auroraBands.length);
                    return auroraBands[idx];
                }
                return c < 0.3 ? OBSIDIAN : c < 0.7 ? POLISHED_BLACKSTONE : DEEPSLATE_TILES;
            };
            Pattern outerSpire = (x, y, z) -> {
                double wave = Math.sin((x - z) * 0.16 + y * 0.09);
                if (wave > 0.80 && y > lv.groundY + 12) {
                    return Math.floorMod(y / 10, 2) == 0 ? Palette.VERDANT_FROGLIGHT : Palette.PEARLESCENT_FROGLIGHT;
                }
                double c = cluster(902, x, y, z, 5.5);
                return c < 0.35 ? POLISHED_BLACKSTONE_BRICKS : c < 0.75 ? DEEPSLATE_BRICKS : OBSIDIAN;
            };
            shaftShell(bp, st, lv.groundY, innerNight, outerSpire, Pattern.of(POLISHED_DEEPSLATE), POLISHED_BLACKSTONE_BRICKS, 16);
            buildAuroraExterior(bp, st, lv.groundY, si);
            board(bp, st, POLISHED_BLACKSTONE, Palette.PEARLESCENT_FROGLIGHT, Palette.VERDANT_FROGLIGHT, OBSIDIAN);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_1X1));

            // Glowing Crescent Moon floating high in Stage 2's night sky
            if (si == 1) {
                int my = st.wallTop() + 14;
                for (int dx = -5; dx <= 5; dx++) {
                    for (int dy = -5; dy <= 5; dy++) {
                        double d1 = Math.hypot(dx, dy);
                        double d2 = Math.hypot(dx - 2.3, dy - 1.2);
                        if (d1 <= 5.0 && d2 > 3.8) {
                            bp.set(st.cx + dx, my + dy, st.cz + st.h + 2,
                                    d1 > 4.2 ? Palette.OCHRE_FROGLIGHT : Palette.SNOW_BLOCK);
                        }
                    }
                }
            }

            // 4 dramatic layers spaced 50-60 blocks apart so 1x1 diagonal threading has clean steering headroom
            int y1 = st.ledgeY - 26;
            int y2 = st.ledgeY - 76;
            int y3 = st.ledgeY - 132;
            int y4 = Math.min(blueCutoff - 6, st.ledgeY - 192);

            // Layer 1: Floating sky ice islands (well above blueCutoff!)
            floatingIsland(part, st.cx, y1, st.cz - 2, 3.2, 5,
                    Pattern.of(Palette.SNOW_BLOCK), Pattern.of(y1 > blueCutoff + 8 ? Palette.PACKED_ICE : DEEPSLATE),
                    Palette.PEARLESCENT_FROGLIGHT);
            floatingIsland(part, st.cx - 5, y1, st.cz + 3, 2.2, 4,
                    Pattern.of(Palette.SNOW_BLOCK), Pattern.of(y1 > blueCutoff + 8 ? Palette.BLUE_ICE : DEEPSLATE),
                    Palette.VERDANT_FROGLIGHT);
            floatingIsland(part, st.cx + 5, y1, st.cz + 3, 2.2, 4,
                    Pattern.of(Palette.SNOW_BLOCK), Pattern.of(y1 > blueCutoff + 8 ? Palette.BLUE_ICE : DEEPSLATE),
                    Palette.VERDANT_FROGLIGHT);
            layers.add(new LayerSpec("Floating Sky Islands", y1, y1 - 5, OpeningSpec.OPEN_2X2));

            // Layers 2-4: Diagonal threading 1x1 needle plates (2 parallel routes shifting 1 block per layer!)
            int[][][] threadHoles = switch (si) {
                case 0 -> new int[][][]{
                        {{-4, -3, -3, -2}, {3, -3, 4, -2}, {0, 3, 1, 4}},
                        {{-3, -2, -3, -2}, {3, -2, 3, -2}},
                        {{-3, -1, -3, -1}, {3, -1, 3, -1}}
                };
                case 1 -> new int[][][]{
                        {{-3, -3, -3, -2}, {3, -3, 3, -2}},
                        {{-3, -1, -3, -1}, {3, -1, 3, -1}},
                        {{-2, -1, -2, -1}, {2, -1, 2, -1}}
                };
                default -> new int[][][]{
                        {{-3, -3, -3, -3}, {3, -3, 3, -3}},
                        {{-3, -2, -3, -2}, {3, -2, 3, -2}},
                        {{-2, -2, -2, -2}, {2, -2, 2, -2}}
                };
            };

            int[] plateYs = {y2, y3, y4};
            for (int pi = 0; pi < plateYs.length; pi++) {
                int py = plateYs[pi];
                if (py <= st.poolY + 18) break;
                boolean nearPool = py <= blueCutoff;
                // Strictly neutral dark obsidian + warm gold/ochre rim below blueCutoff (ZERO aurora colours near pool!)
                BlockData rimA = nearPool ? Palette.OCHRE_FROGLIGHT : Palette.VERDANT_FROGLIGHT;
                BlockData rimB = nearPool ? Palette.SNOW_BLOCK : Palette.PEARLESCENT_FROGLIGHT;
                Pattern body = nearPool
                        ? Pattern.sprinkle(930 + pi, POLISHED_DEEPSLATE, DEEPSLATE_BRICKS, 0.35)
                        : Pattern.sprinkle(930 + pi, POLISHED_BLACKSTONE, AMETHYST, 0.18);
                plate(part, st, py, threadHoles[pi], body, OBSIDIAN, rimA, rimB);
                layers.add(new LayerSpec("Abyss Thread " + (pi + 1) + " (1x1)", py, py - 1, OpeningSpec.OPEN_1X1));
            }

            mergeInterior(bp, part, st);
            pool(bp, st, (x, z) -> Shapes.inCircle(x, z, 4.8), b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.OCHRE_FROGLIGHT, Palette.GOLD, fin);
            shaftLights(bp, st, 11);
            layers.add(new LayerSpec("Abyss Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    /** Tall dark obsidian & aurora-glass crystal needles rising above each Aurora stage. */
    private static void buildAuroraExterior(Blueprint bp, Stage st, int groundY, int si) {
        int top = st.wallTop(), r = st.h + 2;
        cornerButtresses(bp, st, groundY, top + 12 + si * 3, POLISHED_BLACKSTONE_BRICKS, Palette.PEARLESCENT_FROGLIGHT);
        // Crystal fins on the 4 corners tapering skyward
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                for (int dy = 1; dy <= 16 + si * 2; dy++) {
                    BlockData blk = dy > 12 ? Palette.END_ROD_UP
                            : dy % 3 == 0 ? Palette.VERDANT_FROGLIGHT : OBSIDIAN;
                    bp.set(st.cx + sx * r, top + dy, st.cz + sz * r, blk);
                }
            }
        }
    }

    // =====================================================================================
    // Map 10: Santa's Last Chimney (hard — FINALE!)
    // 4 stages (840 blocks total): Rooftop -> Sooty Flues -> Ember Dampers -> The Hearth + Finish Balcony!
    // =====================================================================================

    static List<List<LayerSpec>> chimney(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        Pattern innerBrick = (x, y, z) -> {
            double c = cluster(1001, x, y, z, 5.0);
            if (c < 0.22) return BLACKSTONE;
            if (c < 0.34) return RED_TERRACOTTA;
            return Palette.BRICKS;
        };
        Pattern outerManor = (x, y, z) -> {
            if (Math.floorMod(y, 16) == 0) return Palette.STONE_BRICKS;
            double c = cluster(1002, x, y, z, 5.0);
            return c < 0.25 ? RED_TERRACOTTA : c < 0.82 ? Palette.BRICKS : RED_NETHER_BRICKS;
        };
        Pattern damperTop = (x, y, z) -> cluster(1003, x, y, z, 4.0) < 0.35 ? ANDESITE : Palette.STONE_BRICKS;

        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            shaftShell(bp, st, lv.groundY, innerBrick, outerManor, Pattern.of(POLISHED_BLACKSTONE_BRICKS),
                    POLISHED_BLACKSTONE_BRICKS, 14);
            buildChimneyExterior(bp, st, lv.groundY, si, fin);
            board(bp, st, Palette.STONE_BRICKS, POLISHED_BLACKSTONE_BRICKS, MAGMA, Palette.BRICKS);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_1X1));

            if (si == 0) {
                // Stage 1 (Rooftop Flue, fall 180): Snow-trimmed roof beams + iron ember grate + soot dampers
                int y1 = st.ledgeY - 26;
                beam(part, st, true, -1, 3, y1 - 1, 2, Pattern.of(Palette.DARK_OAK_PLANKS), Palette.SNOW_BLOCK);
                layers.add(new LayerSpec("Snowy Roof Rafters", y1, y1 - 1, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 68;
                int[][] h1 = {{-4, -3, -3, -2}, {3, -3, 4, -2}};
                plate(part, st, y2, h1, Pattern.of(IRON_BARS), POLISHED_BLACKSTONE, MAGMA, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Iron Flue Grate", y2, y2 - 1, OpeningSpec.OPEN_2X2));

                int y3 = st.ledgeY - 114;
                int[][] h2 = {{-3, -2, -2, -1}, {2, -2, 3, -1}};
                plate(part, st, y3, h2, damperTop, BLACKSTONE, MAGMA, POLISHED_BLACKSTONE_BRICKS);
                layers.add(new LayerSpec("Upper Soot Damper", y3, y3 - 1, OpeningSpec.OPEN_2X2));

                int y4 = st.ledgeY - 152;
                int[][] h3 = {{-2, -1, -2, -1}, {2, -1, 2, -1}};
                plate(part, st, y4, h3, damperTop, BLACKSTONE, MAGMA, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Tight Flue Collar (1x1)", y4, y4 - 1, OpeningSpec.OPEN_1X1));
            } else if (si == 1) {
                // Stage 2 (Sooty Brick Flues, fall 200): Cross-flue baffles + ember grates + 1x1 offset needles
                int y1 = st.ledgeY - 26;
                int[][] h1 = {{-4, -3, -3, -2}, {3, -3, 4, -2}};
                plate(part, st, y1, h1, damperTop, BLACKSTONE, MAGMA, POLISHED_BLACKSTONE_BRICKS);
                layers.add(new LayerSpec("Soot Baffle I", y1, y1 - 1, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 72;
                beam(part, st, false, -1, 3, y2 - 1, 2, Pattern.of(POLISHED_BLACKSTONE_BRICKS), MAGMA);
                beam(part, st, true, 3, 2, y2 - 1, 2, Pattern.of(POLISHED_BLACKSTONE_BRICKS), MAGMA);
                layers.add(new LayerSpec("Cross-Flue Grates", y2, y2 - 1, OpeningSpec.OPEN_2X2));

                int y3 = st.ledgeY - 120;
                int[][] h2 = {{-3, -2, -3, -2}, {3, -2, 3, -2}};
                plate(part, st, y3, h2, damperTop, BLACKSTONE, MAGMA, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Ember Damper I (1x1)", y3, y3 - 1, OpeningSpec.OPEN_1X1));

                int y4 = st.ledgeY - 166;
                int[][] h3 = {{-2, -1, -2, -1}, {2, -1, 2, -1}};
                plate(part, st, y4, h3, damperTop, BLACKSTONE, MAGMA, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Ember Damper II (1x1)", y4, y4 - 1, OpeningSpec.OPEN_1X1));
            } else if (si == 2) {
                // Stage 3 (Iron Dampers, fall 220): Everything combined — iron grates, crossbars, 1x1 diagonal offset
                int y1 = st.ledgeY - 26;
                int[][] h1 = {{-4, -3, -3, -3}, {3, -3, 4, -3}};
                plate(part, st, y1, h1, Pattern.of(IRON_BLOCK), POLISHED_BLACKSTONE, MAGMA, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Cast-Iron Slit Grate", y1, y1 - 1, OpeningSpec.OPEN_1X2));

                int y2 = st.ledgeY - 74;
                int[][] h2 = {{-3, -2, -3, -2}, {3, -2, 3, -2}};
                plate(part, st, y2, h2, damperTop, BLACKSTONE, MAGMA, POLISHED_BLACKSTONE_BRICKS);
                layers.add(new LayerSpec("Iron Damper I (1x1)", y2, y2 - 1, OpeningSpec.OPEN_1X1));

                int y3 = st.ledgeY - 124;
                floatingIsland(part, st.cx, y3, st.cz - 1, 2.0, 3, Pattern.of(MAGMA), Pattern.of(BLACKSTONE), Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Glowing Ember Core", y3, y3 - 3, OpeningSpec.OPEN_2X2));

                int y4 = st.ledgeY - 174;
                int[][] h4 = {{-3, -1, -3, -1}, {3, -1, 3, -1}};
                plate(part, st, y4, h4, damperTop, BLACKSTONE, MAGMA, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Iron Damper II (1x1)", y4, y4 - 1, OpeningSpec.OPEN_1X1));
            } else {
                // Stage 4 (The Hearth Finale, fall 240): Grand gauntlet into the glowing Cocoa-Pot Pool by the Fireplace Mantel!
                int y1 = st.ledgeY - 26;
                int[][] h1 = {{-4, -3, -3, -2}, {3, -3, 4, -2}};
                plate(part, st, y1, h1, damperTop, BLACKSTONE, MAGMA, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Crown Damper", y1, y1 - 1, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 76;
                int[][] h2 = {{-3, -2, -3, -2}, {3, -2, 3, -2}};
                plate(part, st, y2, h2, Pattern.of(POLISHED_BLACKSTONE_BRICKS), BLACKSTONE, MAGMA, Palette.SHROOMLIGHT);
                layers.add(new LayerSpec("Ember Grate I (1x1)", y2, y2 - 1, OpeningSpec.OPEN_1X1));

                int y3 = st.ledgeY - 128;
                int[][] h3 = {{-2, -1, -2, -1}, {2, -1, 2, -1}};
                plate(part, st, y3, h3, damperTop, BLACKSTONE, MAGMA, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Ember Grate II (1x1)", y3, y3 - 1, OpeningSpec.OPEN_1X1));

                int y4 = st.ledgeY - 182;
                int[][] h4 = {{-2, 0, -2, 0}, {2, 0, 2, 0}};
                plate(part, st, y4, h4, damperTop, BLACKSTONE, MAGMA, Palette.SHROOMLIGHT);
                layers.add(new LayerSpec("Hearth Throat (1x1)", y4, y4 - 1, OpeningSpec.OPEN_1X1));

                // Giant Fireplace Mantel with Festive Stockings along the south margin wall right above the hearth!
                int mantelY = st.poolY + 10;
                for (int lx = -6; lx <= 6; lx++) {
                    at(bp, st, lx, mantelY, st.h, Palette.SPRUCE_PLANKS);
                    at(bp, st, lx, mantelY + 1, st.h, Palette.of("spruce_slab[type=bottom]"));
                }
                // Three colourful wool stockings hung from the mantel (strictly on the margin row lz = h)
                BlockData[] sockCol = {Palette.RED_WOOL, b(Material.LIME_WOOL), Palette.RED_WOOL};
                int[] sockX = {-4, 0, 4};
                for (int k = 0; k < 3; k++) {
                    at(bp, st, sockX[k], mantelY - 1, st.h, Palette.WHITE_WOOL);
                    at(bp, st, sockX[k], mantelY - 2, st.h, sockCol[k]);
                    at(bp, st, sockX[k], mantelY - 3, st.h, sockCol[k]);
                    at(bp, st, sockX[k] + 1, mantelY - 3, st.h, sockCol[k]);
                }
            }

            mergeInterior(bp, part, st);
            // Glowing copper & shroomlight cocoa-pot water pool!
            pool(bp, st, (x, z) -> Shapes.inCircle(x, z, fin ? 4.5 : 5.0), Palette.SHROOMLIGHT,
                    Palette.OCHRE_FROGLIGHT, fin ? COPPER : Palette.GOLD, fin);
            shaftLights(bp, st, 12);
            layers.add(new LayerSpec(fin ? "Cocoa-Pot Pool" : "Hearth Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }

        // Grand Finish Balcony perched high on Stage 4's south crown face overlooking the entire valley!
        finishBalcony(bp, lv.lastStage());
        return out;
    }

    /** Victorian manor brick/stone chimney cap & soot weathering exterior. */
    private static void buildChimneyExterior(Blueprint bp, Stage st, int groundY, int si, boolean fin) {
        int top = st.wallTop(), r = st.h + 2;
        // Stone quoins on all four corners
        cornerButtresses(bp, st, groundY, top + 2, Palette.STONE_BRICKS, Palette.OCHRE_FROGLIGHT);
        // Corbelled stone cornice & soot-darkened crown ring
        for (int lx = -r - 1; lx <= r + 1; lx++) {
            for (int lz = -r - 1; lz <= r + 1; lz++) {
                int ring = Math.max(Math.abs(lx), Math.abs(lz));
                if (ring == r + 1) {
                    bp.set(st.cx + lx, top, st.cz + lz, Palette.STONE_BRICKS);
                    bp.set(st.cx + lx, top + 1, st.cz + lz, Palette.snowLayer(2));
                }
                if (ring == r && Math.floorMod(lx + lz, 2) == 0) {
                    bp.set(st.cx + lx, top - 1, st.cz + lz, POLISHED_BLACKSTONE_BRICKS);
                }
            }
        }
        // Decorative brick chimney pots on the 4 corners of the finale stack
        if (fin) {
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    int px = st.cx + sx * r, pz = st.cz + sz * r;
                    for (int dy = 1; dy <= 5; dy++) bp.set(px, top + dy, pz, dy == 5 ? Palette.STONE_BRICKS : Palette.BRICKS);
                    bp.set(px, top + 6, pz, Palette.CAMPFIRE);
                }
            }
        }
    }

    /** Grand Finish Balcony on the south face of Map 10 Stage 4's crown, framing the whole valley & fireworks. */
    private static void finishBalcony(Blueprint bp, Stage st) {
        int y = st.wallTop();
        int z0 = st.cz + st.h + 3;
        // Spruce plank balcony deck on stone corbels (x cx-6..cx+6, z z0..z0+5)
        for (int lx = -6; lx <= 6; lx++) {
            for (int dz = 0; dz <= 5; dz++) {
                boolean rim = Math.abs(lx) == 6 || dz == 5;
                bp.set(st.cx + lx, y, z0 + dz, rim ? Palette.STRIPPED_SPRUCE_LOG : Palette.SPRUCE_PLANKS);
                if (dz == 0 || dz == 2 || dz == 4) {
                    bp.set(st.cx + lx, y - 1, z0 + dz, Palette.stairs("stone_brick_stairs", Dir.NORTH, true));
                }
                if (rim) {
                    boolean post = Math.abs(lx) == 6 && (dz == 0 || dz == 5) || (dz == 5 && Math.abs(lx) == 2);
                    bp.set(st.cx + lx, y + 1, z0 + dz, post ? Palette.SPRUCE_LOG : Palette.SPRUCE_FENCE);
                    if (post) {
                        bp.set(st.cx + lx, y + 2, z0 + dz, Palette.SPRUCE_FENCE);
                        bp.set(st.cx + lx, y + 3, z0 + dz, Palette.LANTERN);
                    }
                }
            }
        }
        // Carpet runner & celebratory presents + mini potted pines on the balcony corners
        for (int dz = 1; dz <= 4; dz++) {
            bp.set(st.cx, y + 1, z0 + dz, b(Material.RED_CARPET));
        }
        Decor.present(bp, st.cx - 5, y + 1, z0 + 1, 2, 2, 2, Material.RED_CONCRETE, Material.GOLD_BLOCK);
        Decor.present(bp, st.cx + 4, y + 1, z0 + 1, 2, 2, 2, Material.GREEN_CONCRETE, Material.WHITE_WOOL);
        // Festive wreath on the chimney wall behind the balcony
        Decor.wreath(bp, st.cx, y + 4, z0, Dir.SOUTH);
    }
}
