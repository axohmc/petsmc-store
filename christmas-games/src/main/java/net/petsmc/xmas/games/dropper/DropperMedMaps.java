package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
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
 * Medium Chimney Drop maps (5-8): Gingerbread Skyscraper, Toy Workshop Gears, Frozen Falls Cavern,
 * Reindeer Hayloft. Introduces offset 2x2 needle plates, 1x2 lattice slots, narrow chutes/icicle
 * fields, and a roofed lantern-lit dark section.
 */
final class DropperMedMaps {

    private DropperMedMaps() {
    }

    // =====================================================================================
    // Map 5: Gingerbread Skyscraper (medium) — Offset 2x2 needle plates, furnished rooms, icing waterfall
    // =====================================================================================

    static List<List<LayerSpec>> gingerbread(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        Pattern innerGinger = (x, y, z) -> {
            double c = cluster(501, x, y, z, 5.5);
            return c < 0.30 ? PACKED_MUD : c < 0.78 ? Palette.BROWN_TERRACOTTA : MUD_BRICKS;
        };
        Pattern outerDeco = (x, y, z) -> {
            if (Math.floorMod(y, 15) == 0) return Palette.SNOW_BLOCK;
            if (Math.floorMod(y, 15) == 14 && Math.floorMod(x + z, 2) == 0) return Palette.WHITE_TERRACOTTA;
            return cluster(502, x, y, z, 5.0) < 0.35 ? PACKED_MUD : Palette.BROWN_TERRACOTTA;
        };
        Pattern icingTop = (x, y, z) -> {
            if (Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0) return Palette.WHITE_TERRACOTTA;
            return Palette.SNOW_BLOCK;
        };

        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            shaftShell(bp, st, lv.groundY, innerGinger, outerDeco, Pattern.of(Palette.WHITE_TERRACOTTA), Palette.SNOW_BLOCK, 14);
            buildSkyscraperExterior(bp, st, lv.groundY, si);
            board(bp, st, Palette.BROWN_TERRACOTTA, Palette.SNOW_BLOCK, Palette.RED, Palette.WHITE);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_2X2));

            // 4 skyscraper floors per stage with offset 2x2/3x2 needle holes + room vignettes + icing waterfall on south wall
            int[] ys = {st.ledgeY - 26, st.ledgeY - 66, st.ledgeY - 112, st.ledgeY - 154};
            if (st.fallHeight() >= 200) ys = new int[]{st.ledgeY - 26, st.ledgeY - 68, st.ledgeY - 116, st.ledgeY - 166};

            // Two distinct weaving routes (West line around lx -4..-2, East line around lx +2..+4)
            int[][][] holeSets = switch (si) {
                case 0 -> new int[][][]{
                        {{-4, -4, -2, -2}, {2, -4, 4, -2}, {-1, 3, 1, 5}},
                        {{-5, -3, -3, -1}, {3, -3, 5, -1}, {-2, 4, 0, 5}},
                        {{-4, -2, -2, 0}, {2, -2, 4, 0}},
                        {{-3, -2, -1, 0}, {1, -2, 3, 0}}
                };
                case 1 -> new int[][][]{
                        {{-3, -4, -2, -2}, {2, -4, 3, -2}, {-5, 3, -3, 5}},
                        {{-4, -3, -3, -1}, {3, -3, 4, -1}, {2, 4, 4, 5}},
                        {{-3, -2, -2, 0}, {2, -2, 3, 0}},
                        {{-2, -1, -1, 1}, {1, -1, 2, 1}}
                };
                default -> new int[][][]{
                        {{-4, -4, -3, -3}, {3, -4, 4, -3}, {-1, 2, 1, 4}},
                        {{-4, -3, -3, -2}, {3, -3, 4, -2}},
                        {{-3, -3, -2, -2}, {2, -3, 3, -2}},
                        {{-3, -2, -2, -1}, {2, -2, 3, -1}}
                };
            };

            for (int fi = 0; fi < ys.length; fi++) {
                int fy = ys[fi];
                if (fy <= st.poolY + 14) break;
                plate(part, st, fy, holeSets[fi], icingTop, Palette.BROWN_TERRACOTTA, Palette.RED, Palette.WHITE);
                // Furnished room vignette pieces standing on the floor (bookshelf corner, warm table, rug)
                furnishGingerRoom(part, st, fy, holeSets[fi], fi);
                layers.add(new LayerSpec("Floor " + (fi + 1), fy + 2, fy - 1, OpeningSpec.OPEN_2X2));
            }

            // Icing waterfall cascading down the south margin wall (behind play zone: lz = h)
            for (int y = st.poolY + 4; y <= st.ledgeY - 4; y++) {
                for (int lx = -2; lx <= 2; lx++) {
                    double wave = Shapes.noise2(520 + si, lx, y * 0.3, 3.0);
                    if (Math.abs(lx) <= 1 || wave > 0.45) {
                        at(bp, st, lx, y, st.h, wave < 0.35 ? Palette.WHITE_TERRACOTTA : Palette.SNOW_BLOCK);
                    }
                }
            }

            mergeInterior(bp, part, st);
            pool(bp, st, (x, z) -> Math.abs(x) <= 5 && Math.abs(z) <= 5, b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.OCHRE_FROGLIGHT, Palette.RED, fin);
            shaftLights(bp, st, 14);
            layers.add(new LayerSpec("Frosting Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    /** Places cozy miniature furniture props on a gingerbread floor away from every hole. */
    private static void furnishGingerRoom(Blueprint part, Stage st, int fy, int[][] holes, int fi) {
        int[][] spots = {{-7, 5}, {6, 5}, {-7, -6}, {6, -6}};
        for (int idx = 0; idx < spots.length; idx++) {
            int lx = spots[idx][0], lz = spots[idx][1];
            if (inHoles(holes, lx, lz) || nearHole(holes, lx, lz)) continue;
            if ((idx + fi) % 2 == 0) {
                part.set(st.cx + lx, fy + 1, st.cz + lz, b(Material.BOOKSHELF));
                part.set(st.cx + lx, fy + 2, st.cz + lz, Palette.LANTERN);
            } else {
                part.set(st.cx + lx, fy + 1, st.cz + lz, Palette.SPRUCE_PLANKS);
                part.set(st.cx + lx, fy + 2, st.cz + lz, Palette.RED_WOOL);
            }
        }
    }

    private static void buildSkyscraperExterior(Blueprint bp, Stage st, int groundY, int si) {
        int top = st.wallTop(), r = st.h + 2;
        // Stepped Art-Deco setback parapet + icing drip cornice + candy spire finial
        for (int lx = -r - 1; lx <= r + 1; lx++) {
            for (int lz = -r - 1; lz <= r + 1; lz++) {
                int ring = Math.max(Math.abs(lx), Math.abs(lz));
                if (ring == r + 1) {
                    bp.set(st.cx + lx, top, st.cz + lz, Palette.SNOW_BLOCK);
                    if (Math.floorMod(lx + lz, 2) == 0) bp.set(st.cx + lx, top - 1, st.cz + lz, Palette.WHITE_TERRACOTTA);
                }
            }
        }
        // Exterior icing waterfall on south face of Stage 1
        if (si == 1) {
            for (int y = groundY; y <= top; y++) {
                for (int lx = -3; lx <= 3; lx++) {
                    double n = Shapes.noise2(555, lx, y * 0.25, 3.0);
                    if (Math.abs(lx) <= 1 || n > 0.42) {
                        bp.set(st.cx + lx, y, st.cz + r + 1, n < 0.35 ? Palette.WHITE_TERRACOTTA : Palette.SNOW_BLOCK);
                    }
                }
            }
        }
        // Art-deco stepped corner turrets
        cornerButtresses(bp, st, groundY, top + 6 + si * 2, Palette.BROWN_TERRACOTTA, Palette.SNOW_BLOCK);
        // Setback crown fins on N/S/E/W centers
        for (int s : new int[]{-1, 1}) {
            for (int dy = 1; dy <= 7; dy++) {
                bp.set(st.cx + s * r, top + dy, st.cz, dy % 2 == 0 ? Palette.RED : Palette.WHITE);
                bp.set(st.cx, top + dy, st.cz + s * r, dy % 2 == 0 ? Palette.RED : Palette.WHITE);
            }
            bp.set(st.cx + s * r, top + 8, st.cz, Palette.OCHRE_FROGLIGHT);
            bp.set(st.cx, top + 8, st.cz + s * r, Palette.OCHRE_FROGLIGHT);
        }
    }

    // =====================================================================================
    // Map 6: Toy Workshop Gears (medium) — 1x2 lattice slots, giant gears, toy train, rocking horse
    // =====================================================================================

    static List<List<LayerSpec>> workshop(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        Pattern innerShop = (x, y, z) -> {
            double c = cluster(601, x, y, z, 5.0);
            if (Math.floorMod(x + z, 6) == 0) return STRIPPED_DARK_OAK;
            return c < 0.35 ? OAK_PLANKS : Palette.SPRUCE_PLANKS;
        };
        Pattern outerShop = (x, y, z) -> {
            if (Math.floorMod(y, 12) == 0) return DARK_OAK_LOG;
            if (Math.floorMod(x + z, 5) == 0) return DARK_OAK_LOG;
            return cluster(602, x, y, z, 4.5) < 0.45 ? PALE_OAK_PLANKS : CALCITE;
        };
        Pattern gearPat = (x, y, z) -> Math.floorMod(x + z, 3) == 0 ? CUT_COPPER : Palette.GOLD;

        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            shaftShell(bp, st, lv.groundY, innerShop, outerShop, Pattern.of(Palette.DARK_OAK_PLANKS), CUT_COPPER, 14);
            buildWorkshopExterior(bp, st, lv.groundY, si);
            board(bp, st, Palette.DARK_OAK_PLANKS, CUT_COPPER, Palette.GOLD, DARK_OAK_LOG);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_2X2));

            if (si == 0) {
                // Stage 1: Giant clockwork gears + wooden lattice with 1x2 slots
                int y1 = st.ledgeY - 26;
                cogwheel(part, st, -4, 0, y1, 4.5);
                cogwheel(part, st, 5, 2, y1, 3.8);
                layers.add(new LayerSpec("Interlocking Gears", y1, y1 - 1, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 68;
                // Clockwork lattice plate with clean 1x2 and 2x1 slots
                int[][] slots = {{-4, -4, -4, -2}, {3, -4, 3, -2}, {-1, -2, 1, -2}, {-4, 2, -2, 2}, {2, 2, 4, 2}};
                plate(part, st, y2, slots, Pattern.of(Palette.DARK_OAK_PLANKS), CUT_COPPER, Palette.GOLD, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Gearhouse Lattice (1x2)", y2, y2 - 1, OpeningSpec.OPEN_1X2));

                int y3 = st.ledgeY - 114;
                // Toy train crossing the shaft on a track bridge!
                toyTrainBridge(part, st, y3);
                layers.add(new LayerSpec("Toy Train Viaduct", y3 + 3, y3 - 1, OpeningSpec.OPEN_2X2));

                int y4 = st.ledgeY - 154;
                int[][] slots2 = {{-3, -3, -3, -1}, {3, -3, 3, -1}, {0, 1, 0, 3}};
                plate(part, st, y4, slots2, gearPat, Palette.DARK_OAK_PLANKS, Palette.OCHRE_FROGLIGHT, IRON_BLOCK);
                layers.add(new LayerSpec("Lower Axle Grid (1x2)", y4, y4 - 1, OpeningSpec.OPEN_1X2));
            } else if (si == 1) {
                // Stage 2: Toy train + double 1x2 axle lattices + giant central cog
                int y1 = st.ledgeY - 26;
                toyTrainBridge(part, st, y1);
                layers.add(new LayerSpec("Express Toy Train", y1 + 3, y1 - 1, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 72;
                int[][] slots1 = {{-4, -3, -3, -3}, {3, -3, 4, -3}, {-2, 1, -1, 1}, {1, 1, 2, 1}};
                plate(part, st, y2, slots1, Pattern.of(CUT_COPPER), Palette.DARK_OAK_PLANKS, Palette.GOLD, Palette.WHITE);
                layers.add(new LayerSpec("Brass Slot Plate I", y2, y2 - 1, OpeningSpec.OPEN_1X2));

                int y3 = st.ledgeY - 122;
                cogwheel(part, st, 0, 1, y3, 3.6);
                layers.add(new LayerSpec("Master Clock Gear", y3, y3 - 1, OpeningSpec.OPEN_2X2));

                int y4 = st.ledgeY - 166;
                int[][] slots2 = {{-5, -3, -5, -1}, {5, -3, 5, -1}, {-1, -4, 1, -4}};
                plate(part, st, y4, slots2, Pattern.of(Palette.SPRUCE_PLANKS), Palette.DARK_OAK_PLANKS, Palette.GOLD, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Brass Slot Plate II", y4, y4 - 1, OpeningSpec.OPEN_1X2));
            } else {
                // Stage 3: Giant Rocking Horse + multi-layer clockwork lattices
                int y1 = st.ledgeY - 28;
                rockingHorse(part, st, y1);
                layers.add(new LayerSpec("Giant Rocking Horse", y1 + 4, y1 - 2, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 76;
                int[][] s1 = {{-4, -3, -4, -1}, {3, -3, 3, -1}, {-1, 2, 1, 2}};
                plate(part, st, y2, s1, gearPat, Palette.DARK_OAK_PLANKS, Palette.OCHRE_FROGLIGHT, Palette.WHITE);
                layers.add(new LayerSpec("Escapement Lattice I", y2, y2 - 1, OpeningSpec.OPEN_1X2));

                int y3 = st.ledgeY - 126;
                cogwheel(part, st, -4, 3, y3, 3.2);
                cogwheel(part, st, 4, 3, y3, 3.2);
                layers.add(new LayerSpec("Twin Drive Cogs", y3, y3 - 1, OpeningSpec.OPEN_2X2));

                int y4 = st.ledgeY - 176;
                int[][] s2 = {{-4, -3, -4, -1}, {3, -3, 3, -1}};
                plate(part, st, y4, s2, Pattern.of(Palette.DARK_OAK_PLANKS), CUT_COPPER, Palette.GOLD, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Escapement Lattice II", y4, y4 - 1, OpeningSpec.OPEN_1X2));
            }

            mergeInterior(bp, part, st);
            pool(bp, st, (x, z) -> Math.abs(x) <= 5 && Math.abs(z) <= 5, b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.OCHRE_FROGLIGHT, COPPER, fin);
            shaftLights(bp, st, 13);
            layers.add(new LayerSpec("Workshop Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    /** Horizontal toothed clockwork cogwheel (2 thick, glowing center hub). */
    private static void cogwheel(Blueprint part, Stage st, int lx, int lz, int topY, double r) {
        int ir = (int) Math.ceil(r + 1.5);
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.hypot(dx, dz);
                double ang = Math.atan2(dz, dx);
                boolean tooth = d <= r + 1.1 && d > r - 0.3 && Math.cos(ang * 8) > 0.35;
                boolean rim = d <= r && d >= r - 1.6;
                boolean spoke = d < r - 1.2 && (Math.abs(dx) == 0 || Math.abs(dz) == 0);
                boolean hub = d <= 1.5;
                if (!(tooth || rim || spoke || hub)) continue;
                BlockData top = hub ? Palette.OCHRE_FROGLIGHT : tooth ? Palette.GOLD : CUT_COPPER;
                part.set(st.cx + lx + dx, topY, st.cz + lz + dz, top);
                part.set(st.cx + lx + dx, topY - 1, st.cz + lz + dz, Palette.DARK_OAK_PLANKS);
            }
        }
    }

    /** Colorful festive toy train on a wooden viaduct crossing east-west at local z = 1..3. */
    private static void toyTrainBridge(Blueprint part, Stage st, int trackY) {
        int h = st.h;
        // Viaduct deck at lz 1..3
        beam(part, st, true, 1, 3, trackY - 1, 2, Pattern.of(Palette.DARK_OAK_PLANKS), IRON_BLOCK);
        // Locomotive (lx -6..-2): red boiler, gold trim, black smokestack
        for (int lx = -6; lx <= -2; lx++) {
            part.set(st.cx + lx, trackY + 1, st.cz + 2, Palette.RED);
            part.set(st.cx + lx, trackY + 2, st.cz + 2, lx == -2 ? Palette.GOLD : Palette.RED);
        }
        part.set(st.cx - 5, trackY + 3, st.cz + 2, Palette.BLACK); // smokestack
        part.set(st.cx - 2, trackY + 3, st.cz + 2, Palette.OCHRE_FROGLIGHT); // cab lamp
        // Coal car & toy gift car (lx 0..6)
        for (int lx = 0; lx <= 2; lx++) part.set(st.cx + lx, trackY + 1, st.cz + 2, Palette.GREEN);
        part.set(st.cx + 1, trackY + 2, st.cz + 2, Palette.GOLD);
        for (int lx = 4; lx <= 6; lx++) part.set(st.cx + lx, trackY + 1, st.cz + 2, b(Material.BLUE_CONCRETE));
        part.set(st.cx + 5, trackY + 2, st.cz + 2, Palette.WHITE);
    }

    /** Giant carved wooden rocking horse spanning the shaft center (at lz 0..2). */
    private static void rockingHorse(Blueprint part, Stage st, int baseY) {
        // Curved wooden rocker runners along X
        for (int lx = -6; lx <= 6; lx++) {
            int curve = (lx * lx) / 14;
            part.set(st.cx + lx, baseY - 2 + curve, st.cz + 1, Palette.DARK_OAK_PLANKS);
            part.set(st.cx + lx, baseY - 1 + curve, st.cz + 1, Palette.SPRUCE_PLANKS);
        }
        // Legs + body + red saddle + horse head (all capped above runner)
        for (int lx = -3; lx <= 3; lx++) {
            for (int y = baseY; y <= baseY + 2; y++) {
                part.set(st.cx + lx, y, st.cz + 1, lx == 0 && y == baseY + 2 ? Palette.RED_WOOL : OAK_PLANKS);
            }
        }
        part.set(st.cx - 4, baseY + 3, st.cz + 1, OAK_PLANKS);
        part.set(st.cx - 5, baseY + 4, st.cz + 1, Palette.GOLD);
    }

    private static void buildWorkshopExterior(Blueprint bp, Stage st, int groundY, int si) {
        int top = st.wallTop(), r = st.h + 2;
        cornerButtresses(bp, st, groundY, top + 4, DARK_OAK_LOG, CUT_COPPER);
        if (si == 0) {
            // Giant glowing gold clock face on the south wall
            int cy = top - 10;
            for (int dx = -6; dx <= 6; dx++) {
                for (int dy = -6; dy <= 6; dy++) {
                    double d = Math.hypot(dx, dy);
                    if (d > 6.3) continue;
                    BlockData blk = d > 5.2 ? Palette.GOLD
                            : (dx == 0 && dy >= 0 && dy <= 4) || (dy == 0 && dx >= 0 && dx <= 3) ? Palette.BLACK
                            : SMOOTH_QUARTZ;
                    bp.set(st.cx + dx, cy + dy, st.cz + r + 1, blk);
                }
            }
            // Pointed copper clocktower spire corners
            domeCap(bp, st, top + 1, 14, Pattern.sprinkle(611, CUT_COPPER, WEATHERED_COPPER, 0.3), Palette.GOLD);
        } else {
            // Steep alpine dark-oak & snow gable walls on E/W
            for (int dy = 1; dy <= 9; dy++) {
                int span = Math.max(2, r - dy);
                for (int lz = -r; lz <= r; lz++) {
                    bp.set(st.cx - span, top + dy, st.cz + lz, dy == 9 ? Palette.SNOW_BLOCK : Palette.DARK_OAK_PLANKS);
                    bp.set(st.cx + span, top + dy, st.cz + lz, dy == 9 ? Palette.SNOW_BLOCK : Palette.DARK_OAK_PLANKS);
                }
            }
        }
    }

    // =====================================================================================
    // Map 7: Frozen Falls Cavern (medium) — Chutes, icicles, crystal pillars, waterfall wall
    // STRICT BLUE RULE: zero blue/packed ice in the last 65 blocks above each pool!
    // =====================================================================================

    static List<List<LayerSpec>> icecave(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            int blueCutoff = st.poolY + 65;

            Pattern innerCavern = (x, y, z) -> {
                double c = cluster(701, x, y, z, 5.5);
                if (y <= blueCutoff) {
                    // Clean dark cavern stone near the pool so blue water stands out unmistakably
                    return c < 0.35 ? DEEPSLATE_TILES : c < 0.72 ? TUFF : POLISHED_DEEPSLATE;
                }
                return c < 0.25 ? CALCITE : c < 0.65 ? STONE : ANDESITE;
            };
            Pattern outerMountain = (x, y, z) -> {
                double c = cluster(702, x, y, z, 6.0);
                if (y > st.ledgeY - 25) return c < 0.62 ? Palette.SNOW_BLOCK : CALCITE;
                return c < 0.35 ? TUFF : c < 0.72 ? STONE : ANDESITE;
            };
            shaftShell(bp, st, lv.groundY, innerCavern, outerMountain, Pattern.of(POLISHED_DEEPSLATE), TUFF_BRICKS, 14);
            buildGlacierExterior(bp, st, lv.groundY, si);
            board(bp, st, Palette.SNOW_BLOCK, CALCITE, Palette.OCHRE_FROGLIGHT, TUFF_BRICKS);

            // Frozen waterfall wall on the south inner wall ABOVE blueCutoff ONLY!
            for (int y = blueCutoff + 2; y <= st.ledgeY - 2; y++) {
                for (int lx = -3; lx <= 3; lx++) {
                    double n = Shapes.noise2(710 + si, lx, y * 0.3, 3.0);
                    if (Math.abs(lx) <= 2 || n > 0.45) {
                        at(bp, st, lx, y, st.h, n < 0.35 ? Palette.BLUE_ICE : Palette.PACKED_ICE);
                    }
                }
            }

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_2X2));

            // Upper 2 layers: blue-ice crystal pillars & ice chutes (well above blueCutoff)
            // Lower 2 layers: dark deepslate & warm-lantern rock chutes (ZERO blue ice near pool!)
            int y1 = st.ledgeY - 28;
            int y2 = st.ledgeY - 72;
            int y3 = Math.min(blueCutoff - 4, st.ledgeY - 118);
            int y4 = Math.min(blueCutoff - 42, st.ledgeY - 162);

            // Layer 1: Blue-ice crystal cluster pillars (above blueCutoff)
            floatingIsland(part, st.cx, y1, st.cz - 1, 3.6, 8, Pattern.of(Palette.SNOW_BLOCK),
                    Pattern.sprinkle(720, Palette.BLUE_ICE, Palette.PACKED_ICE, 0.45), Palette.PACKED_ICE);
            floatingIsland(part, st.cx - 6, y1, st.cz + 3, 2.5, 7, Pattern.of(Palette.PACKED_ICE),
                    Pattern.of(Palette.BLUE_ICE), Palette.SNOW_BLOCK);
            floatingIsland(part, st.cx + 6, y1, st.cz + 3, 2.5, 7, Pattern.of(Palette.PACKED_ICE),
                    Pattern.of(Palette.BLUE_ICE), Palette.SNOW_BLOCK);
            layers.add(new LayerSpec("Blue-Ice Crystal Pillars", y1, y1 - 8, OpeningSpec.OPEN_2X2));

            // Layer 2: Glacial ice-shelf narrow chutes (1x2 / 2x2)
            int[][] holes2 = si == 1
                    ? new int[][]{{-4, -4, -3, -2}, {3, -4, 4, -2}, {-1, 2, 1, 4}}
                    : new int[][]{{-5, -3, -3, -1}, {3, -3, 5, -1}};
            plate(part, st, y2, holes2,
                    y2 > blueCutoff ? Pattern.sprinkle(722, Palette.PACKED_ICE, Palette.SNOW_BLOCK, 0.45)
                            : Pattern.of(CALCITE),
                    y2 > blueCutoff ? Palette.BLUE_ICE : TUFF,
                    Palette.SNOW_BLOCK, Palette.OCHRE_FROGLIGHT);
            layers.add(new LayerSpec("Frozen Shelf Chutes", y2, y2 - 1, OpeningSpec.OPEN_2X2));

            // Layer 3 (below blueCutoff: dark rock + warm lanterns, ZERO blue/packed ice!)
            int[][] holes3 = {{-4, -2, -3, 0}, {3, -2, 4, 0}};
            plate(part, st, y3, holes3, Pattern.sprinkle(723, DEEPSLATE_BRICKS, TUFF, 0.35),
                    DEEPSLATE, Palette.OCHRE_FROGLIGHT, Palette.SNOW_BLOCK);
            layers.add(new LayerSpec("Cavern Rock Chutes", y3, y3 - 1, OpeningSpec.OPEN_1X2));

            // Layer 4 (if tall enough above pool, dark stone icicle-free cavern narrows)
            if (y4 > st.poolY + 18) {
                int[][] holes4 = {{-3, -2, -2, 0}, {2, -2, 3, 0}};
                plate(part, st, y4, holes4, Pattern.of(TUFF_BRICKS), DEEPSLATE,
                        Palette.OCHRE_FROGLIGHT, CALCITE);
                layers.add(new LayerSpec("Deep Gorge Narrows", y4, y4 - 1, OpeningSpec.OPEN_2X2));
            }

            mergeInterior(bp, part, st);
            pool(bp, st, (x, z) -> Shapes.inCircle(x, z, 5.8), b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.OCHRE_FROGLIGHT, Palette.GOLD, fin);
            shaftLights(bp, st, 13);
            layers.add(new LayerSpec("Cavern Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    /** Craggy sculpted alpine glacial peak with cascading exterior frozen waterfall. */
    private static void buildGlacierExterior(Blueprint bp, Stage st, int groundY, int si) {
        int top = st.wallTop(), r = st.h + 2;
        // Jagged snow-capped mountain crags rising around the rim (leaves center open)
        for (int a = 0; a < 24; a++) {
            double ang = a * (2 * Math.PI / 24.0);
            int px = st.cx + (int) Math.round(Math.cos(ang) * (r + 1.5));
            int pz = st.cz + (int) Math.round(Math.sin(ang) * (r + 1.5));
            int spireH = 4 + (int) (Shapes.rand01(740 + si, a, 0, 0) * 14);
            for (int dy = -6; dy <= spireH; dy++) {
                BlockData blk = dy > spireH - 4 ? Palette.SNOW_BLOCK : dy > 2 ? CALCITE : STONE;
                bp.set(px, top + dy, pz, blk);
            }
        }
        // Cascading frozen waterfall down the south exterior cliff face
        for (int y = groundY; y <= top - 2; y++) {
            for (int lx = -3; lx <= 3; lx++) {
                double n = Shapes.noise2(745 + si, lx, y * 0.2, 3.0);
                if (Math.abs(lx) <= 1 || n > 0.45) {
                    bp.set(st.cx + lx, y, st.cz + r + 1, n < 0.4 ? Palette.BLUE_ICE : Palette.PACKED_ICE);
                }
            }
        }
    }

    // =====================================================================================
    // Map 8: Reindeer Hayloft (medium) — Red gambrel barn, rafters, hay bales, hanging sleigh
    // Stage 2 is a ROOFED DARK SECTION where only the hazards are lit by warm lanterns!
    // =====================================================================================

    static List<List<LayerSpec>> stables(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        Pattern innerBarn = (x, y, z) -> {
            double c = cluster(801, x, y, z, 5.0);
            if (Math.floorMod(x + z, 5) == 0) return Palette.SPRUCE_LOG;
            return c < 0.4 ? Palette.DARK_OAK_PLANKS : Palette.SPRUCE_PLANKS;
        };
        Pattern outerBarn = (x, y, z) -> {
            if (Math.floorMod(y, 16) == 0) return Palette.SNOW_BLOCK;
            double c = cluster(802, x, y, z, 5.0);
            return c < 0.35 ? RED_TERRACOTTA : b(Material.MANGROVE_PLANKS);
        };
        Pattern outerSilo = (x, y, z) -> {
            if (Math.floorMod(y, 10) == 0) return CUT_COPPER;
            return cluster(803, x, y, z, 4.5) < 0.45 ? Palette.STONE_BRICKS : ANDESITE;
        };

        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            boolean dark = st.roofed; // Stage 2 = roofed dark hayloft!
            shaftShell(bp, st, lv.groundY, innerBarn, si == 2 ? outerSilo : outerBarn,
                    Pattern.of(Palette.DARK_OAK_PLANKS), DARK_OAK_LOG, 14);
            buildBarnExterior(bp, st, lv.groundY, si);
            if (dark) darkRoofCap(bp, st, Palette.DARK_OAK_PLANKS);
            board(bp, st, Palette.SPRUCE_PLANKS, HAY_BLOCK, Palette.OCHRE_FROGLIGHT, DARK_OAK_LOG);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_2X2));

            if (si == 0) {
                // Stage 1: Main Barn — rafters + stacked hay bales + hanging Santa sleigh set piece!
                int y1 = st.ledgeY - 26;
                beam(part, st, true, -5, 2, y1 - 1, 2, Pattern.of(Palette.SPRUCE_LOG), Palette.LANTERN);
                beam(part, st, true, 3, 2, y1 - 1, 2, Pattern.of(Palette.SPRUCE_LOG), Palette.LANTERN);
                layers.add(new LayerSpec("Barn Rafters", y1, y1 - 1, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 70;
                // Giant hanging Santa sleigh in the center of the barn!
                hangingSleigh(part, st, y2);
                layers.add(new LayerSpec("Hanging Santa Sleigh", y2 + 2, y2 - 2, OpeningSpec.OPEN_2X2));

                int y3 = st.ledgeY - 118;
                int[][] holes = {{-4, -3, -2, -1}, {2, -3, 4, -1}, {-1, 2, 1, 4}};
                plate(part, st, y3, holes, Pattern.sprinkle(810, HAY_BLOCK, Palette.SPRUCE_PLANKS, 0.35),
                        Palette.DARK_OAK_PLANKS, Palette.OCHRE_FROGLIGHT, Palette.SPRUCE_LOG);
                layers.add(new LayerSpec("Hayloft Deck", y3, y3 - 1, OpeningSpec.OPEN_2X2));
            } else if (si == 1) {
                // Stage 2: ROOFED DARK HAYLOFT — zero ambient fill light; every hazard glows with warm lanterns & shroomlights!
                int y1 = st.ledgeY - 26;
                beam(part, st, false, -1, 3, y1 - 1, 2, Pattern.of(Palette.SPRUCE_LOG), Palette.SHROOMLIGHT);
                lanternsOnTop(part, st, -1, 1, -7, 7, y1 + 1, 3);
                layers.add(new LayerSpec("Lantern Rafter (Dark)", y1 + 1, y1 - 1, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 74;
                int[][] h1 = {{-4, -3, -2, -1}, {2, -3, 4, -1}};
                plate(part, st, y2, h1, Pattern.of(Palette.DARK_OAK_PLANKS), Palette.DARK_OAK_PLANKS,
                        Palette.SHROOMLIGHT, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Glowing Hay Floor I (Dark)", y2, y2 - 1, OpeningSpec.OPEN_2X2));

                int y3 = st.ledgeY - 122;
                hangingSleigh(part, st, y3);
                // Bright lanterns rimming the sleigh so it glows dramatically in the dark barn!
                for (int lx = -3; lx <= 3; lx += 3) part.set(st.cx + lx, y3 + 3, st.cz, Palette.SHROOMLIGHT);
                layers.add(new LayerSpec("Lit Sleigh (Dark)", y3 + 3, y3 - 2, OpeningSpec.OPEN_2X2));

                int y4 = st.ledgeY - 166;
                int[][] h2 = {{-5, -3, -4, -1}, {4, -3, 5, -1}};
                plate(part, st, y4, h2, Pattern.of(HAY_BLOCK), Palette.DARK_OAK_PLANKS,
                        Palette.OCHRE_FROGLIGHT, Palette.SHROOMLIGHT);
                layers.add(new LayerSpec("Glowing Hay Floor II (Dark)", y4, y4 - 1, OpeningSpec.OPEN_2X2));
            } else {
                // Stage 3: Grain Silo — stacked hay bales & crossing oak trusses
                int y1 = st.ledgeY - 28;
                int[][] h1 = {{-4, -4, -2, -2}, {2, -4, 4, -2}};
                plate(part, st, y1, h1, Pattern.of(HAY_BLOCK), Palette.SPRUCE_PLANKS, Palette.GOLD, Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Upper Silo Loft", y1, y1 - 1, OpeningSpec.OPEN_2X2));

                int y2 = st.ledgeY - 76;
                beam(part, st, true, -2, 3, y2 - 1, 2, Pattern.of(Palette.SPRUCE_LOG), Palette.SHROOMLIGHT);
                layers.add(new LayerSpec("Silo Cross-Beam", y2, y2 - 1, OpeningSpec.OPEN_2X2));

                int y3 = st.ledgeY - 126;
                floatingIsland(part, st.cx - 4, y3, st.cz + 1, 3.0, 4, Pattern.of(HAY_BLOCK), Pattern.of(HAY_BLOCK), Palette.GOLD);
                floatingIsland(part, st.cx + 4, y3, st.cz - 2, 3.0, 4, Pattern.of(HAY_BLOCK), Pattern.of(HAY_BLOCK), Palette.GOLD);
                layers.add(new LayerSpec("Giant Hay Bales", y3, y3 - 4, OpeningSpec.OPEN_2X2));

                int y4 = st.ledgeY - 176;
                int[][] h2 = {{-3, -2, -2, 0}, {2, -2, 3, 0}};
                plate(part, st, y4, h2, Pattern.of(Palette.SPRUCE_PLANKS), Palette.DARK_OAK_PLANKS,
                        Palette.OCHRE_FROGLIGHT, HAY_BLOCK);
                layers.add(new LayerSpec("Silo Chute Floor", y4, y4 - 1, OpeningSpec.OPEN_1X2));
            }

            mergeInterior(bp, part, st);
            pool(bp, st, (x, z) -> Math.abs(x) <= 5 && Math.abs(z) <= 5, b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.OCHRE_FROGLIGHT, Palette.SHROOMLIGHT, fin);
            // Zero ambient shaft lights in the dark roofed stage (only lanterns + glowing pool rim!)
            shaftLights(bp, st, dark ? 0 : 13);
            layers.add(new LayerSpec("Water Trough Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    private static void lanternsOnTop(Blueprint part, Stage st, int x1, int x2, int z1, int z2, int y, int step) {
        for (int lz = z1; lz <= z2; lz += step) {
            part.set(st.cx + x1, y, st.cz + lz, Palette.LANTERN);
            part.set(st.cx + x2, y, st.cz + lz, Palette.LANTERN);
        }
    }

    /** Red-and-gold Santa sleigh suspended in the barn center (lx -3..3, lz -2..2). */
    private static void hangingSleigh(Blueprint part, Stage st, int y) {
        // Golden runners at y-2
        for (int lx = -4; lx <= 4; lx++) {
            part.set(st.cx + lx, y - 2, st.cz - 2, Palette.GOLD);
            part.set(st.cx + lx, y - 2, st.cz + 2, Palette.GOLD);
        }
        // Sleigh hull & red sides
        for (int lx = -3; lx <= 3; lx++) {
            for (int lz = -2; lz <= 2; lz++) {
                part.set(st.cx + lx, y - 1, st.cz + lz, Palette.RED);
                if (Math.abs(lz) == 2 || lx == -3 || lx == 3) {
                    part.set(st.cx + lx, y, st.cz + lz, lx == 3 ? Palette.GOLD : Palette.RED);
                }
            }
        }
        // Pile of glowing presents in the sleigh bed
        part.set(st.cx - 1, y + 1, st.cz, Palette.GREEN);
        part.set(st.cx + 1, y + 1, st.cz, Palette.OCHRE_FROGLIGHT);
        part.set(st.cx, y + 2, st.cz, Palette.GOLD);
    }

    /** Gambrel barn roofline on Stages 1-2 + cylindrical copper dome on Silo Stage 3. */
    private static void buildBarnExterior(Blueprint bp, Stage st, int groundY, int si) {
        int top = st.wallTop(), r = st.h + 2;
        if (si == 2) {
            // Cylindrical stone & copper grain silo dome
            domeCap(bp, st, top + 1, 13, Pattern.sprinkle(820, CUT_COPPER, EXPOSED_COPPER, 0.35), Palette.GOLD);
            return;
        }
        // Classic white barn corner trim + gambrel roof edges along east/west
        cornerButtresses(bp, st, groundY, top + 1, Palette.SNOW_BLOCK, Palette.LANTERN);
        for (int dy = 1; dy <= 10; dy++) {
            int inset = dy <= 5 ? dy / 2 : 2 + (dy - 5);
            int span = Math.max(2, r - inset);
            for (int lz = -r; lz <= r; lz++) {
                bp.set(st.cx - span, top + dy, st.cz + lz, dy >= 9 ? Palette.SNOW_BLOCK : Palette.DARK_OAK_PLANKS);
                bp.set(st.cx + span, top + dy, st.cz + lz, dy >= 9 ? Palette.SNOW_BLOCK : Palette.DARK_OAK_PLANKS);
            }
        }
    }
}
