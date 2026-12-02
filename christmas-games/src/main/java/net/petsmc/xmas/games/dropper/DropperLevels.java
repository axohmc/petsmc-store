package net.petsmc.xmas.games.dropper;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.List;

/**
 * The five Chimney Drop levels: pure geometry, safe on any thread (no Bukkit block data here).
 * <p>Every level is its own enclosed square shaft in the dropper world, side by side along +X
 * ({@link #SPACING} blocks apart). Local coordinates are relative to the shaft centre (cx, cz):
 * the interior is the blocks {@code -h..h} on both axes (the outermost ring {@code |l| == h} is the
 * "margin" where wall decor may stick out; the fairness check treats it as solid), the walls are the
 * rings {@code h+1} (inner face) and {@code h+2} (outer face).
 * <ul>
 *   <li>The start room sits outside the north wall (local z {@code -h-3 .. -h-8}), its floor at
 *       {@link Level#ledgeY}. A doorway leads onto the diving board: 3 wide (local x -1..1) from the
 *       wall to local z {@link Level#BOARD_TIP}. Players stand at {@code ledgeY + 1}.</li>
 *   <li>The landing pool's top water block is at {@link #WATER_TOP} in every shaft; the floor around
 *       it is flush with the water surface, so landing anywhere but the water is a splat.</li>
 * </ul>
 */
final class DropperLevels {

    /** Top water block of every landing pool (the surface is at about WATER_TOP + 0.9). */
    static final int WATER_TOP = 6;
    /** Distance between shaft centres along X. */
    static final int SPACING = 48;

    static final String EASY = "easy", MEDIUM = "medium", HARD = "hard";

    /** Level 1..5 (index 0..4). Heights = fall from the board to the water (90-140 as specced). */
    static final List<Level> LEVELS = List.of(
            new Level(0, "candy", 0, 9, 95, 3, EASY),
            new Level(1, "ornament", SPACING, 9, 105, 3, EASY),
            new Level(2, "gingerbread", 2 * SPACING, 9, 115, 2, MEDIUM),
            new Level(3, "presents", 3 * SPACING, 9, 120, 2, MEDIUM),
            new Level(4, "chimney", 4 * SPACING, 7, 130, 2, HARD));

    static int count() {
        return LEVELS.size();
    }

    static Level get(int i) {
        return LEVELS.get(Math.max(0, Math.min(LEVELS.size() - 1, i)));
    }

    private DropperLevels() {
    }

    /** One shaft. All fields are final; the object is shared by the async build and the main thread. */
    static final class Level {
        /** Local z of the board's last block (the board runs from the wall to here). */
        static final int BOARD_TIP = -2;
        /** Board half width: local x -1..1. */
        static final int BOARD_HALF = 1;
        /** Start room interior: local x -ROOM_HALF..ROOM_HALF. */
        static final int ROOM_HALF = 4;

        final int index;
        /** Message key part: dropper.level-names.&lt;key&gt;. */
        final String key;
        final int cx, cz, h, height;
        /** Smallest hole edge (blocks) along the guaranteed path: 3 on easy levels, 2 otherwise. */
        final int minHole;
        final String difficulty;
        /** y of the board blocks and the start room floor. */
        final int ledgeY;

        Level(int index, String key, int cx, int h, int height, int minHole, String difficulty) {
            this.index = index;
            this.key = key;
            this.cx = cx;
            this.cz = 0;
            this.h = h;
            this.height = height;
            this.minHole = minHole;
            this.difficulty = difficulty;
            this.ledgeY = WATER_TOP + height;
        }

        /** Last y of the shaft walls (the crown sits on top). */
        int wallTop() {
            return ledgeY + 9;
        }

        /** Start room interior, nearest row to the shaft (local z). */
        int roomNear() {
            return -h - 3;
        }

        /** Start room interior, back row (local z). */
        int roomBack() {
            return -h - 8;
        }

        /** Where a player starts this level: in the start room, facing the shaft (south). */
        Location spawn(World w) {
            return new Location(w, cx + 0.5, ledgeY + 1, cz + roomNear() - 1 + 0.5, 0f, 20f);
        }

        /**
         * On the board root, just inside the doorway, facing down the board (south) and looking down
         * the shaft. Used once the clock runs (next level, splats), so no running time is spent walking
         * through the start room.
         */
        Location boardSpawn(World w) {
            return new Location(w, cx + 0.5, ledgeY + 1, cz - h + 0.5, 0f, 35f);
        }

        /**
         * The finish balcony on the south face of this tower's crown (built for the last level only):
         * feet on the balcony floor, facing out over the village.
         */
        Location finishSpot(World w) {
            return new Location(w, cx + 0.5, wallTop() + 1, cz + h + 4.5, 0f, -12f);
        }

        /** Above the board root: where the level sign floats. */
        Location signAt(World w) {
            return new Location(w, cx + 0.5, ledgeY + 3.1, cz - h + 3.5);
        }

        /**
         * True on the start room floor, in the doorway or on the board (a player standing there is
         * not "landing"). Around the board a whole block of slack is allowed: the client still reports
         * "on ground" for the tick in which it walks past the edge (vertical collision is resolved
         * before the sideways move), and nothing else in the shaft is at board height.
         */
        boolean onLedge(double x, double y, double z) {
            double lx = x - cx, lz = z - cz;
            if (y < ledgeY + 0.9 || y > ledgeY + 6) return false;
            boolean board = lx > -BOARD_HALF - 1.0 && lx < BOARD_HALF + 2.0
                    && lz >= -h - 2 && lz < BOARD_TIP + 2.0;
            boolean room = lx > -ROOM_HALF - 0.5 && lx < ROOM_HALF + 1.5
                    && lz > roomBack() - 0.5 && lz < -h + 0.01;
            return board || room;
        }

        /** True anywhere a player of this level may legally be (the shaft interior or the start room). */
        boolean inBounds(double x, double y, double z) {
            double lx = x - cx, lz = z - cz;
            if (y < WATER_TOP - 6 || y > ledgeY + 18) return false;
            boolean shaft = lx > -h - 0.6 && lx < h + 1.6 && lz > -h - 0.6 && lz < h + 1.6;
            boolean room = y > ledgeY - 1 && lx > -ROOM_HALF - 0.6 && lx < ROOM_HALF + 1.6
                    && lz > roomBack() - 0.6 && lz < -h + 0.5;
            return shaft || room;
        }

        /** True once the player's feet are clearly below the board: they have jumped. */
        boolean dropped(double y) {
            return y < ledgeY + 0.4;
        }

        /** True in this level's pool (water check is done by the caller). */
        boolean inPoolZone(double x, double y, double z) {
            double lx = x - cx, lz = z - cz;
            return y < WATER_TOP + 2.5 && lx > -h - 0.6 && lx < h + 1.6 && lz > -h - 0.6 && lz < h + 1.6;
        }
    }
}
