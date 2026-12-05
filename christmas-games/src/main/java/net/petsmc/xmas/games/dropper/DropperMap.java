package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Connect;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.build.Shapes;
import net.petsmc.xmas.games.dropper.DropperLevels.Level;
import net.petsmc.xmas.games.dropper.DropperLevels.Stage;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.List;
import java.util.Map;

/**
 * Builds the 10 Christmas-themed King Of Dropper shafts off-thread into a single Blueprint,
 * framed by a snowy North Pole valley &amp; finish balcony, then verifies 3D fall reachability for
 * every shaft and resolves all connected fences/panes/walls/stairs via {@link Connect#finish}.
 */
final class DropperMap {

    private DropperMap() {
    }

    static Blueprint build(List<DropperFairness.Result> results, Map<String, Integer> blockCounts) {
        Blueprint bp = new Blueprint(680_000);

        // 1. Sculpted snowy North Pole valley floor around the 5x2 tower layout (kept lightweight & fast)
        int beforeValley = bp.count();
        buildValleyBase(bp);
        blockCounts.put("valley", bp.count() - beforeValley);

        // 2. Load all 10 Christmas-themed 39x236x39 shafts directly from .xdrop resources
        for (Level lv : DropperLevels.LEVELS) {
            Stage st = lv.firstStage();
            int before = bp.count();
            DropperXdrop.loadInto(bp, lv.key, st.originX(), DropperLevels.BASE_Y, st.originZ());
            // Snow-capped decorative crown ring around top rim of each tower
            crownRim(bp, st);
            // Finish balcony on Map 10 (Aurora)
            if (lv.index == DropperLevels.count() - 1) finishBalcony(bp, st);
            blockCounts.put(lv.key, bp.count() - before);
        }

        // 3. Finish all fences, glass panes, iron bars, walls, and stair corners
        Connect.finish(bp);

        // 4. Verify 3D falling reachability on every shaft against the actual Blueprint!
        for (Level lv : DropperLevels.LEVELS) {
            Stage st = lv.firstStage();
            results.add(DropperFairness.checkXdrop(bp, st));
        }

        return bp;
    }

    private static void buildValleyBase(Blueprint bp) {
        BlockData moss = Palette.of(Material.MOSS_BLOCK);
        BlockData greenTerr = Palette.of(Material.GREEN_TERRACOTTA);
        BlockData snow = Palette.SNOW_BLOCK;
        BlockData ice = Palette.PACKED_ICE;
        BlockData blueIce = Palette.BLUE_ICE;
        int baseY = DropperLevels.BASE_Y;
        // Compact valley bed covering x -142..142, z -64..70 at baseY..baseY+3, plus frozen lake south of Row 1
        for (int x = -142; x <= 142; x++) {
            for (int z = -64; z <= 70; z++) {
                // Don't overwrite inside any shaft footprint (shafts paste right after anyway, keep hollow)
                if (inAnyShaft(x, z)) continue;
                boolean lake = z >= 52 && Math.abs(x) <= 75;
                if (lake) {
                    bp.set(x, baseY, z, (Math.abs(x + z) % 5 == 0) ? blueIce : ice);
                } else {
                    double n = Shapes.noise2(901, x, z, 14.0);
                    int h = baseY + (int) Math.round(n * 3.0);
                    bp.set(x, h, z, (n > 0.78) ? snow : (n > 0.42 ? moss : greenTerr));
                }
            }
        }
    }

    private static boolean inAnyShaft(int x, int z) {
        for (Level lv : DropperLevels.LEVELS) {
            Stage st = lv.firstStage();
            if (x >= st.originX() && x <= st.originX() + 38 && z >= st.originZ() && z <= st.originZ() + 38) {
                return true;
            }
        }
        return false;
    }

    private static void crownRim(Blueprint bp, Stage st) {
        int yTop = st.wallTop() - 2;
        int x0 = st.originX(), z0 = st.originZ();
        for (int dx = 0; dx < 39; dx++) {
            for (int dz = 0; dz < 39; dz++) {
                double d = Math.hypot(dx - 19.0, dz - 19.0);
                if (d >= 18.2 && d <= 20.2) {
                    bp.set(x0 + dx, yTop, z0 + dz, ((dx + dz) % 5 == 0) ? Palette.GOLD : Palette.DARK_OAK_PLANKS);
                    if ((dx + dz) % 7 == 0) bp.set(x0 + dx, yTop + 1, z0 + dz, Palette.LANTERN);
                }
            }
        }
    }

    private static void finishBalcony(Blueprint bp, Stage st) {
        int y = st.wallTop();
        int cx = st.cx, cz = st.cz + st.h + 4;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean rim = Math.abs(dx) == 5 || Math.abs(dz) == 3;
                bp.set(cx + dx, y, cz + dz, rim ? Palette.DARK_OAK_PLANKS : Palette.SPRUCE_PLANKS);
                if (rim) {
                    bp.set(cx + dx, y + 1, cz + dz, Palette.of("spruce_fence"));
                    if (Math.abs(dx) == 5 && Math.abs(dz) == 3) bp.set(cx + dx, y + 2, cz + dz, Palette.LANTERN);
                }
            }
        }
    }
}
