package net.petsmc.xmas.games.dropper;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 10 full-height (211-230 block) Christmas-themed dropper maps adapted from The King Of Dropper
 * (4 easy, 4 medium, 2 hard), arranged in a compact 5x2 snowy North Pole valley.
 */
final class DropperLevels {

    static final String EASY = "easy", MEDIUM = "medium", HARD = "hard";
    /** Half-width of each 39x39 shaft (originX = cx - 19, originZ = cz - 19). */
    static final int HALF = 19;
    /** Base Y offset where local ly = 0 is pasted (world Y -58..178, strictly below Minecraft's y=192 cloud layer!). */
    static final int BASE_Y = -58;

    static final List<Level> LEVELS = buildLevels();

    private static List<Level> buildLevels() {
        List<Level> list = new ArrayList<>(10);
        // Row 1 (south row, z = 28): 4 Easy + 1 Medium
        list.add(single(0, "canopy",      EASY,   -112,  28, 6, 9, 231,  2, false));
        list.add(single(1, "hotel",       EASY,    -56,  28, 5, 8, 230,  2, false));
        list.add(single(2, "boulevard",   EASY,      0,  28, 5, 8, 231,  2, false));
        list.add(single(3, "mineshaft",   EASY,     56,  28, 6, 9, 231,  2, false));
        list.add(single(4, "hearth",      MEDIUM,  112,  28, 6, 9, 231,  2, false));
        // Row 2 (north row, z = -34): 3 Medium + 2 Hard
        list.add(single(5, "glacier",     MEDIUM, -112, -34, 5, 8, 231,  2, false));
        list.add(single(6, "ravine",      MEDIUM,  -56, -34, 6, 9, 231, 21, false));
        list.add(single(7, "gingerbread", MEDIUM,    0, -34, 4, 7, 230, 11, false));
        list.add(single(8, "peppermint",  HARD,     56, -34, 4, 7, 230,  6, false));
        list.add(single(9, "aurora",      HARD,    112, -34, 3, 6, 229, 11, true));
        return List.copyOf(list);
    }

    private static Level single(int idx, String key, String diff, int cx, int cz,
                                int spawnLx, int jumpEdge, int ledgeY, int poolY, boolean night) {
        Stage st = new Stage(idx, 0, key, cx, cz, HALF, spawnLx, jumpEdge, BASE_Y + ledgeY, BASE_Y + poolY, diff, night, false);
        return new Level(idx, key, diff, cx, cz, 8, List.of(st));
    }

    static int count() {
        return LEVELS.size();
    }

    static Level get(int i) {
        return LEVELS.get(Math.max(0, Math.min(LEVELS.size() - 1, i)));
    }

    static Level byKey(String key) {
        if (key == null) return null;
        String k = key.toLowerCase(Locale.ROOT);
        for (Level lv : LEVELS) if (lv.key.equals(k)) return lv;
        return null;
    }

    static Level byKeyOrNumber(String arg) {
        if (arg == null) return null;
        Level byK = byKey(arg);
        if (byK != null) return byK;
        try {
            int n = Integer.parseInt(arg);
            if (n >= 1 && n <= LEVELS.size()) return LEVELS.get(n - 1);
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    static List<Level> byDifficulty(String diff) {
        List<Level> out = new ArrayList<>();
        for (Level lv : LEVELS) if (lv.difficulty.equals(diff)) out.add(lv);
        return out;
    }

    static Location visitLocation(World w) {
        return new Location(w, 0.5, BASE_Y + 165.0, 118.5, 180f, 18f);
    }

    static Location finishSpot(World w) {
        Stage last = LEVELS.get(LEVELS.size() - 1).lastStage();
        return new Location(w, last.cx + 0.5, last.wallTop() + 1.0, last.cz + last.h + 4.5, 180f, -6f);
    }

    private DropperLevels() {
    }

    static final class Level {
        final int index;
        final String key;
        final String difficulty;
        final int mx, mz, groundY;
        final List<Stage> stages;

        Level(int index, String key, String difficulty, int mx, int mz, int groundY, List<Stage> stages) {
            this.index = index;
            this.key = key;
            this.difficulty = difficulty;
            this.mx = mx;
            this.mz = mz;
            this.groundY = groundY;
            this.stages = List.copyOf(stages);
        }

        int stageCount() {
            return stages.size();
        }

        Stage stage(int i) {
            return stages.get(Math.max(0, Math.min(stages.size() - 1, i)));
        }

        Stage firstStage() {
            return stages.get(0);
        }

        Stage lastStage() {
            return stages.get(stages.size() - 1);
        }

        int totalFall() {
            int sum = 0;
            for (Stage s : stages) sum += s.fallHeight();
            return sum;
        }
    }

    static final class Stage {
        static final int BOARD_HALF = 2;

        final int levelIndex;
        final int stageIndex;
        final String levelKey;
        final int cx, cz, h;
        /** Local X inside the 39x39 shaft (0..38) of player spawn &amp; diving-board jump edge. */
        final int spawnLx, jumpEdge;
        /** Top block y of the diving board (player stands at ledgeY + 1). */
        final int ledgeY;
        /** Top water block y of this shaft's landing pool. */
        final int poolY;
        final String difficulty;
        final boolean nightSky;
        final boolean roofed;
        final int boardTip;
        final long minFallMs;

        Stage(int levelIndex, int stageIndex, String levelKey, int cx, int cz, int h,
              int spawnLx, int jumpEdge, int ledgeY, int poolY, String difficulty, boolean nightSky, boolean roofed) {
            this.levelIndex = levelIndex;
            this.stageIndex = stageIndex;
            this.levelKey = levelKey;
            this.cx = cx;
            this.cz = cz;
            this.h = h;
            this.spawnLx = spawnLx;
            this.jumpEdge = jumpEdge;
            this.ledgeY = ledgeY;
            this.poolY = poolY;
            this.difficulty = difficulty;
            this.nightSky = nightSky;
            this.roofed = roofed;
            this.boardTip = -h + jumpEdge;
            int ticks = DropperFairness.ticksTo(ledgeY + 1.0, poolY + 1.0)
                    - DropperFairness.ticksTo(ledgeY + 1.0, ledgeY + 0.4);
            this.minFallMs = (long) (Math.max(0, ticks) * 50L * 0.65);
        }

        int originX() {
            return cx - h;
        }

        int originZ() {
            return cz - h;
        }

        String id() {
            return levelKey + "#" + (stageIndex + 1);
        }

        int fallHeight() {
            return ledgeY - poolY;
        }

        int wallTop() {
            return ledgeY + 6;
        }

        /** Spawn on the west diving board facing East (+X, yaw -90) straight down into the shaft. */
        Location boardSpawn(World w) {
            return new Location(w, originX() + spawnLx + 0.5, ledgeY + 1.0, cz + 0.5, -90f, 28f);
        }

        /** Floating TextDisplay sign above the diving-board tip. */
        Location signAt(World w) {
            return new Location(w, originX() + jumpEdge + 2.5, ledgeY + 3.2, cz + 0.5);
        }

        /** True on the west diving board (never counts as a splat). */
        boolean onLedge(double x, double y, double z) {
            double rx = x - originX(), rz = z - originZ();
            if (y < ledgeY + 0.9 || y > ledgeY + 6.0) return false;
            return rx >= -0.5 && rx < jumpEdge + 0.9 && rz >= 16.0 && rz <= 23.0;
        }

        /** True anywhere inside this 39x39 shaft interior. */
        boolean inBounds(double x, double y, double z) {
            double lx = x - cx, lz = z - cz;
            if (y < poolY - 6 || y > ledgeY + 16) return false;
            return lx > -h - 1.5 && lx < h + 1.5 && lz > -h - 1.5 && lz < h + 1.5;
        }

        boolean dropped(double y) {
            return y < ledgeY + 0.4;
        }

        boolean inPoolZone(double x, double y, double z) {
            double lx = x - cx, lz = z - cz;
            return y < poolY + 3.2 && lx > -h - 0.6 && lx < h + 1.6 && lz > -h - 0.6 && lz < h + 1.6;
        }
    }
}
