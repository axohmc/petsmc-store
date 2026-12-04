package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Connect;
import net.petsmc.xmas.games.dropper.DropperFairness.LayerSpec;
import net.petsmc.xmas.games.dropper.DropperLevels.Level;
import net.petsmc.xmas.games.dropper.DropperLevels.Stage;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Coordinates the full 10-map Chimney Drop world build (runs off the main thread):
 * composed snowy valley + frozen lake + alpine mountains, 10 distinct landmark building clusters
 * (31 vertical stages), connected-block finishing via {@link Connect#finish}, and strict per-stage
 * fairness verification via {@link DropperFairness#verify}.
 */
final class DropperMap {

    private DropperMap() {
    }

    /** Builds the complete Chimney Drop world, populating fairness results and per-map block counts. */
    static Blueprint build(List<DropperFairness.Result> results, Map<String, Integer> blockCounts) {
        Blueprint bp = new Blueprint(2_200_000);

        int beforeTerrain = bp.count();
        DropperKit.valleyAndMountains(bp);
        if (blockCounts != null) blockCounts.put("valley+mountains", bp.count() - beforeTerrain);

        for (Level lv : DropperLevels.LEVELS) {
            int before = bp.count();
            List<List<LayerSpec>> stageLayers = switch (lv.key) {
                case "pines" -> DropperEasyMaps.pines(bp, lv);
                case "peppermint" -> DropperEasyMaps.peppermint(bp, lv);
                case "giftwrap" -> DropperEasyMaps.giftwrap(bp, lv);
                case "chandelier" -> DropperEasyMaps.chandelier(bp, lv);
                case "gingerbread" -> DropperMedMaps.gingerbread(bp, lv);
                case "workshop" -> DropperMedMaps.workshop(bp, lv);
                case "icecave" -> DropperMedMaps.icecave(bp, lv);
                case "stables" -> DropperMedMaps.stables(bp, lv);
                case "aurora" -> DropperHardMaps.aurora(bp, lv);
                case "chimney" -> DropperHardMaps.chimney(bp, lv);
                default -> throw new IllegalStateException("Unhandled dropper map key: " + lv.key);
            };
            if (blockCounts != null) blockCounts.put(lv.key, bp.count() - before);
            if (stageLayers.size() != lv.stageCount()) {
                throw new IllegalStateException("Map " + lv.key + " returned " + stageLayers.size()
                        + " stage specs, expected " + lv.stageCount());
            }
            for (int si = 0; si < lv.stageCount(); si++) {
                Stage st = lv.stage(si);
                results.add(DropperFairness.verify(bp, st, stageLayers.get(si)));
            }
        }

        // Compute explicit vanilla connection states for fences, panes, walls and stair corners
        Connect.finish(bp);
        return bp;
    }

    /** Convenience overload when caller doesn't need per-map counts. */
    static Blueprint build(List<DropperFairness.Result> results) {
        return build(results, new LinkedHashMap<>());
    }
}
