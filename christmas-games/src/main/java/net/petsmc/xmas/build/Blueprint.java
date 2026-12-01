package net.petsmc.xmas.build;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * An in-memory set of blocks keyed by packed x/y/z. Build it (on any thread: it never touches a
 * World), then paste it with {@link BuildQueue}. Later {@code set} calls overwrite earlier ones.
 * <p>Setting AIR stores AIR (it will carve on paste). Leaves are always stored persistent.
 * Not thread-safe: build one Blueprint on one thread, and do not change it after handing it to
 * {@link BuildQueue}.
 */
public final class Blueprint {

    private final Long2ObjectOpenHashMap<BlockData> blocks;
    private final Map<BlockData, BlockData> persistentCache = new IdentityHashMap<>();
    private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

    public Blueprint() {
        this(4096);
    }

    /** @param expected expected block count (pre-sizes the map) */
    public Blueprint(int expected) {
        blocks = new Long2ObjectOpenHashMap<>(Math.max(16, expected));
    }

    // ---------------------------------------------------------------- packing

    /** Packs a position (x/z 26 bits, y 12 bits: y must be in -2048..2047). */
    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFFL);
    }

    public static int unpackX(long p) {
        return (int) (p >> 38);
    }

    public static int unpackY(long p) {
        return (int) (p << 52 >> 52);
    }

    public static int unpackZ(long p) {
        return (int) (p << 26 >> 38);
    }

    // ---------------------------------------------------------------- set / get

    /** Sets a block (null = ignored). */
    public Blueprint set(int x, int y, int z, BlockData data) {
        if (data == null) return this;
        if (data instanceof org.bukkit.block.data.type.Leaves) {
            data = persistentCache.computeIfAbsent(data, Palette::persistent);
        }
        blocks.put(pack(x, y, z), data);
        if (x < minX) minX = x;
        if (y < minY) minY = y;
        if (z < minZ) minZ = z;
        if (x > maxX) maxX = x;
        if (y > maxY) maxY = y;
        if (z > maxZ) maxZ = z;
        return this;
    }

    public Blueprint set(int x, int y, int z, Material m) {
        return set(x, y, z, Palette.of(m));
    }

    /** Sets from a state string, e.g. {@code "minecraft:spruce_leaves[persistent=true]"} (cached parse). */
    public Blueprint set(int x, int y, int z, String state) {
        return set(x, y, z, Palette.of(state));
    }

    public Blueprint set(int x, int y, int z, Pattern p) {
        return set(x, y, z, p.at(x, y, z));
    }

    /** Sets only if nothing (not even AIR) is stored there yet. */
    public Blueprint setIfAbsent(int x, int y, int z, BlockData data) {
        if (!blocks.containsKey(pack(x, y, z))) set(x, y, z, data);
        return this;
    }

    /** Sets only where a non-air block is already stored (repaint). */
    public Blueprint replace(int x, int y, int z, BlockData data) {
        BlockData cur = get(x, y, z);
        if (cur != null && !cur.getMaterial().isAir()) set(x, y, z, data);
        return this;
    }

    /** The stored block or null. */
    public BlockData get(int x, int y, int z) {
        return blocks.get(pack(x, y, z));
    }

    /** True when a non-air block is stored there. */
    public boolean solid(int x, int y, int z) {
        BlockData d = get(x, y, z);
        return d != null && !d.getMaterial().isAir();
    }

    /** True when the stored block is the given material. */
    public boolean is(int x, int y, int z, Material m) {
        BlockData d = get(x, y, z);
        return d != null && d.getMaterial() == m;
    }

    public boolean has(int x, int y, int z) {
        return blocks.containsKey(pack(x, y, z));
    }

    /** Forgets a position (it will not be pasted at all). Bounds are not shrunk. */
    public Blueprint remove(int x, int y, int z) {
        blocks.remove(pack(x, y, z));
        return this;
    }

    /** Solid box fill from corner to corner (any order). */
    public Blueprint fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockData data) {
        return fill(x1, y1, z1, x2, y2, z2, Pattern.of(data));
    }

    public Blueprint fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        return fill(x1, y1, z1, x2, y2, z2, Palette.of(m));
    }

    public Blueprint fill(int x1, int y1, int z1, int x2, int y2, int z2, Pattern p) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2);
        int ay = Math.min(y1, y2), by = Math.max(y1, y2);
        int az = Math.min(z1, z2), bz = Math.max(z1, z2);
        for (int x = ax; x <= bx; x++)
            for (int y = ay; y <= by; y++)
                for (int z = az; z <= bz; z++)
                    set(x, y, z, p.at(x, y, z));
        return this;
    }

    /** Copies every block of {@code other} into this one, shifted by dx/dy/dz. */
    public Blueprint merge(Blueprint other, int dx, int dy, int dz) {
        for (Long2ObjectMap.Entry<BlockData> e : other.blocks.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            set(unpackX(k) + dx, unpackY(k) + dy, unpackZ(k) + dz, e.getValue());
        }
        return this;
    }

    /** Visits every stored block. */
    public void forEach(BlockVisitor v) {
        for (Long2ObjectMap.Entry<BlockData> e : blocks.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            v.visit(unpackX(k), unpackY(k), unpackZ(k), e.getValue());
        }
    }

    /** Raw access for BuildQueue. */
    Long2ObjectOpenHashMap<BlockData> raw() {
        return blocks;
    }

    // ---------------------------------------------------------------- info

    /** Number of stored positions. */
    public int count() {
        return blocks.size();
    }

    public boolean isEmpty() {
        return blocks.isEmpty();
    }

    public int minX() { return minX; }
    public int minY() { return minY; }
    public int minZ() { return minZ; }
    public int maxX() { return maxX; }
    public int maxY() { return maxY; }
    public int maxZ() { return maxZ; }

    /** Block bounds (max corner exclusive, like BoundingBox.of(block, block)); null when empty. */
    public BoundingBox bounds() {
        if (blocks.isEmpty()) return null;
        return new BoundingBox(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }

    @FunctionalInterface
    public interface BlockVisitor {
        void visit(int x, int y, int z, BlockData data);
    }
}
