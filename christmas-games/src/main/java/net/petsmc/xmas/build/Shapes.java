package net.petsmc.xmas.build;

import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

/**
 * Geometry helpers that write into a {@link Blueprint}. Every shape has a {@link Pattern}
 * version and a plain {@link BlockData} version. Coordinates are block coordinates;
 * "r" radii are in blocks and may be fractional (2.5 gives a nicer circle than 2 or 3).
 * <p>Also holds the deterministic hash/noise used by the decor so a seed always gives the same build.
 */
public final class Shapes {

    private Shapes() {
    }

    // ---------------------------------------------------------------- deterministic randomness

    /** A well-mixed 64-bit hash of a seed and a position. */
    public static long hash(long seed, int x, int y, int z) {
        long h = seed * 0x9E3779B97F4A7C15L;
        h ^= x * 0xC2B2AE3D27D4EB4FL;
        h = Long.rotateLeft(h, 31) * 0x165667B19E3779F9L;
        h ^= y * 0x27D4EB2F165667C5L;
        h = Long.rotateLeft(h, 27) * 0x94D049BB133111EBL;
        h ^= z * 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return h;
    }

    /** Deterministic random in [0,1) for a seed + position. */
    public static double rand01(long seed, int x, int y, int z) {
        return (hash(seed, x, y, z) >>> 11) * 0x1.0p-53;
    }

    /** Smooth 2D value noise in [0,1], {@code scale} blocks per cell. */
    public static double noise2(long seed, double x, double z, double scale) {
        double fx = x / scale, fz = z / scale;
        int x0 = (int) Math.floor(fx), z0 = (int) Math.floor(fz);
        double tx = fx - x0, tz = fz - z0;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = rand01(seed, x0, 0, z0), b = rand01(seed, x0 + 1, 0, z0);
        double c = rand01(seed, x0, 0, z0 + 1), d = rand01(seed, x0 + 1, 0, z0 + 1);
        double ab = a + (b - a) * tx, cd = c + (d - c) * tx;
        return ab + (cd - ab) * tz;
    }

    // ---------------------------------------------------------------- boxes

    /** Solid box between two corners (any order). */
    public static void box(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, Pattern p) {
        bp.fill(x1, y1, z1, x2, y2, z2, p);
    }

    public static void box(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, BlockData d) {
        bp.fill(x1, y1, z1, x2, y2, z2, d);
    }

    /** Hollow box: walls, floor and ceiling one block thick. */
    public static void hollowBox(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, Pattern p) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), ay = Math.min(y1, y2), by = Math.max(y1, y2);
        int az = Math.min(z1, z2), bz = Math.max(z1, z2);
        for (int x = ax; x <= bx; x++)
            for (int y = ay; y <= by; y++)
                for (int z = az; z <= bz; z++)
                    if (x == ax || x == bx || y == ay || y == by || z == az || z == bz) bp.set(x, y, z, p.at(x, y, z));
    }

    public static void hollowBox(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, BlockData d) {
        hollowBox(bp, x1, y1, z1, x2, y2, z2, Pattern.of(d));
    }

    /** Four side walls only (no floor or ceiling). */
    public static void walls(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, Pattern p) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), ay = Math.min(y1, y2), by = Math.max(y1, y2);
        int az = Math.min(z1, z2), bz = Math.max(z1, z2);
        for (int x = ax; x <= bx; x++)
            for (int y = ay; y <= by; y++)
                for (int z = az; z <= bz; z++)
                    if (x == ax || x == bx || z == az || z == bz) bp.set(x, y, z, p.at(x, y, z));
    }

    public static void walls(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, BlockData d) {
        walls(bp, x1, y1, z1, x2, y2, z2, Pattern.of(d));
    }

    // ---------------------------------------------------------------- circles

    /** True when (dx,dz) is inside a circle of radius r (smoothed edge). */
    public static boolean inCircle(double dx, double dz, double r) {
        return dx * dx + dz * dz <= r * r + r * 0.6;
    }

    /** Filled disc one block thick, centred on (cx, cz). */
    public static void disc(Blueprint bp, int cx, int y, int cz, double r, Pattern p) {
        int ir = (int) Math.ceil(r) + 1;
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++)
                if (inCircle(dx, dz, r)) bp.set(cx + dx, y, cz + dz, p.at(cx + dx, y, cz + dz));
    }

    public static void disc(Blueprint bp, int cx, int y, int cz, double r, BlockData d) {
        disc(bp, cx, y, cz, r, Pattern.of(d));
    }

    /** Ring (annulus) one block thick: inside rOuter and outside rInner. */
    public static void ring(Blueprint bp, int cx, int y, int cz, double rOuter, double rInner, Pattern p) {
        int ir = (int) Math.ceil(rOuter) + 1;
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++)
                if (inCircle(dx, dz, rOuter) && !inCircle(dx, dz, rInner))
                    bp.set(cx + dx, y, cz + dz, p.at(cx + dx, y, cz + dz));
    }

    public static void ring(Blueprint bp, int cx, int y, int cz, double rOuter, double rInner, BlockData d) {
        ring(bp, cx, y, cz, rOuter, rInner, Pattern.of(d));
    }

    /** Solid vertical cylinder from y up {@code height} blocks. */
    public static void cylinder(Blueprint bp, int cx, int y, int cz, double r, int height, Pattern p) {
        for (int i = 0; i < height; i++) disc(bp, cx, y + i, cz, r, p);
    }

    public static void cylinder(Blueprint bp, int cx, int y, int cz, double r, int height, BlockData d) {
        cylinder(bp, cx, y, cz, r, height, Pattern.of(d));
    }

    /** Hollow tube: wall {@code thickness} blocks thick, open top and bottom. */
    public static void tube(Blueprint bp, int cx, int y, int cz, double r, double thickness, int height, Pattern p) {
        for (int i = 0; i < height; i++) ring(bp, cx, y + i, cz, r, r - thickness, p);
    }

    public static void tube(Blueprint bp, int cx, int y, int cz, double r, double thickness, int height, BlockData d) {
        tube(bp, cx, y, cz, r, thickness, height, Pattern.of(d));
    }

    /** Solid cone: radius r at y, shrinking to a point at y + height - 1. */
    public static void cone(Blueprint bp, int cx, int y, int cz, double r, int height, Pattern p) {
        for (int i = 0; i < height; i++) {
            double rr = r * (1.0 - i / (double) height);
            disc(bp, cx, y + i, cz, Math.max(0.0, rr), p);
        }
    }

    public static void cone(Blueprint bp, int cx, int y, int cz, double r, int height, BlockData d) {
        cone(bp, cx, y, cz, r, height, Pattern.of(d));
    }

    /** Floor in the shape of a rounded square: half-size {@code half}, corner radius {@code corner}. */
    public static void roundedSquare(Blueprint bp, int cx, int y, int cz, int half, double corner, Pattern p) {
        double inner = half - corner;
        for (int dx = -half; dx <= half; dx++)
            for (int dz = -half; dz <= half; dz++) {
                double ex = Math.max(0, Math.abs(dx) - inner), ez = Math.max(0, Math.abs(dz) - inner);
                if (ex * ex + ez * ez <= corner * corner + corner * 0.6) bp.set(cx + dx, y, cz + dz, p.at(cx + dx, y, cz + dz));
            }
    }

    /**
     * True when (dx,dz) is inside a star with {@code points} tips: tips at rOuter, notches at rInner,
     * rotated by {@code rotation} radians.
     */
    public static boolean inStar(double dx, double dz, double rOuter, double rInner, int points, double rotation) {
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d <= rInner) return true;
        if (d > rOuter + 0.5) return false;
        double a = Math.atan2(dz, dx) - rotation;
        double seg = Math.PI / points;              // half the angle between tips
        double t = Math.abs(((a % (2 * seg)) + 2 * seg) % (2 * seg) - seg) / seg; // 0 at tip, 1 at notch
        double edge = rOuter + (rInner - rOuter) * t;
        return d <= edge + 0.5;
    }

    /** A flat star / snowflake-like floor one block thick. */
    public static void star(Blueprint bp, int cx, int y, int cz, double rOuter, double rInner, int points,
                            double rotation, Pattern p) {
        int ir = (int) Math.ceil(rOuter) + 1;
        for (int dx = -ir; dx <= ir; dx++)
            for (int dz = -ir; dz <= ir; dz++)
                if (inStar(dx, dz, rOuter, rInner, points, rotation)) bp.set(cx + dx, y, cz + dz, p.at(cx + dx, y, cz + dz));
    }

    // ---------------------------------------------------------------- spheres

    /** Sphere; hollow = a one-block shell. */
    public static void sphere(Blueprint bp, int cx, int cy, int cz, double r, Pattern p, boolean hollow) {
        ellipsoid(bp, cx, cy, cz, r, r, r, p, hollow);
    }

    public static void sphere(Blueprint bp, int cx, int cy, int cz, double r, BlockData d, boolean hollow) {
        ellipsoid(bp, cx, cy, cz, r, r, r, Pattern.of(d), hollow);
    }

    /** Ellipsoid with radii rx/ry/rz; hollow = a one-block shell (6-connected, no gaps). */
    public static void ellipsoid(Blueprint bp, int cx, int cy, int cz, double rx, double ry, double rz,
                                 Pattern p, boolean hollow) {
        ellipsoid(bp, cx, cy, cz, rx, ry, rz, p, hollow, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    public static void ellipsoid(Blueprint bp, int cx, int cy, int cz, double rx, double ry, double rz,
                                 BlockData d, boolean hollow) {
        ellipsoid(bp, cx, cy, cz, rx, ry, rz, Pattern.of(d), hollow);
    }

    /** Ellipsoid limited to world y in [yMin, yMax] (domes, bowls). */
    public static void ellipsoid(Blueprint bp, int cx, int cy, int cz, double rx, double ry, double rz,
                                 Pattern p, boolean hollow, int yMin, int yMax) {
        int ix = (int) Math.ceil(rx) + 1, iy = (int) Math.ceil(ry) + 1, iz = (int) Math.ceil(rz) + 1;
        for (int dx = -ix; dx <= ix; dx++)
            for (int dy = -iy; dy <= iy; dy++) {
                int y = cy + dy;
                if (y < yMin || y > yMax) continue;
                for (int dz = -iz; dz <= iz; dz++) {
                    if (!inEllipsoid(dx, dy, dz, rx, ry, rz)) continue;
                    if (hollow && inEllipsoid(dx + 1, dy, dz, rx, ry, rz) && inEllipsoid(dx - 1, dy, dz, rx, ry, rz)
                            && inEllipsoid(dx, dy + 1, dz, rx, ry, rz) && inEllipsoid(dx, dy - 1, dz, rx, ry, rz)
                            && inEllipsoid(dx, dy, dz + 1, rx, ry, rz) && inEllipsoid(dx, dy, dz - 1, rx, ry, rz)) continue;
                    bp.set(cx + dx, y, cz + dz, p.at(cx + dx, y, cz + dz));
                }
            }
    }

    private static boolean inEllipsoid(double dx, double dy, double dz, double rx, double ry, double rz) {
        double ax = rx + 0.3, ay = ry + 0.3, az = rz + 0.3;
        return (dx * dx) / (ax * ax) + (dy * dy) / (ay * ay) + (dz * dz) / (az * az) <= 1.0;
    }

    // ---------------------------------------------------------------- lines and curves

    /** Block positions on a 3D line (every block touched, inclusive ends). */
    public static List<Pos> linePoints(int x1, int y1, int z1, int x2, int y2, int z2) {
        int steps = Math.max(Math.abs(x2 - x1), Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1)));
        LinkedHashSet<Pos> out = new LinkedHashSet<>();
        if (steps == 0) {
            out.add(new Pos(x1, y1, z1));
            return new ArrayList<>(out);
        }
        for (int i = 0; i <= steps * 2; i++) {
            double t = i / (double) (steps * 2);
            out.add(new Pos((int) Math.round(x1 + (x2 - x1) * t), (int) Math.round(y1 + (y2 - y1) * t),
                    (int) Math.round(z1 + (z2 - z1) * t)));
        }
        return new ArrayList<>(out);
    }

    /** A 3D line of blocks. */
    public static void line(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, Pattern p) {
        for (Pos q : linePoints(x1, y1, z1, x2, y2, z2)) bp.set(q.x(), q.y(), q.z(), p.at(q.x(), q.y(), q.z()));
    }

    public static void line(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, BlockData d) {
        line(bp, x1, y1, z1, x2, y2, z2, Pattern.of(d));
    }

    /**
     * Points of a sagging string (catenary-like parabola) from a to b. {@code sag} is how many blocks
     * the middle hangs below the straight line. The result is connected (no diagonal gaps in y).
     */
    public static List<Pos> catenary(Pos a, Pos b, double sag) {
        double len = a.distance(b);
        int samples = Math.max(2, (int) Math.ceil(len * 3));
        LinkedHashSet<Pos> out = new LinkedHashSet<>();
        Pos prev = null;
        for (int i = 0; i <= samples; i++) {
            double t = i / (double) samples;
            double x = a.x() + (b.x() - a.x()) * t;
            double z = a.z() + (b.z() - a.z()) * t;
            double y = a.y() + (b.y() - a.y()) * t - sag * 4 * t * (1 - t);
            Pos q = new Pos((int) Math.round(x), (int) Math.round(y), (int) Math.round(z));
            if (prev != null && Math.abs(q.y() - prev.y()) > 1) {
                // fill vertical jumps so the string never has holes
                int step = q.y() > prev.y() ? 1 : -1;
                for (int yy = prev.y() + step; yy != q.y(); yy += step) out.add(new Pos(prev.x(), yy, prev.z()));
            }
            out.add(q);
            prev = q;
        }
        return new ArrayList<>(out);
    }

    /** A sagging string of blocks from a to b. */
    public static void catenary(Blueprint bp, Pos a, Pos b, double sag, Pattern p) {
        for (Pos q : catenary(a, b, sag)) bp.set(q.x(), q.y(), q.z(), p.at(q.x(), q.y(), q.z()));
    }

    // ---------------------------------------------------------------- scatter

    /**
     * Up to {@code count} points in the rectangle, at least {@code minDist} apart (dart throwing,
     * deterministic for the Random's seed). Each point is {x, z}.
     */
    public static List<int[]> scatter(Random rnd, int x1, int z1, int x2, int z2, int count, double minDist) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), az = Math.min(z1, z2), bz = Math.max(z1, z2);
        List<int[]> pts = new ArrayList<>();
        double md2 = minDist * minDist;
        int tries = count * 40;
        while (pts.size() < count && tries-- > 0) {
            int x = ax + rnd.nextInt(bx - ax + 1), z = az + rnd.nextInt(bz - az + 1);
            boolean ok = true;
            for (int[] q : pts) {
                double ddx = q[0] - x, ddz = q[1] - z;
                if (ddx * ddx + ddz * ddz < md2) {
                    ok = false;
                    break;
                }
            }
            if (ok) pts.add(new int[]{x, z});
        }
        return pts;
    }

    /** Points on a circle of radius r (count evenly spaced, starting at angle {@code start} radians). */
    public static List<int[]> circlePoints(int cx, int cz, double r, int count, double start) {
        List<int[]> pts = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double a = start + i * 2 * Math.PI / count;
            pts.add(new int[]{cx + (int) Math.round(Math.cos(a) * r), cz + (int) Math.round(Math.sin(a) * r)});
        }
        return pts;
    }
}
