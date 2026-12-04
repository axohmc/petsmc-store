package net.petsmc.xmas.build;

import org.bukkit.block.data.BlockData;

import java.util.List;

/**
 * Picks the block for a position. Every {@link Shapes} method takes a Pattern
 * (or a plain BlockData, which is wrapped with {@link #of(BlockData)}).
 * Return {@code null} to leave that position untouched.
 */
@FunctionalInterface
public interface Pattern {

    BlockData at(int x, int y, int z);

    /** The same block everywhere. */
    static Pattern of(BlockData data) {
        return (x, y, z) -> data;
    }

    /** A deterministic per-position random choice (same seed + position = same block). */
    static Pattern random(long seed, List<BlockData> options) {
        BlockData[] arr = options.toArray(new BlockData[0]);
        return (x, y, z) -> arr[(int) ((Shapes.hash(seed, x, y, z) >>> 1) % arr.length)];
    }

    /** Main block with a {@code chance} (0..1) of the accent block, deterministic. */
    static Pattern sprinkle(long seed, BlockData main, BlockData accent, double chance) {
        return (x, y, z) -> Shapes.rand01(seed, x, y, z) < chance ? accent : main;
    }

    /** Horizontal bands {@code width} blocks tall cycling through {@code cycle}. */
    static Pattern bandsY(int width, BlockData... cycle) {
        int w = Math.max(1, width);
        return (x, y, z) -> cycle[Math.floorMod(Math.floorDiv(y, w), cycle.length)];
    }

    /** Diagonal stripes (x + y + z) {@code width} wide cycling through {@code cycle}: candy-cane look. */
    static Pattern diagonal(int width, BlockData... cycle) {
        int w = Math.max(1, width);
        return (x, y, z) -> cycle[Math.floorMod(Math.floorDiv(x + y + z, w), cycle.length)];
    }

    /** Stripes along X (x / width) cycling through {@code cycle}. */
    static Pattern stripesX(int width, BlockData... cycle) {
        int w = Math.max(1, width);
        return (x, y, z) -> cycle[Math.floorMod(Math.floorDiv(x, w), cycle.length)];
    }

    /** Stripes along Z (z / width) cycling through {@code cycle}. */
    static Pattern stripesZ(int width, BlockData... cycle) {
        int w = Math.max(1, width);
        return (x, y, z) -> cycle[Math.floorMod(Math.floorDiv(z, w), cycle.length)];
    }

    /** 3D checkerboard with {@code size}-block cells. */
    static Pattern checker(int size, BlockData a, BlockData b) {
        int s = Math.max(1, size);
        return (x, y, z) -> ((Math.floorDiv(x, s) + Math.floorDiv(y, s) + Math.floorDiv(z, s)) & 1) == 0 ? a : b;
    }
}
