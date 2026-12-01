package net.petsmc.xmas.build;

import org.bukkit.block.BlockFace;

/**
 * The four horizontal directions with offsets, yaw and rotation helpers.
 * Minecraft axes: north = -Z, south = +Z, east = +X, west = -X. Yaw: south 0, west 90, north 180, east -90.
 */
public enum Dir {
    NORTH(0, -1, 180f, BlockFace.NORTH),
    EAST(1, 0, -90f, BlockFace.EAST),
    SOUTH(0, 1, 0f, BlockFace.SOUTH),
    WEST(-1, 0, 90f, BlockFace.WEST);

    /** Shorter aliases. */
    public static final Dir N = NORTH, E = EAST, S = SOUTH, W = WEST;

    /** Step along X for one block forward. */
    public final int dx;
    /** Step along Z for one block forward. */
    public final int dz;
    /** Yaw a player/entity looking this way has. */
    public final float yaw;
    /** The matching block face. */
    public final BlockFace face;

    Dir(int dx, int dz, float yaw, BlockFace face) {
        this.dx = dx;
        this.dz = dz;
        this.yaw = yaw;
        this.face = face;
    }

    /** Turned 90 degrees clockwise (seen from above): N → E → S → W. */
    public Dir right() {
        return values()[(ordinal() + 1) & 3];
    }

    /** Turned 90 degrees counter-clockwise. */
    public Dir left() {
        return values()[(ordinal() + 3) & 3];
    }

    /** The opposite direction. */
    public Dir opposite() {
        return values()[(ordinal() + 2) & 3];
    }

    /** Lower-case name as used in block states ("north"). */
    public String state() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Same as {@link #state()}: "north", "east", ... (for block state strings). */
    public String id() {
        return state();
    }

    /** World X of a point {@code forward} blocks ahead and {@code right} blocks to the right of {@code x}. */
    public int x(int x, int forward, int right) {
        return x + localX(right, forward);
    }

    /** World Z of a point {@code forward} blocks ahead and {@code right} blocks to the right of {@code z}. */
    public int z(int z, int forward, int right) {
        return z + localZ(right, forward);
    }

    /** The axis this direction runs along: "x" or "z" (for logs, chains, panes). */
    public String axis() {
        return dx != 0 ? "x" : "z";
    }

    /** True for EAST/WEST. */
    public boolean alongX() {
        return dx != 0;
    }

    /**
     * World X offset of a local position: {@code right} blocks to this direction's right and
     * {@code forward} blocks ahead. Use with {@link #localZ}.
     */
    public int localX(int right, int forward) {
        return right * right().dx + forward * dx;
    }

    /** World Z offset of a local position (see {@link #localX}). */
    public int localZ(int right, int forward) {
        return right * right().dz + forward * dz;
    }

    /** The direction closest to a yaw. */
    public static Dir fromYaw(float yaw) {
        float y = ((yaw % 360f) + 360f) % 360f; // 0 = south
        int i = Math.round(y / 90f) & 3;      // 0 S, 1 W, 2 N, 3 E
        return switch (i) {
            case 0 -> SOUTH;
            case 1 -> WEST;
            case 2 -> NORTH;
            default -> EAST;
        };
    }

    /** The direction for a block face (only the four horizontal ones; others give NORTH). */
    public static Dir of(BlockFace f) {
        return switch (f) {
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            default -> NORTH;
        };
    }

    /** The horizontal direction that points most from (fromX, fromZ) toward (toX, toZ). */
    public static Dir toward(double fromX, double fromZ, double toX, double toZ) {
        double ddx = toX - fromX, ddz = toZ - fromZ;
        if (Math.abs(ddx) >= Math.abs(ddz)) return ddx >= 0 ? EAST : WEST;
        return ddz >= 0 ? SOUTH : NORTH;
    }
}
