package net.petsmc.xmas.build;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Fence;
import org.bukkit.block.data.type.Gate;
import org.bukkit.block.data.type.GlassPane;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.block.data.type.Wall;

import java.util.ArrayList;
import java.util.List;

/**
 * Post-processing helper that computes explicit vanilla block-connection states inside a {@link Blueprint}
 * before pasting with physics disabled ({@code setBlockData(data, false)}).
 * <p>Handles:
 * <ul>
 *   <li>{@link Fence}: cardinal connections to full solid blocks, matching fences and perpendicular gates;</li>
 *   <li>{@link GlassPane} / iron bars: cardinal connections to full solid blocks, panes, iron bars and walls;</li>
 *   <li>{@link Wall}: LOW/TALL side heights and central post {@code up} flag;</li>
 *   <li>{@link Stairs}: vanilla {@code INNER_LEFT / INNER_RIGHT / OUTER_LEFT / OUTER_RIGHT} corner shapes.</li>
 * </ul>
 * Does not modify any existing helper in {@link Shapes}, {@link Decor} or {@link Palette}.
 */
public final class Connect {

    private static final BlockFace[] CARDINALS = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private Connect() {
    }

    /** Computes explicit connections and stair corner shapes for every connectable block in {@code bp}. */
    public static void finish(Blueprint bp) {
        List<long[]> fences = new ArrayList<>();
        List<long[]> panes = new ArrayList<>();
        List<long[]> walls = new ArrayList<>();
        List<long[]> stairs = new ArrayList<>();
        bp.forEach((x, y, z, d) -> {
            if (d instanceof Fence) fences.add(new long[]{x, y, z});
            else if (d instanceof GlassPane) panes.add(new long[]{x, y, z});
            else if (d instanceof Wall) walls.add(new long[]{x, y, z});
            else if (d instanceof Stairs) stairs.add(new long[]{x, y, z});
        });

        for (long[] p : fences) {
            int x = (int) p[0], y = (int) p[1], z = (int) p[2];
            BlockData cur = bp.get(x, y, z);
            if (!(cur instanceof Fence f)) continue;
            boolean n = connectsFence(cur.getMaterial(), bp.get(x, y, z - 1), BlockFace.NORTH);
            boolean e = connectsFence(cur.getMaterial(), bp.get(x + 1, y, z), BlockFace.EAST);
            boolean s = connectsFence(cur.getMaterial(), bp.get(x, y, z + 1), BlockFace.SOUTH);
            boolean w = connectsFence(cur.getMaterial(), bp.get(x - 1, y, z), BlockFace.WEST);
            if (f.hasFace(BlockFace.NORTH) == n && f.hasFace(BlockFace.EAST) == e
                    && f.hasFace(BlockFace.SOUTH) == s && f.hasFace(BlockFace.WEST) == w) continue;
            Fence copy = (Fence) f.clone();
            copy.setFace(BlockFace.NORTH, n);
            copy.setFace(BlockFace.EAST, e);
            copy.setFace(BlockFace.SOUTH, s);
            copy.setFace(BlockFace.WEST, w);
            bp.set(x, y, z, Palette.of(copy.getAsString()));
        }

        for (long[] p : panes) {
            int x = (int) p[0], y = (int) p[1], z = (int) p[2];
            BlockData cur = bp.get(x, y, z);
            if (!(cur instanceof GlassPane g)) continue;
            boolean n = connectsPane(bp.get(x, y, z - 1));
            boolean e = connectsPane(bp.get(x + 1, y, z));
            boolean s = connectsPane(bp.get(x, y, z + 1));
            boolean w = connectsPane(bp.get(x - 1, y, z));
            if (g.hasFace(BlockFace.NORTH) == n && g.hasFace(BlockFace.EAST) == e
                    && g.hasFace(BlockFace.SOUTH) == s && g.hasFace(BlockFace.WEST) == w) continue;
            GlassPane copy = (GlassPane) g.clone();
            copy.setFace(BlockFace.NORTH, n);
            copy.setFace(BlockFace.EAST, e);
            copy.setFace(BlockFace.SOUTH, s);
            copy.setFace(BlockFace.WEST, w);
            bp.set(x, y, z, Palette.of(copy.getAsString()));
        }

        for (long[] p : walls) {
            int x = (int) p[0], y = (int) p[1], z = (int) p[2];
            BlockData cur = bp.get(x, y, z);
            if (!(cur instanceof Wall w)) continue;
            BlockData above = bp.get(x, y + 1, z);
            boolean solidAbove = isFullOpaqueOrGlass(above);
            boolean aboveHasPost = above != null && !above.getMaterial().isAir() && above.getMaterial() != Material.LIGHT;
            Wall copy = (Wall) w.clone();
            boolean[] conn = new boolean[4];
            for (int i = 0; i < 4; i++) {
                BlockFace face = CARDINALS[i];
                BlockData nb = bp.get(x + face.getModX(), y, z + face.getModZ());
                boolean c = connectsWall(nb, face);
                conn[i] = c;
                if (!c) {
                    copy.setHeight(face, Wall.Height.NONE);
                } else {
                    boolean tall = solidAbove || (above instanceof Wall && connectsWall(bp.get(x + face.getModX(), y + 1, z + face.getModZ()), face));
                    copy.setHeight(face, tall ? Wall.Height.TALL : Wall.Height.LOW);
                }
            }
            boolean straightNS = conn[0] && conn[2] && !conn[1] && !conn[3];
            boolean straightEW = conn[1] && conn[3] && !conn[0] && !conn[2];
            boolean up = !(straightNS || straightEW) || aboveHasPost;
            copy.setUp(up);
            bp.set(x, y, z, Palette.of(copy.getAsString()));
        }

        for (long[] p : stairs) {
            int x = (int) p[0], y = (int) p[1], z = (int) p[2];
            BlockData cur = bp.get(x, y, z);
            if (!(cur instanceof Stairs st)) continue;
            Stairs.Shape shape = computeStairShape(bp, x, y, z, st);
            if (shape == st.getShape()) continue;
            Stairs copy = (Stairs) st.clone();
            copy.setShape(shape);
            bp.set(x, y, z, Palette.of(copy.getAsString()));
        }
    }

    private static boolean isFullBlock(BlockData d) {
        if (d == null) return false;
        Material m = d.getMaterial();
        if (m.isAir() || m == Material.LIGHT || m == Material.WATER || m == Material.LAVA) return false;
        if (!m.isSolid() || !m.isOccluding()) return false;
        if (d instanceof Leaves || d instanceof Slab || d instanceof Stairs || d instanceof TrapDoor
                || d instanceof Fence || d instanceof Wall || d instanceof GlassPane || d instanceof Gate) return false;
        return true;
    }

    private static boolean isFullOpaqueOrGlass(BlockData d) {
        if (d == null) return false;
        if (isFullBlock(d)) return true;
        Material m = d.getMaterial();
        String n = m.name();
        return n.endsWith("_GLASS") || m == Material.GLASS || m == Material.TINTED_GLASS
                || m == Material.ICE || m == Material.FROSTED_ICE;
    }

    private static boolean connectsFence(Material self, BlockData nb, BlockFace dir) {
        if (nb == null) return false;
        if (nb instanceof Fence) {
            boolean selfNether = self == Material.NETHER_BRICK_FENCE;
            boolean nbNether = nb.getMaterial() == Material.NETHER_BRICK_FENCE;
            return selfNether == nbNether;
        }
        if (nb instanceof Gate g) {
            return g.getFacing().getModX() != 0 ? dir.getModZ() != 0 : dir.getModX() != 0;
        }
        return isFullBlock(nb);
    }

    private static boolean connectsPane(BlockData nb) {
        if (nb == null) return false;
        if (nb instanceof GlassPane || nb instanceof Wall) return true;
        return isFullOpaqueOrGlass(nb);
    }

    private static boolean connectsWall(BlockData nb, BlockFace dir) {
        if (nb == null) return false;
        if (nb instanceof Wall || nb instanceof GlassPane) return true;
        if (nb instanceof Gate g) {
            return g.getFacing().getModX() != 0 ? dir.getModZ() != 0 : dir.getModX() != 0;
        }
        return isFullOpaqueOrGlass(nb);
    }

    private static Stairs.Shape computeStairShape(Blueprint bp, int x, int y, int z, Stairs st) {
        Dir f = Dir.of(st.getFacing());
        if (f == null) return Stairs.Shape.STRAIGHT;
        Bisected.Half half = st.getHalf();

        BlockData back = bp.get(x + f.dx, y, z + f.dz);
        if (back instanceof Stairs bs && bs.getHalf() == half) {
            Dir bf = Dir.of(bs.getFacing());
            if (bf != null && bf != f && bf != f.opposite()) {
                Dir oppSide = bf.opposite();
                if (!sameStair(bp.get(x + oppSide.dx, y, z + oppSide.dz), f, half)) {
                    return bf == f.left() ? Stairs.Shape.OUTER_LEFT : Stairs.Shape.OUTER_RIGHT;
                }
            }
        }
        BlockData front = bp.get(x - f.dx, y, z - f.dz);
        if (front instanceof Stairs fs && fs.getHalf() == half) {
            Dir ff = Dir.of(fs.getFacing());
            if (ff != null && ff != f && ff != f.opposite()) {
                if (!sameStair(bp.get(x + ff.dx, y, z + ff.dz), f, half)) {
                    return ff == f.left() ? Stairs.Shape.INNER_LEFT : Stairs.Shape.INNER_RIGHT;
                }
            }
        }
        return Stairs.Shape.STRAIGHT;
    }

    private static boolean sameStair(BlockData d, Dir facing, Bisected.Half half) {
        return d instanceof Stairs s && s.getHalf() == half && Dir.of(s.getFacing()) == facing;
    }
}
