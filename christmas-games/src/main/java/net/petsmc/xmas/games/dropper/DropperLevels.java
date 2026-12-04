package net.petsmc.xmas.games.dropper;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The 10 multi-stage Chimney Drop maps (4 easy, 4 medium, 2 hard, 31 stages total).
 * <p>Pure geometry, safe on any thread (no Bukkit block data here). Each map is a composed building
 * cluster housing 3-4 side-by-side vertical shafts arranged compactly in two scenic rows across a
 * sculpted snowy valley (total fall 450-840 blocks per map).
 */
final class DropperLevels {

    static final String EASY = "easy", MEDIUM = "medium", HARD = "hard";

    /** All 10 maps in ladder order (indices 0..9). */
    static final List<Level> LEVELS = buildLevels();

    private static List<Level> buildLevels() {
        List<Level> list = new ArrayList<>(10);
        // Row 1 (south/front crescent, z ~ 0..6, ground y 10..12)
        list.add(level3(0, "pines", EASY, -144, 0, 12, 10,
                new int[]{-12, -12, 126, -14}, new int[]{14, -12, 104, -46}, new int[]{-12, 14, 112, -48},
                false, false));
        list.add(level3(1, "peppermint", EASY, -72, 4, 11, 10,
                new int[]{-12, -12, 108, -37}, new int[]{14, -12, 118, -37}, new int[]{-12, 14, 122, -48},
                false, false));
        list.add(level3(2, "giftwrap", EASY, 0, 6, 10, 10,
                new int[]{-12, -12, 114, -36}, new int[]{14, -12, 128, -37}, new int[]{-12, 14, 127, -48},
                false, false));
        list.add(level3(3, "chandelier", EASY, 72, 4, 11, 10,
                new int[]{-12, -12, 118, -37}, new int[]{14, -12, 132, -38}, new int[]{-12, 14, 137, -48},
                false, false));
        list.add(level3(4, "gingerbread", MEDIUM, 144, 0, 12, 9,
                new int[]{-11, -11, 148, -27}, new int[]{13, -11, 152, -38}, new int[]{-11, 13, 162, -48},
                false, false));

        // Row 2 (north/back hills, z ~ -84..-90, ground y 20..24)
        list.add(level3(5, "workshop", MEDIUM, -144, -84, 20, 9,
                new int[]{-11, -11, 150, -30}, new int[]{13, -11, 157, -38}, new int[]{-11, 13, 167, -48},
                false, false));
        list.add(level3(6, "icecave", MEDIUM, -72, -88, 22, 9,
                new int[]{-11, -11, 155, -30}, new int[]{13, -11, 162, -38}, new int[]{-11, 13, 172, -48},
                false, false));
        list.add(level3(7, "stables", MEDIUM, 0, -90, 20, 9,
                new int[]{-11, -11, 150, -30}, new int[]{13, -11, 162, -38}, new int[]{-11, 13, 172, -48},
                false, true)); // stage index 1 (stage 2) is roofed dark hayloft
        list.add(level3(8, "aurora", HARD, 72, -88, 22, 8,
                new int[]{-10, -10, 175, -35}, new int[]{12, -10, 190, -40}, new int[]{-10, 12, 202, -48},
                true, false));
        list.add(level4(9, "chimney", HARD, 144, -84, 24, 8,
                new int[]{-11, -11, 155, -25}, new int[]{11, -11, 170, -30},
                new int[]{-11, 11, 182, -38}, new int[]{11, 11, 192, -48}));
        return List.copyOf(list);
    }

    private static Level level3(int idx, String key, String diff, int mx, int mz, int groundY, int h,
                                int[] s0, int[] s1, int[] s2, boolean night, boolean roofStage1) {
        List<Stage> stages = List.of(
                new Stage(idx, 0, key, mx + s0[0], mz + s0[1], h, s0[2], s0[3], diff, night, false),
                new Stage(idx, 1, key, mx + s1[0], mz + s1[1], h, s1[2], s1[3], diff, night, roofStage1),
                new Stage(idx, 2, key, mx + s2[0], mz + s2[1], h, s2[2], s2[3], diff, night, false));
        return new Level(idx, key, diff, mx, mz, groundY, stages);
    }

    private static Level level4(int idx, String key, String diff, int mx, int mz, int groundY, int h,
                                int[] s0, int[] s1, int[] s2, int[] s3) {
        List<Stage> stages = List.of(
                new Stage(idx, 0, key, mx + s0[0], mz + s0[1], h, s0[2], s0[3], diff, false, false),
                new Stage(idx, 1, key, mx + s1[0], mz + s1[1], h, s1[2], s1[3], diff, false, false),
                new Stage(idx, 2, key, mx + s2[0], mz + s2[1], h, s2[2], s2[3], diff, false, false),
                new Stage(idx, 3, key, mx + s3[0], mz + s3[1], h, s3[2], s3[3], diff, false, false));
        return new Level(idx, key, diff, mx, mz, groundY, stages);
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

    /** Panoramic visit viewpoint south of the frozen lake framing all 10 maps and the mountain backdrop. */
    static Location visitLocation(World w) {
        return new Location(w, 0.5, 122.0, 146.5, 180f, 15f);
    }

    /** Grand finish balcony on the south crown of Map 10 (Santa's Last Chimney), overlooking the valley. */
    static Location finishSpot(World w) {
        Stage last = LEVELS.get(LEVELS.size() - 1).lastStage();
        return new Location(w, last.cx + 0.5, last.wallTop() + 1.0, last.cz + last.h + 4.5, 180f, -6f);
    }

    private DropperLevels() {
    }

    /** One themed dropper map (2-4 vertical stages sharing one landmark building cluster). */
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

    /** One vertical shaft stage inside a map. All fields are final and thread-safe. */
    static final class Stage {
        /** Half-width of the diving board: local x -1..1 (3 wide). */
        static final int BOARD_HALF = 1;

        final int levelIndex;
        final int stageIndex;
        final String levelKey;
        final int cx, cz, h;
        /** Top block y of the diving board (player stands at ledgeY + 1). */
        final int ledgeY;
        /** Top water block y of this stage's landing pool (water fills poolY-3 .. poolY). */
        final int poolY;
        final String difficulty;
        /** True when this stage sets per-player midnight sky (aurora). */
        final boolean nightSky;
        /** True when this stage is roofed over for dark-section lantern play (stables stage 2). */
        final boolean roofed;
        /** Local z of the board's last (southmost) block. */
        final int boardTip;
        /** Precomputed minimum honest fall time in ms (anti-fast-fall check). */
        final long minFallMs;

        Stage(int levelIndex, int stageIndex, String levelKey, int cx, int cz, int h,
              int ledgeY, int poolY, String difficulty, boolean nightSky, boolean roofed) {
            this.levelIndex = levelIndex;
            this.stageIndex = stageIndex;
            this.levelKey = levelKey;
            this.cx = cx;
            this.cz = cz;
            this.h = h;
            this.ledgeY = ledgeY;
            this.poolY = poolY;
            this.difficulty = difficulty;
            this.nightSky = nightSky;
            this.roofed = roofed;
            this.boardTip = -h + 4; // 5 blocks into shaft (-h .. -h+4)
            int ticks = DropperFairness.ticksTo(ledgeY + 1.0, poolY + 1.0)
                    - DropperFairness.ticksTo(ledgeY + 1.0, ledgeY + 0.4);
            this.minFallMs = (long) (Math.max(0, ticks) * 50L * 0.68);
        }

        String id() {
            return levelKey + "#" + (stageIndex + 1);
        }

        int fallHeight() {
            return ledgeY - poolY;
        }

        int wallTop() {
            return ledgeY + 8;
        }

        /** Spawn on the board root facing south down the shaft. */
        Location boardSpawn(World w) {
            return new Location(w, cx + 0.5, ledgeY + 1.0, cz - h + 0.5, 0f, 38f);
        }

        /** Floating TextDisplay sign in front of the board. */
        Location signAt(World w) {
            return new Location(w, cx + 0.5, ledgeY + 3.2, cz - h + 4.5);
        }

        /** True on the board or its 1-block north alcove (never counts as a splat). */
        boolean onLedge(double x, double y, double z) {
            double lx = x - cx, lz = z - cz;
            if (y < ledgeY + 0.9 || y > ledgeY + 6.0) return false;
            return lx > -BOARD_HALF - 1.0 && lx < BOARD_HALF + 2.0
                    && lz >= -h - 2.2 && lz < boardTip + 2.0;
        }

        /** True anywhere inside this stage's shaft interior or start alcove. */
        boolean inBounds(double x, double y, double z) {
            double lx = x - cx, lz = z - cz;
            if (y < poolY - 6 || y > ledgeY + 18) return false;
            boolean shaft = lx > -h - 0.6 && lx < h + 1.6 && lz > -h - 0.6 && lz < h + 1.6;
            boolean alcove = y > ledgeY - 1.0 && lx > -BOARD_HALF - 1.6 && lx < BOARD_HALF + 2.6
                    && lz > -h - 2.6 && lz < -h + 0.5;
            return shaft || alcove;
        }

        /** True once feet drop clearly below the diving board. */
        boolean dropped(double y) {
            return y < ledgeY + 0.4;
        }

        /** True inside the landing pool zone (water check is done by the caller). */
        boolean inPoolZone(double x, double y, double z) {
            double lx = x - cx, lz = z - cz;
            return y < poolY + 2.6 && lx > -h - 0.6 && lx < h + 1.6 && lz > -h - 0.6 && lz < h + 1.6;
        }
    }
}
