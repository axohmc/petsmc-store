package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Decor;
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
 * Easy Chimney Drop maps (1-4): Frosted Pines, Peppermint Factory, Gift Wrap Avalanche, Ornament Ballroom.
 * All easy obstacle layers use {@link OpeningSpec#OPEN_3X3} with wide, readable lines and hero set pieces.
 */
final class DropperEasyMaps {

    private DropperEasyMaps() {
    }

    // =====================================================================================
    // Map 1: Frosted Pines (easy) — Giant hollow Christmas tree; teaches branch rings
    // =====================================================================================

    static List<List<LayerSpec>> pines(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        Pattern innerWood = (x, y, z) -> {
            double c = cluster(101, x, y, z, 5.0);
            return c < 0.35 ? STRIPPED_DARK_OAK : c < 0.78 ? Palette.STRIPPED_SPRUCE_LOG : Palette.SPRUCE_PLANKS;
        };
        Pattern outerBark = (x, y, z) -> {
            double c = cluster(102, x, y, z, 4.5);
            return c < 0.4 ? DARK_OAK_LOG : Palette.SPRUCE_LOG;
        };
        Pattern floorPat = (x, y, z) -> cluster(103, x, y, z, 4.0) < 0.5 ? b(Material.MOSS_BLOCK) : b(Material.PODZOL);
        Pattern branchPat = (x, y, z) -> cluster(104, x, y, z, 3.0) < 0.3 ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES;

        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            shaftShell(bp, st, lv.groundY, innerWood, outerBark, floorPat, Palette.SPRUCE_LOG, 12);
            buildPineExterior(bp, lv, st, lv.groundY, si);
            board(bp, st, Palette.SPRUCE_PLANKS, Palette.SNOW_BLOCK, Palette.GOLD, Palette.SPRUCE_LOG);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_3X3));

            if (si == 0) {
                // Stage 1: Giant Star perched above the jump-off + concentric snow-rimmed branch rings + bauble clusters
                Decor.star(bp, st.cx, st.wallTop() + 2, st.cz + st.h + 1, new String[]{
                        "....X....", "....O....", "...XOX...", "XXXXOXXXX", ".XXXOXXX.", "..XXOXX..", ".XXX.XXX.", "XX.....XX"});
                int y1 = st.ledgeY - 26;
                ringLayer(part, st, y1, 9.2, 4.2, 2, Math.PI * 0.5, 0.55, branchPat, Palette.SNOW_BLOCK);
                // Capped bauble clusters hanging directly under solid boughs
                hangBaubleUnder(part, st, -6, 0, y1 - 1, 2, Material.RED_CONCRETE);
                hangBaubleUnder(part, st, 6, 0, y1 - 1, 2, Material.GOLD_BLOCK);
                layers.add(new LayerSpec("Upper Pine Ring & Baubles", y1, y1 - 4, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 64;
                // Center snow-capped bough hub with wide outer moat
                floatingIsland(part, st.cx, y2, st.cz + 1, 4.2, 3, branchPat, Pattern.of(Palette.SPRUCE_WOOD), Palette.SNOW_BLOCK);
                hangBaubleUnder(part, st, 0, 1, y2 - 3, 2, Material.LIGHT_BLUE_CONCRETE);
                layers.add(new LayerSpec("Central Pine Hub", y2, y2 - 6, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 104;
                ringLayer(part, st, y3, 9.4, 4.5, 2, 0.0, 0.60, branchPat, Palette.SNOW_BLOCK);
                layers.add(new LayerSpec("Lower Branch Ring", y3, y3 - 1, OpeningSpec.OPEN_3X3));
            } else if (si == 1) {
                // Stage 2: Rotating branch rings + twin suspended bauble clusters
                int y1 = st.ledgeY - 26;
                ringLayer(part, st, y1, 9.4, 4.4, 2, 0.0, 0.58, branchPat, Palette.SNOW_BLOCK);
                layers.add(new LayerSpec("East-West Boughs", y1, y1 - 1, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 68;
                floatingIsland(part, st.cx - 4, y2, st.cz - 2, 3.2, 3, Pattern.of(Palette.RED), Pattern.of(Palette.RED_WOOL), Palette.GOLD);
                floatingIsland(part, st.cx + 4, y2, st.cz + 3, 3.2, 3, Pattern.of(Palette.GOLD), Pattern.of(Palette.OCHRE_FROGLIGHT), Palette.WHITE);
                layers.add(new LayerSpec("Giant Bauble Pair", y2, y2 - 3, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 112;
                ringLayer(part, st, y3, 9.4, 4.4, 2, Math.PI * 0.5, 0.58, branchPat, Palette.SNOW_BLOCK);
                layers.add(new LayerSpec("Deep Pine Ring", y3, y3 - 1, OpeningSpec.OPEN_3X3));
            } else {
                // Stage 3: Deep Roots — wooden root arches + broad evergreen rings
                int y1 = st.ledgeY - 28;
                ringLayer(part, st, y1, 9.4, 4.6, 4, Math.PI * 0.25, 0.38, branchPat, Palette.SNOW_BLOCK);
                layers.add(new LayerSpec("Four-Gap Pine Crown", y1, y1 - 1, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 72;
                beam(part, st, true, -1, 3, y2 - 2, 3, Pattern.of(Palette.SPRUCE_LOG), Palette.SNOW_BLOCK);
                layers.add(new LayerSpec("Great Root Beam", y2, y2 - 2, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 118;
                ringLayer(part, st, y3, 9.4, 4.6, 2, 0.0, 0.62, Pattern.of(Palette.SPRUCE_WOOD), Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Hollow Root Ring", y3, y3 - 1, OpeningSpec.OPEN_3X3));
            }

            mergeInterior(bp, part, st);
            pool(bp, st, (x, z) -> Shapes.inCircle(x, z, 6.8), b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.OCHRE_FROGLIGHT, Palette.SNOW_BLOCK, fin);
            shaftLights(bp, st, 13);
            layers.add(new LayerSpec("Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    private static void hangBaubleUnder(Blueprint part, Stage st, int lx, int lz, int underY, int r, Material mat) {
        BlockData d = b(mat);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++)
                for (int dy = 0; dy <= r; dy++) {
                    if (dx * dx + dz * dz + (dy - r * 0.5) * (dy - r * 0.5) <= r * r + 0.4) {
                        // Only place where directly capped above so zero stray exposed ledges
                        if (part.solid(st.cx + lx + dx, underY, st.cz + lz + dz)) {
                            part.set(st.cx + lx + dx, underY - 1 - dy, st.cz + lz + dz,
                                    dy == 0 ? Palette.GOLD : d);
                        }
                    }
                }
    }

    /** Conical evergreen bough tiers wrapping the outside of each Frosted Pines tower (never intruding into any shaft). */
    private static void buildPineExterior(Blueprint bp, Level lv, Stage st, int groundY, int stageIdx) {
        int top = st.wallTop();
        int startY = groundY + 4;
        for (int y = startY; y <= top + 14; y += 9) {
            double t = (y - startY) / (double) Math.max(1, (top + 14) - startY);
            int reach = Math.max(2, (int) Math.round((1.0 - t * 0.72) * 8.5));
            int h = st.h + 2;
            for (int lx = -h - reach; lx <= h + reach; lx++) {
                for (int lz = -h - reach; lz <= h + reach; lz++) {
                    int ring = Math.max(Math.abs(lx), Math.abs(lz));
                    if (ring <= h) continue;
                    int wx = st.cx + lx, wz = st.cz + lz;
                    if (inAnyStageFootprint(lv, wx, wz)) continue;
                    int out = ring - h;
                    double rad = Math.hypot(lx, lz);
                    if (rad > h + reach + 1.5) continue;
                    int yy = y - out / 2;
                    if (yy < groundY + 1) continue;
                    double n = cluster(110 + stageIdx, wx, yy, wz, 4.0);
                    BlockData leaf = n < 0.3 ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES;
                    bp.set(wx, yy, wz, leaf);
                    if (out == reach - 1 && Math.floorMod(lx + lz, 5) == 0) {
                        bp.set(wx, yy - 1, wz, Palette.HANGING_LANTERN);
                    }
                    if (n > 0.45 && !bp.solid(wx, yy + 1, wz)) {
                        bp.set(wx, yy + 1, wz, Palette.snowLayer(out < reach - 1 ? 2 : 1));
                    }
                }
            }
        }
        // Tapered evergreen peak crown above wallTop (ring-open at top so daylight streams into shaft)
        for (int dy = 1; dy <= 10; dy++) {
            double rOut = st.h + 3 - dy * 0.45;
            double rIn = st.h + 0.5;
            if (rOut > rIn) Shapes.ring(bp, st.cx, top + dy, st.cz, rOut, rIn, Palette.SPRUCE_LEAVES);
        }
    }

    private static boolean inAnyStageFootprint(Level lv, int wx, int wz) {
        for (Stage o : lv.stages) {
            if (Math.abs(wx - o.cx) <= o.h + 1 && Math.abs(wz - o.cz) <= o.h + 1) return true;
        }
        return false;
    }

    // =====================================================================================
    // Map 2: Peppermint Factory (easy) — Candy pipes, giant peppermint wheels, candy vat
    // =====================================================================================

    static List<List<LayerSpec>> peppermint(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        Pattern innerWall = (x, y, z) -> {
            double c = cluster(201, x, y, z, 5.0);
            return c < 0.25 ? CALCITE : c < 0.72 ? Palette.WHITE_TERRACOTTA : LIGHT_GRAY_TERRACOTTA;
        };
        Pattern outerBrick = (x, y, z) -> {
            if (Math.floorMod(y, 14) == 0) return SMOOTH_QUARTZ;
            double c = cluster(202, x, y, z, 4.0);
            return c < 0.22 ? RED_TERRACOTTA : Palette.BRICKS;
        };
        Pattern pipePat = (x, y, z) -> Math.floorMod(Math.floorDiv(x + y + z, 2), 2) == 0 ? Palette.RED : Palette.WHITE;
        Pattern floorPat = (x, y, z) -> Math.floorMod(x + z, 2) == 0 ? Palette.WHITE_TERRACOTTA : CALCITE;

        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            shaftShell(bp, st, lv.groundY, innerWall, outerBrick, floorPat, CUT_COPPER, 14);
            buildFactoryExterior(bp, st, lv.groundY, si);
            board(bp, st, Palette.RED, Palette.WHITE, Palette.GOLD, CUT_COPPER);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_3X3));

            if (si == 0) {
                // Stage 1: Alternating 90-degree candy-cane pipes + giant peppermint wheel
                int y1 = st.ledgeY - 26;
                beam(part, st, true, -2, 3, y1 - 2, 3, pipePat, CUT_COPPER);
                layers.add(new LayerSpec("E-W Candy Pipe", y1, y1 - 2, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 64;
                beam(part, st, false, -1, 3, y2 - 2, 3, pipePat, CUT_COPPER);
                layers.add(new LayerSpec("N-S Candy Pipe", y2, y2 - 2, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 104;
                peppermintDisc(part, st.cx, y3 - 1, st.cz + 1, 4.5);
                layers.add(new LayerSpec("Giant Peppermint Wheel", y3, y3 - 1, OpeningSpec.OPEN_3X3));
            } else if (si == 1) {
                // Stage 2: Twin crossbeams switching 90 deg + twin peppermint wheels
                int y1 = st.ledgeY - 26;
                beam(part, st, true, -5, 2, y1 - 1, 2, pipePat, null);
                beam(part, st, true, 3, 2, y1 - 1, 2, pipePat, null);
                layers.add(new LayerSpec("Twin E-W Pipes", y1, y1 - 1, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 68;
                beam(part, st, false, -5, 2, y2 - 1, 2, pipePat, null);
                beam(part, st, false, 3, 2, y2 - 1, 2, pipePat, null);
                layers.add(new LayerSpec("Twin N-S Pipes", y2, y2 - 1, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 114;
                peppermintDisc(part, st.cx - 4, y3 - 1, st.cz - 3, 3.2);
                peppermintDisc(part, st.cx + 4, y3 - 1, st.cz + 3, 3.2);
                layers.add(new LayerSpec("Twin Peppermint Wheels", y3, y3 - 1, OpeningSpec.OPEN_3X3));
            } else {
                // Stage 3: Candy Vat — alternating heavy mixer paddles descending into a copper-rimmed candy vat
                int y1 = st.ledgeY - 28;
                beam(part, st, true, -1, 3, y1 - 2, 3, pipePat, Palette.GOLD);
                layers.add(new LayerSpec("Upper Mixer Beam", y1, y1 - 2, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 72;
                beam(part, st, false, -6, 2, y2 - 2, 3, pipePat, CUT_COPPER);
                beam(part, st, false, 4, 2, y2 - 2, 3, pipePat, CUT_COPPER);
                layers.add(new LayerSpec("Dual Vat Pipes", y2, y2 - 2, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 122;
                peppermintDisc(part, st.cx, y3 - 1, st.cz, 4.2);
                beam(part, st, true, -1, 2, y3 - 1, 2, Pattern.of(CUT_COPPER), null);
                layers.add(new LayerSpec("Vat Agitator Wheel", y3, y3 - 1, OpeningSpec.OPEN_3X3));
            }

            mergeInterior(bp, part, st);
            // Copper-rimmed glowing candy vat pool
            pool(bp, st, (x, z) -> Shapes.inCircle(x, z, 6.8), b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.PEARLESCENT_FROGLIGHT, fin ? COPPER : Palette.RED, fin);
            shaftLights(bp, st, 14);
            layers.add(new LayerSpec("Candy Vat Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    static void peppermintDisc(Blueprint bp, int cx, int y, int cz, double r) {
        int ir = (int) Math.ceil(r) + 1;
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                if (!Shapes.inCircle(dx, dz, r)) continue;
                double d = Math.hypot(dx, dz);
                double a = Math.atan2(dz + 0.01, dx + 0.01) + d * 0.55;
                int seg = (int) Math.floor((a + 6 * Math.PI) / (Math.PI / 3));
                BlockData top = d > r - 0.7 ? Palette.RED : d < 1.0 ? Palette.WHITE : (seg % 2 == 0 ? Palette.RED : Palette.WHITE);
                bp.set(cx + dx, y + 1, cz + dz, top);
                bp.set(cx + dx, y, cz + dz, d > r - 0.9 ? Palette.RED : Palette.WHITE_TERRACOTTA);
            }
        }
    }

    private static void buildFactoryExterior(Blueprint bp, Stage st, int groundY, int si) {
        int top = st.wallTop(), h = st.h + 2;
        cornerButtresses(bp, st, groundY, top + 2, CUT_COPPER, Palette.GOLD);
        if (si == 0) {
            // Tall brick smokestack on the SW corner with white glass steam puffs
            int sx = st.cx - h - 1, sz = st.cz + h + 1;
            for (int y = groundY; y <= top + 20; y++) {
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++)
                        if (Math.abs(dx) + Math.abs(dz) <= 3 && (Math.abs(dx) >= 2 || Math.abs(dz) >= 2)) {
                            bp.set(sx + dx, y, sz + dz, y > top + 16 ? POLISHED_BLACKSTONE_BRICKS
                                    : Math.floorMod(y, 6) == 0 ? SMOOTH_QUARTZ : Palette.BRICKS);
                        }
            }
            // Steam puffs drifting up and east
            Shapes.sphere(bp, sx + 1, top + 24, sz, 2.4, WHITE_GLASS, false);
            Shapes.sphere(bp, sx + 5, top + 29, sz - 1, 3.0, WHITE_GLASS, false);
        } else if (si == 1) {
            // Sawtooth factory skylight roofline
            for (int lx = -h; lx <= h; lx++) {
                int step = Math.floorMod(lx + h, 8);
                int ry = top + 1 + Math.min(step, 5);
                for (int lz : new int[]{-h, h}) bp.set(st.cx + lx, ry, st.cz + lz, CUT_COPPER);
            }
        } else {
            // Copper vat dome cap
            domeCap(bp, st, top + 1, 12, Pattern.sprinkle(209, CUT_COPPER, EXPOSED_COPPER, 0.35), Palette.GOLD);
        }
    }

    // =====================================================================================
    // Map 3: Gift Wrap Avalanche (easy) — Mountain of giant presents & huge bow loops
    // =====================================================================================

    static List<List<LayerSpec>> giftwrap(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        BlockData[] boxCols = {b(Material.RED_WOOL), b(Material.GREEN_WOOL), b(Material.BLUE_WOOL)};
        BlockData[] boxDark = {RED_TERRACOTTA, GREEN_TERRACOTTA, BLUE_TERRACOTTA};
        BlockData[] ribCols = {Palette.GOLD, Palette.WHITE_WOOL, Palette.GOLD};

        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            int idx = si;
            Pattern innerWall = (x, y, z) -> {
                if (Math.abs(x - st.cx) <= 1 || Math.abs(z - st.cz) <= 1) return ribCols[idx];
                double c = cluster(301 + idx, x, y, z, 6.0);
                return c < 0.35 ? boxDark[idx] : boxCols[idx];
            };
            Pattern outerWall = (x, y, z) -> {
                if (Math.abs(x - st.cx) <= 2 || Math.abs(z - st.cz) <= 2) return ribCols[idx];
                return Math.floorMod(y / 6 + (x + z) / 6, 2) == 0 ? boxCols[idx] : boxDark[idx];
            };
            shaftShell(bp, st, lv.groundY, innerWall, outerWall, Pattern.of(Palette.WHITE_WOOL), Palette.GOLD, 16);
            buildPresentExterior(bp, st, lv.groundY, ribCols[idx], si);
            board(bp, st, boxCols[idx], Palette.WHITE, Palette.GOLD, Palette.GOLD);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_3X3));

            if (si == 0) {
                // Stage 1: Fall through the loops of a HUGE golden ribbon bow + stacked presents
                int y1 = st.ledgeY - 26;
                // Giant central bow knot + ribbon crossbar leaving two wide bow-loop openings N and S
                beam(part, st, true, -1, 3, y1 - 2, 3, Pattern.of(Palette.GOLD), Palette.OCHRE_FROGLIGHT);
                floatingIsland(part, st.cx, y1 + 1, st.cz, 2.5, 4, Pattern.of(Palette.GOLD), Pattern.of(Palette.GOLD), Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Giant Bow Loops", y1 + 1, y1 - 3, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 68;
                // Giant presents piled in opposing corners leaving wide diagonal alleys
                giftCube(part, st, -8, -7, y2, 6, 7, 6, Material.GREEN_CONCRETE, Material.GOLD_BLOCK);
                giftCube(part, st, 2, 1, y2, 6, 7, 6, Material.BLUE_CONCRETE, Material.WHITE_WOOL);
                layers.add(new LayerSpec("Stacked Presents I", y2, y2 - 6, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 112;
                giftCube(part, st, 2, -7, y3, 6, 7, 6, Material.MAGENTA_CONCRETE, Material.GOLD_BLOCK);
                giftCube(part, st, -8, 1, y3, 6, 7, 6, Material.RED_CONCRETE, Material.WHITE_WOOL);
                layers.add(new LayerSpec("Stacked Presents II", y3, y3 - 6, OpeningSpec.OPEN_3X3));
            } else if (si == 1) {
                // Stage 2: Ribbon crossbeams + staggered present blocks
                int y1 = st.ledgeY - 28;
                giftCube(part, st, -3, -3, y1, 7, 7, 7, Material.RED_CONCRETE, Material.GOLD_BLOCK);
                layers.add(new LayerSpec("Center Colossal Gift", y1, y1 - 6, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 74;
                beam(part, st, false, -1, 3, y2 - 1, 2, Pattern.of(Palette.GOLD), Palette.WHITE);
                giftCube(part, st, -9, 2, y2, 5, 6, 5, Material.LIME_CONCRETE, Material.RED_WOOL);
                giftCube(part, st, 5, -7, y2, 5, 6, 5, Material.PURPLE_CONCRETE, Material.GOLD_BLOCK);
                layers.add(new LayerSpec("Ribbon Beam & Parcels", y2, y2 - 5, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 122;
                giftCube(part, st, -8, -8, y3, 6, 6, 6, Material.LIGHT_BLUE_CONCRETE, Material.WHITE_WOOL);
                giftCube(part, st, 3, 2, y3, 6, 6, 6, Material.YELLOW_CONCRETE, Material.RED_WOOL);
                layers.add(new LayerSpec("Avalanche Base", y3, y3 - 5, OpeningSpec.OPEN_3X3));
            } else {
                // Stage 3: Monument gift stack + crossing ribbons
                int y1 = st.ledgeY - 28;
                giftCube(part, st, -8, -2, y1, 6, 7, 6, Material.RED_CONCRETE, Material.WHITE_WOOL);
                giftCube(part, st, 3, -2, y1, 6, 7, 6, Material.GREEN_CONCRETE, Material.GOLD_BLOCK);
                layers.add(new LayerSpec("Twin Gift Walls", y1, y1 - 6, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 78;
                beam(part, st, true, -1, 3, y2 - 1, 2, Pattern.of(Palette.GOLD), Palette.OCHRE_FROGLIGHT);
                layers.add(new LayerSpec("Golden Ribbon Span", y2, y2 - 1, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 126;
                giftCube(part, st, -3, -3, y3, 7, 7, 7, Material.BLUE_CONCRETE, Material.GOLD_BLOCK);
                layers.add(new LayerSpec("Vault Present", y3, y3 - 6, OpeningSpec.OPEN_3X3));
            }

            mergeInterior(bp, part, st);
            pool(bp, st, (x, z) -> Math.max(Math.abs(x), Math.abs(z)) <= 6, b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.OCHRE_FROGLIGHT, Palette.GOLD, fin);
            shaftLights(bp, st, 14);
            layers.add(new LayerSpec("Ribbon Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    /** Solid wrapped present box inside a shaft from topY downward (capped top, zero stray edges). */
    private static void giftCube(Blueprint part, Stage st, int lx0, int lz0, int topY, int w, int h, int d,
                                 Material box, Material rib) {
        BlockData bMat = b(box), rMat = b(rib);
        int mx = lx0 + w / 2, mz = lz0 + d / 2;
        for (int dx = 0; dx < w; dx++)
            for (int dz = 0; dz < d; dz++)
                for (int dy = 0; dy < h; dy++) {
                    boolean isRib = (lx0 + dx == mx) || (lz0 + dz == mz);
                    part.set(st.cx + lx0 + dx, topY - dy, st.cz + lz0 + dz, isRib ? rMat : bMat);
                }
    }

    /** Giant sweeping 3D ribbon bow crowning each present box exterior. */
    private static void buildPresentExterior(Blueprint bp, Stage st, int groundY, BlockData ribbon, int si) {
        int top = st.wallTop(), r = st.h + 2;
        // Raised gift-box lid lip around the top of the tower
        for (int lx = -r - 1; lx <= r + 1; lx++) {
            for (int lz = -r - 1; lz <= r + 1; lz++) {
                if (Math.max(Math.abs(lx), Math.abs(lz)) == r + 1) {
                    for (int dy = -3; dy <= 0; dy++) {
                        boolean rib = Math.abs(lx) <= 2 || Math.abs(lz) <= 2;
                        bp.set(st.cx + lx, top + dy, st.cz + lz, rib ? ribbon : Palette.WHITE_WOOL);
                    }
                }
            }
        }
        // Sweeping bow arch on the east & west rims (leaves shaft top open for sky)
        if (si == 0 || si == 1) {
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i <= 10; i++) {
                    double t = i / 10.0;
                    int dx = side * (r - 2 + (int) Math.round(Math.sin(t * Math.PI) * 9));
                    int dy = (int) Math.round(Math.sin(t * Math.PI) * 12);
                    for (int dz = -2; dz <= 2; dz++) {
                        bp.set(st.cx + dx, top + 1 + dy, st.cz + dz, ribbon);
                        bp.set(st.cx + dx, top + 2 + dy, st.cz + dz, Palette.OCHRE_FROGLIGHT);
                    }
                }
            }
        }
    }

    // =====================================================================================
    // Map 4: Ornament Ballroom (easy) — Huge glass baubles, chandeliers, mirror-ice floor
    // =====================================================================================

    static List<List<LayerSpec>> chandelier(Blueprint bp, Level lv) {
        List<List<LayerSpec>> out = new ArrayList<>();
        Pattern innerBallroom = (x, y, z) -> {
            double c = cluster(401, x, y, z, 6.0);
            if (Math.floorMod(x + z, 7) == 0) return QUARTZ_PILLAR;
            return c < 0.45 ? SMOOTH_QUARTZ : CALCITE;
        };
        Pattern outerBallroom = (x, y, z) -> {
            if (Math.floorMod(y, 16) == 0) return Palette.GOLD;
            double c = cluster(402, x, y, z, 5.0);
            return c < 0.35 ? OXIDIZED_COPPER : c < 0.75 ? SMOOTH_QUARTZ : CALCITE;
        };
        // Mirror-ice ballroom floor pattern
        Pattern mirrorFloor = (x, y, z) -> Math.floorMod(x / 2 + z / 2, 2) == 0 ? Palette.PACKED_ICE : SMOOTH_QUARTZ;

        for (int si = 0; si < lv.stageCount(); si++) {
            Stage st = lv.stage(si);
            boolean fin = si == lv.stageCount() - 1;
            shaftShell(bp, st, lv.groundY, innerBallroom, outerBallroom, mirrorFloor, Palette.GOLD, 16);
            // Domed opera roof exterior
            domeCap(bp, st, st.wallTop() + 1, 14 + si * 2,
                    Pattern.sprinkle(408 + si, OXIDIZED_COPPER, WEATHERED_COPPER, 0.35), Palette.GOLD);
            cornerButtresses(bp, st, lv.groundY, st.wallTop() + 3, QUARTZ_PILLAR, Palette.GOLD);
            board(bp, st, SMOOTH_QUARTZ, Palette.RED_WOOL, Palette.GOLD, Palette.GOLD);

            Blueprint part = new Blueprint();
            List<LayerSpec> layers = new ArrayList<>();
            layers.add(new LayerSpec("Board", st.ledgeY, st.ledgeY, OpeningSpec.OPEN_3X3));

            if (si == 0) {
                // Stage 1: Tiered Grand Chandelier + hanging glass baubles
                int y1 = st.ledgeY - 28;
                chandelierRing(part, st, 0, 1, y1, 4.2);
                layers.add(new LayerSpec("Grand Crystal Chandelier", y1, y1 - 4, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 72;
                glassBauble(part, st, -5, -3, y2, 3.0, RED_GLASS);
                glassBauble(part, st, 5, 3, y2, 3.0, MAGENTA_GLASS);
                layers.add(new LayerSpec("Crimson & Rose Baubles", y2, y2 - 5, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 114;
                glassBauble(part, st, 5, -4, y3, 2.8, LIME_GLASS);
                glassBauble(part, st, -5, 4, y3, 2.8, ORANGE_GLASS);
                layers.add(new LayerSpec("Emerald & Amber Baubles", y3, y3 - 5, OpeningSpec.OPEN_3X3));
            } else if (si == 1) {
                // Stage 2: Staggered gallery of huge round glass ornaments
                int y1 = st.ledgeY - 28;
                glassBauble(part, st, 0, -1, y1, 3.8, RED_GLASS);
                layers.add(new LayerSpec("Ruby Sphere", y1, y1 - 6, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 76;
                glassBauble(part, st, -5, 0, y2, 3.0, LIGHT_BLUE_GLASS);
                glassBauble(part, st, 5, 0, y2, 3.0, PURPLE_GLASS);
                layers.add(new LayerSpec("Twin Ballroom Ornaments", y2, y2 - 5, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 124;
                chandelierRing(part, st, 0, 0, y3, 4.0);
                layers.add(new LayerSpec("Lower Gilded Chandelier", y3, y3 - 4, OpeningSpec.OPEN_3X3));
            } else {
                // Stage 3: Mirror Hall — three tiered round ornaments down to a gleaming mirror-ice floor
                int y1 = st.ledgeY - 28;
                glassBauble(part, st, -4, -3, y1, 3.2, ORANGE_GLASS);
                glassBauble(part, st, 5, 3, y1, 3.0, RED_GLASS);
                layers.add(new LayerSpec("Upper Glass Orbs", y1, y1 - 5, OpeningSpec.OPEN_3X3));

                int y2 = st.ledgeY - 82;
                chandelierRing(part, st, 0, 0, y2, 4.5);
                layers.add(new LayerSpec("Imperial Chandelier", y2, y2 - 4, OpeningSpec.OPEN_3X3));

                int y3 = st.ledgeY - 134;
                glassBauble(part, st, 4, -4, y3, 3.0, MAGENTA_GLASS);
                glassBauble(part, st, -4, 4, y3, 3.0, LIME_GLASS);
                layers.add(new LayerSpec("Mirror Hall Baubles", y3, y3 - 5, OpeningSpec.OPEN_3X3));
            }

            mergeInterior(bp, part, st);
            pool(bp, st, (x, z) -> Shapes.inCircle(x, z, 6.5), b(Material.LIGHT_BLUE_CONCRETE),
                    Palette.OCHRE_FROGLIGHT, Palette.GOLD, fin);
            shaftLights(bp, st, 14);
            layers.add(new LayerSpec("Mirror Floor Pool", st.poolY + 2, st.poolY, OpeningSpec.OPEN_1X1));
            out.add(layers);
        }
        return out;
    }

    /** Round glowing glass ornament (tapered/capped from top so zero uncapped ledges). */
    private static void glassBauble(Blueprint part, Stage st, int lx, int lz, int topY, double r, BlockData glass) {
        int ir = (int) Math.ceil(r);
        int depth = (int) Math.round(r * 1.6);
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > r) continue;
                part.set(st.cx + lx + dx, topY, st.cz + lz + dz, d < 1.2 ? Palette.GOLD : glass);
                int col = Math.max(1, (int) Math.round(depth * Math.sqrt(Math.max(0.0, 1.0 - (d / (r + 0.3)) * (d / (r + 0.3))))));
                for (int k = 1; k <= col; k++) {
                    boolean core = d < r * 0.45 && k >= 1 && k <= col - 1;
                    part.set(st.cx + lx + dx, topY - k, st.cz + lz + dz, core ? Palette.OCHRE_FROGLIGHT : glass);
                }
            }
        }
    }

    /** Ornate circular gilded chandelier (gold ring + inner lantern spokes, capped downwards). */
    private static void chandelierRing(Blueprint part, Stage st, int lx, int lz, int topY, double r) {
        int ir = (int) Math.ceil(r) + 1;
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d = Math.hypot(dx, dz);
                boolean onRing = d <= r && d >= r - 1.5;
                boolean onSpoke = d <= r && (Math.abs(dx) == 0 || Math.abs(dz) == 0);
                if (!onRing && !onSpoke) continue;
                boolean candle = onRing && Math.floorMod(dx + dz, 2) == 0;
                part.set(st.cx + lx + dx, topY, st.cz + lz + dz, candle ? Palette.OCHRE_FROGLIGHT : Palette.GOLD);
                part.set(st.cx + lx + dx, topY - 1, st.cz + lz + dz, Palette.GOLD);
                if (onRing && candle) {
                    part.set(st.cx + lx + dx, topY - 2, st.cz + lz + dz, END_ROD_DOWN);
                }
            }
        }
    }
}
