package net.petsmc.xmas.build;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Christmas building primitives. Every method writes into a {@link Blueprint}, never touches a
 * World, and is deterministic for its seed (the same call always builds the same thing).
 * Leaves are always persistent and nothing here uses gravity blocks or flowing liquids.
 * <p>Coordinate convention: (x, y, z) is the bottom block of the object (its ground level),
 * unless the javadoc says "centre".
 */
public final class Decor {

    private Decor() {
    }

    // =====================================================================================
    // Christmas tree
    // =====================================================================================

    /**
     * A spruce Christmas tree standing on (x, y, z): trunk, jagged tiers of persistent spruce
     * leaves with snow on the tier tops, a spiral garland of light blocks, baubles on the leaf
     * surface, hanging lanterns on big trees, and a gold/glowstone star with end rods on top.
     *
     * @param height total height from the bottom of the trunk to the top leaf (min 6; the star adds 2-4)
     */
    public static void christmasTree(Blueprint bp, int x, int y, int z, int height, long seed) {
        int h = Math.max(6, height);
        int top = y + h - 1;
        int leafBottom = y + Math.max(1, h / 7);
        int leafH = top - leafBottom + 1;
        double baseR = Math.max(2.2, h * 0.36);
        int tiers = Math.max(2, Math.min(7, h / 5));
        boolean thick = h >= 22;

        // trunk (hidden inside the canopy except at the bottom; it stops well below the tip so
        // the narrow top is leaves only)
        int trunkTop = top - Math.max(2, leafH / 4);
        for (int yy = y; yy <= trunkTop; yy++) {
            bp.set(x, yy, z, Palette.SPRUCE_LOG);
            if (thick && yy < leafBottom + leafH / 2) {
                for (Dir d : Dir.values()) bp.set(x + d.dx, yy, z + d.dz, Palette.SPRUCE_WOOD);
            }
        }
        if (thick) { // root flare
            for (Dir d : Dir.values()) bp.set(x + d.dx * 2, y, z + d.dz * 2, Palette.axis("spruce_log", d.alongX() ? 'x' : 'z'));
        }

        // leaves in tiers
        LongArrayList leaves = new LongArrayList();
        double[] radiusAt = new double[leafH];
        for (int i = 0; i < leafH; i++) {
            double t = leafH == 1 ? 1 : i / (double) (leafH - 1);
            double cone = baseR * (1 - t) + 0.5;
            double tierPos = (t * tiers) % 1.0;
            double rr = i == leafH - 1 ? 0.3 : cone * (1.0 - 0.4 * tierPos);
            radiusAt[i] = rr;
            int yy = leafBottom + i;
            int ir = (int) Math.ceil(rr) + 1;
            for (int dx = -ir; dx <= ir; dx++)
                for (int dz = -ir; dz <= ir; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    double jag = (Shapes.rand01(seed, x + dx, yy, z + dz) - 0.5) * 0.9;
                    if (d <= rr + jag || (dx == 0 && dz == 0)) {
                        if (dx == 0 && dz == 0 && yy <= trunkTop) continue; // trunk
                        bp.set(x + dx, yy, z + dz, Palette.SPRUCE_LEAVES);
                        leaves.add(Blueprint.pack(x + dx, yy, z + dz));
                    }
                }
        }

        // spiral string(s) of light "bulbs" on the outside of the canopy: one bulb every
        // ~2.3 blocks along the spiral, colours cycling, so it reads as a string of lights
        int garlands = h >= 22 ? 2 : 1;
        double turns = 2.0 + h / 24.0;
        List<BlockData> lights = Palette.LIGHTS;
        int samples = 300 + leafH * 30;
        for (int g = 0; g < garlands; g++) {
            double phase = g * Math.PI + Shapes.rand01(seed, g, 7, 3) * 2;
            int colourShift = (int) ((Shapes.hash(seed, g, 1, 1) >>> 1) % lights.size());
            int placed = 0;
            double travelled = 99, spacing = h >= 22 ? 2.6 : 2.2;
            double px0 = Double.NaN, py0 = 0, pz0 = 0;
            for (int s = 0; s <= samples; s++) {
                double t = s / (double) samples;
                int li = Math.max(0, Math.min(leafH - 2, (int) Math.round(t * (leafH - 2))));
                double rr = Math.max(0.6, radiusAt[li]);
                double a = phase + 2 * Math.PI * turns * t;
                double cx = Math.cos(a) * rr, cz = Math.sin(a) * rr, cy = li;
                if (!Double.isNaN(px0)) {
                    double ddx = cx - px0, ddy = cy - py0, ddz = cz - pz0;
                    travelled += Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
                }
                px0 = cx;
                py0 = cy;
                pz0 = cz;
                if (travelled < spacing) continue;
                int yy = leafBottom + li;
                double cos = Math.cos(a), sin = Math.sin(a);
                for (int k = (int) Math.ceil(radiusAt[li]) + 1; k >= 1; k--) {
                    int bx = x + (int) Math.round(cos * k), bz = z + (int) Math.round(sin * k);
                    if (bp.is(bx, yy, bz, Material.SPRUCE_LEAVES)) {
                        bp.set(bx, yy, bz, lights.get((placed + colourShift) % lights.size()));
                        placed++;
                        travelled = 0;
                        break;
                    }
                }
            }
        }

        // baubles + hanging lanterns + snow caps
        for (int i = 0; i < leaves.size(); i++) {
            long k = leaves.getLong(i);
            int lx = Blueprint.unpackX(k), ly = Blueprint.unpackY(k), lz = Blueprint.unpackZ(k);
            if (!bp.is(lx, ly, lz, Material.SPRUCE_LEAVES)) continue;
            boolean exposed = !bp.solid(lx + 1, ly, lz) || !bp.solid(lx - 1, ly, lz)
                    || !bp.solid(lx, ly, lz + 1) || !bp.solid(lx, ly, lz - 1);
            double r = Shapes.rand01(seed + 11, lx, ly, lz);
            if (exposed && r < 0.11) {
                List<BlockData> orn = Palette.ORNAMENTS;
                bp.set(lx, ly, lz, orn.get((int) ((Shapes.hash(seed + 5, lx, ly, lz) >>> 1) % orn.size())));
                continue;
            }
            int li = ly - leafBottom;
            double hd = Math.sqrt((lx - x) * (lx - x) + (lz - z) * (lz - z));
            if (h >= 10 && li > 0 && !bp.has(lx, ly - 1, lz) && hd >= radiusAt[li] - 1.2 && r > 0.965) {
                bp.set(lx, ly - 1, lz, Palette.HANGING_LANTERN);
            }
            if (!bp.has(lx, ly + 1, lz) && hd > radiusAt[li] * 0.45 && Shapes.rand01(seed + 3, lx, ly, lz) < 0.55) {
                bp.set(lx, ly + 1, lz, Palette.snowLayer(1 + (int) (Shapes.rand01(seed + 4, lx, ly, lz) * 2)));
            }
        }

        // star on top
        if (h >= 14) {
            star(bp, x, top + 1, z, h >= 28 ? STAR_7 : STAR_5);
        } else {
            bp.set(x, top + 1, z, Palette.GOLD);
            bp.set(x, top + 2, z, Palette.END_ROD_UP);
        }
    }

    /** 5x5 pixel star (top row first). */
    private static final String[] STAR_5 = {
            "..X..",
            "XXOXX",
            ".XOX.",
            ".X.X.",
            "X...X"};
    /** 7x7 pixel star for giant trees. */
    private static final String[] STAR_7 = {
            "...X...",
            "...O...",
            "XXXOXXX",
            ".XXOXX.",
            "..XXX..",
            ".XX.XX.",
            "XX...XX"};

    /**
     * A gold pixel star standing on (x, y, z) (its lowest row is at y), drawn in both vertical planes
     * so it reads as a star from every side. X = gold, O = glowstone; an end rod on the top tip.
     */
    public static void star(Blueprint bp, int x, int y, int z, String[] rows) {
        int n = rows.length, half = rows[0].length() / 2;
        for (int r = 0; r < n; r++) {
            int yy = y + (n - 1 - r);
            String row = rows[r];
            for (int c = 0; c < row.length(); c++) {
                char ch = row.charAt(c);
                if (ch == '.') continue;
                BlockData b = ch == 'O' ? Palette.GLOWSTONE : Palette.GOLD;
                bp.set(x + c - half, yy, z, b);
                bp.set(x, yy, z + c - half, b);
            }
        }
        bp.set(x, y + n, z, Palette.END_ROD_UP);
    }

    /** Presents scattered in a ring around (x, y, z) (e.g. under a tree), radius in blocks. */
    public static void presentsAround(Blueprint bp, int x, int y, int z, double radius, int count, long seed) {
        Random r = new Random(seed);
        for (int i = 0; i < count; i++) {
            double a = i * 2 * Math.PI / count + r.nextDouble() * 0.6;
            double dist = radius * (0.65 + r.nextDouble() * 0.35);
            int w = 2 + r.nextInt(2), d = 2 + r.nextInt(2), hh = 1 + r.nextInt(2);
            int px = x + (int) Math.round(Math.cos(a) * dist) - w / 2;
            int pz = z + (int) Math.round(Math.sin(a) * dist) - d / 2;
            Material box = Palette.pick(Palette.PRESENT_BOXES, r);
            present(bp, px, y, pz, w, hh, d, box, Palette.ribbonFor(box, r));
        }
    }

    // =====================================================================================
    // Candy cane
    // =====================================================================================

    /**
     * A red/white candy cane standing on (x, y, z) with diagonal stripes and a curved hook.
     *
     * @param height     total height including the hook
     * @param hookFacing the way the hook bends
     * @param thickness  1..4 blocks
     */
    public static void candyCane(Blueprint bp, int x, int y, int z, int height, Dir hookFacing, int thickness) {
        int t = Math.max(1, Math.min(4, thickness));
        int r = Math.max(Math.max(2, (int) Math.round(height * 0.2)), t + 1);
        int shaftTop = y + Math.max(1, height - 1 - r);
        List<double[]> path = new ArrayList<>();
        for (double yy = y; yy <= shaftTop; yy += 0.5) path.add(new double[]{x, yy, z});
        double ax = x + hookFacing.dx * r, az = z + hookFacing.dz * r;
        int arc = (int) Math.ceil(Math.PI * r * 3);
        for (int i = 0; i <= arc; i++) {
            double th = Math.PI * i / arc;
            path.add(new double[]{ax - hookFacing.dx * r * Math.cos(th), shaftTop + r * Math.sin(th),
                    az - hookFacing.dz * r * Math.cos(th)});
        }
        double ex = x + hookFacing.dx * 2.0 * r, ez = z + hookFacing.dz * 2.0 * r;
        for (double dd = 0; dd <= Math.max(1, r * 0.6); dd += 0.5) path.add(new double[]{ex, shaftTop - dd, ez});

        int lo = t % 2 == 1 ? -(t - 1) / 2 : -(t / 2 - 1);
        int hi = t % 2 == 1 ? (t - 1) / 2 : t / 2;
        double centre = t % 2 == 1 ? 0 : 0.5;
        double lim = (t / 2.0) * (t / 2.0) + 0.3;
        int w = t == 1 ? 1 : Math.max(2, t);
        for (double[] p : path) {
            int bx0 = (int) Math.round(p[0]), by0 = (int) Math.round(p[1]), bz0 = (int) Math.round(p[2]);
            for (int dx = lo; dx <= hi; dx++)
                for (int dy = lo; dy <= hi; dy++)
                    for (int dz = lo; dz <= hi; dz++) {
                        double ddx = dx - centre, ddy = dy - centre, ddz = dz - centre;
                        if (ddx * ddx + ddy * ddy + ddz * ddz > lim) continue;
                        int bx = bx0 + dx, by = by0 + dy, bz = bz0 + dz;
                        boolean red = Math.floorMod(Math.floorDiv(bx + by + bz, w), 2) == 0;
                        bp.set(bx, by, bz, red ? Palette.RED : Palette.WHITE);
                    }
        }
    }

    // =====================================================================================
    // Present
    // =====================================================================================

    /**
     * A wrapped present: box w x h x d from (x, y, z), ribbon bands crossing every side, and a bow
     * on top (the bow adds 1-3 blocks above y + h).
     */
    public static void present(Blueprint bp, int x, int y, int z, int w, int h, int d, Material box, Material ribbon) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        d = Math.max(1, d);
        BlockData b = Palette.of(box), rb = Palette.of(ribbon);
        int rw = w >= 6 ? 2 : 1, rd = d >= 6 ? 2 : 1;
        int rx0 = x + (w - rw) / 2, rz0 = z + (d - rd) / 2;
        // a band needs box colour on both sides of it: only on sides 3+ wide
        boolean bandX = w >= 3, bandZ = d >= 3;
        for (int xx = x; xx < x + w; xx++)
            for (int yy = y; yy < y + h; yy++)
                for (int zz = z; zz < z + d; zz++) {
                    boolean band = (bandX && xx >= rx0 && xx < rx0 + rw) || (bandZ && zz >= rz0 && zz < rz0 + rd);
                    bp.set(xx, yy, zz, band ? rb : b);
                }
        int yb = y + h;
        if (w <= 2 && d <= 2) {
            // small parcel: a flat bow (carpet in the ribbon colour) on top
            bp.set(rx0, yb, rz0, bowCarpet(ribbon));
            return;
        }
        int cx = rx0, cz = rz0;
        bp.set(cx, yb, cz, rb);
        boolean alongX = w >= d;
        int loop = Math.max(1, Math.min(3, Math.min(w, d) / 3));
        for (int i = 1; i <= loop; i++)
            for (int j = 0; j <= i; j++)
                for (int sgn = -1; sgn <= 1; sgn += 2) {
                    int bx = alongX ? cx + sgn * i : cx, bz = alongX ? cz : cz + sgn * i;
                    bp.set(bx, yb + j, bz, rb);
                }
    }

    /** A carpet matching a ribbon colour (wool → same-colour carpet, gold/others → yellow). */
    private static BlockData bowCarpet(Material ribbon) {
        String n = ribbon.name();
        if (n.endsWith("_WOOL")) {
            Material c = Material.matchMaterial(n.substring(0, n.length() - 5) + "_CARPET");
            if (c != null) return Palette.of(c);
        }
        return Palette.of(Material.YELLOW_CARPET);
    }

    /** A present with random box/ribbon colours from the palette. */
    public static void present(Blueprint bp, int x, int y, int z, int w, int h, int d, Random r) {
        Material box = Palette.pick(Palette.PRESENT_BOXES, r);
        present(bp, x, y, z, w, h, d, box, Palette.ribbonFor(box, r));
    }

    // =====================================================================================
    // Snowman
    // =====================================================================================

    /**
     * A snowman standing on (x, y, z), looking {@code facing}: three snow balls, a coal face with a
     * carrot nose, a red scarf with a hanging end, coal buttons, stick arms and a top hat with a red
     * band. Scale 1 is 13 blocks tall (hat included), scale 2 is 20; every step adds about 7.
     */
    public static void snowman(Blueprint bp, int x, int y, int z, int scale, Dir facing) {
        int s = Math.max(1, Math.min(5, scale));
        // three balls stacked so each rests on the one below (one row of overlap), a red scarf on
        // the top row of the middle ball (the neck), and the head clearly above the scarf
        // (bottom and middle balls slightly squashed, like packed snow)
        double rb = 1.6 + s, rm = rb * 0.8, rh = Math.max(1.45, rb * 0.56);
        double ryb = rb * 0.9, rym = rm * 0.7;
        int eb = ext(ryb), em = ext(rym), eh = ext(rh);
        int cB = y + eb;
        int cM = cB + eb + em;          // middle ball's bottom row = bottom ball's top row
        int neck = cM + em;             // top row of the middle ball: the scarf
        int cH = neck + 1 + eh;         // head's bottom row sits on the scarf
        int headTop = cH + eh;
        Dir right = facing.right();
        Shapes.ellipsoid(bp, x, cB, z, rb, ryb, rb, Palette.SNOW_BLOCK, false);
        Shapes.ellipsoid(bp, x, cM, z, rm, rym, rm, Palette.SNOW_BLOCK, false);
        Shapes.sphere(bp, x, cH, z, rh, Palette.SNOW_BLOCK, false);

        // ---- face (on the head's front surface)
        int reach = eh + 3;
        int eyeY = eh >= 2 ? cH + 1 : cH;                // small head: eyes beside the nose
        int eyeL = Math.max(1, (int) Math.round(rh * 0.45));
        for (int l = -eyeL; l <= eyeL; l += 2 * eyeL) {
            int k = surface(bp, x, eyeY, z, facing, l, reach);
            if (k >= 0) bp.set(facing.x(x, k, l), eyeY, facing.z(z, k, l), Palette.COAL_BLOCK);
        }
        int kn = surface(bp, x, cH, z, facing, 0, reach);
        if (kn >= 0) {
            int len = s >= 4 ? 3 : s >= 2 ? 2 : 1;
            for (int n = 1; n <= len; n++) bp.set(facing.x(x, kn + n, 0), cH, facing.z(z, kn + n, 0), Palette.ORANGE);
        }
        // mouth: one block under the nose on a small head, a curved smile on bigger ones
        int mouthY = eh >= 2 ? cH - Math.max(1, eh / 2) : cH - 1;
        int mw = eh >= 2 ? Math.max(1, eyeL - 1) : 0;
        for (int l = -mw; l <= mw; l++) {
            int k = surface(bp, x, mouthY, z, facing, l, reach);
            if (k >= 0) bp.set(facing.x(x, k, l), mouthY, facing.z(z, k, l), Palette.COAL_BLOCK);
        }
        if (eh >= 3) { // smile corners only on big heads (on small ones they join the eyes into a mask)
            for (int l = -(mw + 1); l <= mw + 1; l += 2 * (mw + 1)) {
                int k = surface(bp, x, mouthY + 1, z, facing, l, reach);
                if (k >= 0) bp.set(facing.x(x, k, l), mouthY + 1, facing.z(z, k, l), Palette.COAL_BLOCK);
            }
        }

        // ---- scarf: the outer ring of the neck row, plus a tail hanging down the front-left
        int sr = (int) Math.ceil(rm) + 1;
        for (int dx = -sr; dx <= sr; dx++)
            for (int dz = -sr; dz <= sr; dz++) {
                if (!bp.is(x + dx, neck, z + dz, Material.SNOW_BLOCK)) continue;
                boolean edge = !bp.solid(x + dx + 1, neck, z + dz) || !bp.solid(x + dx - 1, neck, z + dz)
                        || !bp.solid(x + dx, neck, z + dz + 1) || !bp.solid(x + dx, neck, z + dz - 1);
                if (edge) bp.set(x + dx, neck, z + dz, Palette.RED_WOOL);
            }
        // the tail hangs straight down from the scarf's front, lying on the ball where it bulges out
        int tailL = -Math.max(1, (int) Math.round(rm * 0.45));
        int ks = surface(bp, x, neck, z, facing, tailL, (int) Math.ceil(rm) + 2);
        if (ks >= 0) {
            for (int i = 1; i <= 1 + s; i++) {
                int k = surface(bp, x, neck - i, z, facing, tailL, (int) Math.ceil(rb) + 2);
                int kk = k >= ks ? k : ks;
                bp.set(facing.x(x, kk, tailL), neck - i, facing.z(z, kk, tailL), Palette.RED_WOOL);
            }
        }

        // ---- coal buttons down the front, below the scarf, with snow between them
        int step = s >= 4 ? 3 : 2;
        int placed = 0;
        for (int by = neck - 1 - (s >= 3 ? 1 : 0); by > cB && placed < 3; by -= step) {
            int k = surface(bp, x, by, z, facing, 0, em + 3);
            if (k >= 0) {
                bp.set(facing.x(x, k, 0), by, facing.z(z, k, 0), Palette.COAL_BLOCK);
                placed++;
            }
        }

        // ---- stick arms: a straight twig out of each side of the middle ball (the fence pieces
        // joined to each other and into the body) with an upturned "hand" at the end
        int armY = Math.max(cM, neck - 1 - s / 2);
        int armLen = 1 + s;
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            Dir out = sgn > 0 ? right : right.opposite();
            int k0 = surface(bp, x, armY, z, out, 0, (int) Math.ceil(rm) + 2);
            if (k0 < 0) continue;
            for (int i = 1; i <= armLen; i++) {
                String st = "dark_oak_fence[" + out.opposite().id() + "=true," + out.id() + "=" + (i < armLen) + "]";
                bp.set(x + out.dx * (k0 + i), armY, z + out.dz * (k0 + i), Palette.of(st));
            }
            bp.set(x + out.dx * (k0 + armLen), armY + 1, z + out.dz * (k0 + armLen), Palette.DARK_OAK_FENCE);
        }

        // ---- top hat: a brim one wider than the crown, a red band, a black crown
        double brim = Math.max(1.0, rh * 0.8 + 0.2);
        Shapes.disc(bp, x, headTop + 1, z, brim, Palette.BLACK);
        double crown = s == 1 ? 0.3 : Math.max(0.6, rh * 0.5);
        int crownH = 2 + s / 2;
        for (int i = 0; i < crownH; i++)
            Shapes.disc(bp, x, headTop + 2 + i, z, crown, i == 0 ? Palette.RED : Palette.BLACK);
    }

    /** Rows a {@link Shapes#sphere} of radius r reaches above/below its centre. */
    private static int ext(double r) {
        return (int) Math.floor(r + 0.3);
    }

    /** Distance along {@code f} (lateral offset l) of the outermost solid block at height y, or -1. */
    private static int surface(Blueprint bp, int x, int y, int z, Dir f, int l, int reach) {
        for (int k = reach; k >= 0; k--) {
            if (bp.solid(f.x(x, k, l), y, f.z(z, k, l))) return k;
        }
        return -1;
    }

    // =====================================================================================
    // Lamp posts and string lights
    // =====================================================================================

    /**
     * A candy-cane lamp post standing on (x, y, z): red/white post, holly collar with a berry, gold
     * cap and a lantern on top. Total height {@code height} (min 4).
     */
    public static void lampPost(Blueprint bp, int x, int y, int z, int height) {
        int h = Math.max(4, height);
        for (int i = 0; i < h - 2; i++) bp.set(x, y + i, z, i % 2 == 0 ? Palette.RED : Palette.WHITE);
        int collar = y + h - 3;
        for (Dir d : Dir.values()) bp.set(x + d.dx, collar, z + d.dz, Palette.SPRUCE_LEAVES);
        bp.set(x + 1, collar, z, Palette.RED_WOOL);
        bp.set(x, y + h - 2, z, Palette.GOLD);
        bp.set(x, y + h - 1, z, Palette.LANTERN);
    }

    /**
     * A hooked candy-cane lamp: post, hook bending toward {@code hook}, a lantern hanging from
     * the hook's end. Total height {@code height} + 1 (min 4).
     */
    public static void lampPost(Blueprint bp, int x, int y, int z, int height, Dir hook) {
        int h = Math.max(4, height);
        int yt = y + h - 1;
        for (int i = 0; i < h; i++) bp.set(x, y + i, z, i % 2 == 0 ? Palette.RED : Palette.WHITE);
        int[][] arc = {{1, 1}, {2, 1}, {3, 0}};
        int i = h;
        for (int[] a : arc) {
            bp.set(x + hook.dx * a[0], yt + a[1], z + hook.dz * a[0], i++ % 2 == 0 ? Palette.RED : Palette.WHITE);
        }
        bp.set(x + hook.dx * 3, yt - 1, z + hook.dz * 3, Palette.HANGING_LANTERN);
    }

    /**
     * A sagging string of coloured light blocks from {@code from} to {@code to}.
     *
     * @param sag how far the middle hangs below the straight line (blocks)
     */
    public static void stringLights(Blueprint bp, Pos from, Pos to, double sag, long seed) {
        stringLights(bp, from, to, sag, seed, 2);
    }

    /**
     * String lights with a bulb every {@code every} blocks (1 = a solid garland of light blocks);
     * the blocks between bulbs are a thin chain "wire" turned along the string.
     */
    public static void stringLights(Blueprint bp, Pos from, Pos to, double sag, long seed, int every) {
        List<BlockData> lights = Palette.LIGHTS;
        int off = (int) ((Shapes.hash(seed, 0, 0, 0) >>> 1) % lights.size());
        List<Pos> pts = Shapes.catenary(from, to, sag);
        int n = Math.max(1, every), bulbs = 0;
        for (int i = 0; i < pts.size(); i++) {
            Pos p = pts.get(i);
            boolean end = i == 0 || i == pts.size() - 1;
            if (end || i % n == 0) {
                bp.set(p.x(), p.y(), p.z(), lights.get((bulbs++ + off) % lights.size()));
                continue;
            }
            Pos a = pts.get(i - 1), b = pts.get(i + 1);
            int ddx = Math.abs(b.x() - a.x()), ddy = Math.abs(b.y() - a.y()), ddz = Math.abs(b.z() - a.z());
            char axis = ddy >= Math.max(ddx, ddz) ? 'y' : ddx >= ddz ? 'x' : 'z';
            bp.set(p.x(), p.y(), p.z(), Palette.chain(axis));
        }
    }

    public static void stringLights(Blueprint bp, int x1, int y1, int z1, int x2, int y2, int z2, double sag, long seed) {
        stringLights(bp, new Pos(x1, y1, z1), new Pos(x2, y2, z2), sag, seed);
    }

    // =====================================================================================
    // Houses
    // =====================================================================================

    /** Picks roof materials per layer and column. */
    private interface RoofStyle {
        String stairs(int layer, int column);

        BlockData ridge(int column);
    }

    /**
     * Gable roof over the rectangle (x1,z1)-(x2,z2) starting at y. Ridge along X when alongX.
     * gableA/gableB are the wall coordinates (x when alongX, else z) whose triangles get filled.
     *
     * @return the y of the top roof row
     */
    private static int gableRoof(Blueprint bp, int x1, int z1, int x2, int z2, int y, boolean alongX,
                                 RoofStyle style, BlockData gable, int gableA, int gableB) {
        int span = alongX ? z2 - z1 + 1 : x2 - x1 + 1;
        int layers = (span + 1) / 2;
        int lenA = alongX ? x1 : z1, lenB = alongX ? x2 : z2;
        for (int i = 0; i < layers; i++) {
            int yy = y + i;
            int lo = (alongX ? z1 : x1) + i, hi = (alongX ? z2 : x2) - i;
            for (int c = lenA; c <= lenB; c++) {
                int col = c - lenA;
                if (lo < hi) {
                    Dir loFacing = alongX ? Dir.SOUTH : Dir.EAST, hiFacing = alongX ? Dir.NORTH : Dir.WEST;
                    BlockData a = Palette.stairs(style.stairs(i, col), loFacing, false);
                    BlockData b = Palette.stairs(style.stairs(i, col), hiFacing, false);
                    if (alongX) {
                        bp.set(c, yy, lo, a);
                        bp.set(c, yy, hi, b);
                    } else {
                        bp.set(lo, yy, c, a);
                        bp.set(hi, yy, c, b);
                    }
                } else if (lo == hi) {
                    if (alongX) bp.set(c, yy, lo, style.ridge(col));
                    else bp.set(lo, yy, c, style.ridge(col));
                }
            }
            if (gable != null) {
                for (int g : new int[]{gableA, gableB})
                    for (int q = lo + 1; q <= hi - 1; q++) {
                        if (alongX) bp.set(g, yy, q, gable);
                        else bp.set(q, yy, g, gable);
                    }
            }
        }
        return y + layers - 1;
    }

    /**
     * A gingerbread house on (x, y, z): footprint w (x) by d (z), walls h tall above the floor.
     * Brown terracotta walls, white icing trim, candy-cane corners and door frame, lit windows,
     * striped candy roof with gumdrops and snow on the ridge, string lights under the eaves and a
     * brick chimney with a smoking campfire. The door is on the {@code door} side.
     */
    public static void gingerbreadHouse(Blueprint bp, int x, int y, int z, int w, int d, int h, Dir door, long seed) {
        w = Math.max(5, w);
        d = Math.max(5, d);
        h = Math.max(4, h);
        int x2 = x + w - 1, z2 = z + d - 1, top = y + h;
        bp.fill(x, y, z, x2, y, z2, Palette.SPRUCE_PLANKS);
        bp.fill(x + 1, y + 1, z + 1, x2 - 1, top, z2 - 1, Palette.AIR);
        for (int yy = y + 1; yy <= top; yy++) {
            boolean icingRow = yy == top || yy == y + 1;
            for (int xx = x; xx <= x2; xx++) {
                bp.set(xx, yy, z, icingRow ? Palette.WHITE : Palette.BROWN_TERRACOTTA);
                bp.set(xx, yy, z2, icingRow ? Palette.WHITE : Palette.BROWN_TERRACOTTA);
            }
            for (int zz = z; zz <= z2; zz++) {
                bp.set(x, yy, zz, icingRow ? Palette.WHITE : Palette.BROWN_TERRACOTTA);
                bp.set(x2, yy, zz, icingRow ? Palette.WHITE : Palette.BROWN_TERRACOTTA);
            }
            // icing drips under the top row
            if (yy == top - 1) {
                for (int xx = x + 1; xx < x2; xx += 2) {
                    bp.set(xx, yy, z, Palette.WHITE_TERRACOTTA);
                    bp.set(xx, yy, z2, Palette.WHITE_TERRACOTTA);
                }
                for (int zz = z + 1; zz < z2; zz += 2) {
                    bp.set(x, yy, zz, Palette.WHITE_TERRACOTTA);
                    bp.set(x2, yy, zz, Palette.WHITE_TERRACOTTA);
                }
            }
            BlockData candy = (yy - y) % 2 == 0 ? Palette.RED : Palette.WHITE;
            bp.set(x, yy, z, candy);
            bp.set(x2, yy, z, candy);
            bp.set(x, yy, z2, candy);
            bp.set(x2, yy, z2, candy);
        }

        // door position
        int doorX, doorZ;
        switch (door) {
            case NORTH -> { doorX = x + w / 2; doorZ = z; }
            case SOUTH -> { doorX = x + w / 2; doorZ = z2; }
            case WEST -> { doorX = x; doorZ = z + d / 2; }
            default -> { doorX = x2; doorZ = z + d / 2; }
        }

        // windows: every 3 blocks along each wall, skipping corners and the door
        int wy = y + 2, wh = h >= 5 ? 2 : 1;
        for (Dir side : Dir.values()) {
            int len = side.alongX() ? d : w;
            for (int i = 2; i <= len - 3; i += 3) {
                int wx, wz;
                switch (side) {
                    case NORTH -> { wx = x + i; wz = z; }
                    case SOUTH -> { wx = x + i; wz = z2; }
                    case WEST -> { wx = x; wz = z + i; }
                    default -> { wx = x2; wz = z + i; }
                }
                if (Math.abs(wx - doorX) + Math.abs(wz - doorZ) <= 1) continue;
                for (int k = 0; k < wh; k++) bp.set(wx, wy + k, wz, Palette.YELLOW_GLASS);
                bp.set(wx, wy - 1, wz, Palette.WHITE);
            }
        }

        // door with candy-cane frame
        String facing = door.opposite().id();
        bp.set(doorX, y + 1, doorZ, Palette.of("spruce_door[facing=" + facing + ",half=lower,hinge=left,open=false,powered=false]"));
        bp.set(doorX, y + 2, doorZ, Palette.of("spruce_door[facing=" + facing + ",half=upper,hinge=left,open=false,powered=false]"));
        Dir along = door.right();
        for (int yy = y + 1; yy <= Math.min(top, y + 3); yy++) {
            BlockData candy = (yy - y) % 2 == 0 ? Palette.WHITE : Palette.RED;
            bp.set(doorX + along.dx, yy, doorZ + along.dz, candy);
            bp.set(doorX - along.dx, yy, doorZ - along.dz, candy);
        }
        bp.set(doorX, y + 3, doorZ, Palette.WHITE);
        // outside: a doormat step and a small wreath above the door
        bp.set(doorX + door.dx, y, doorZ + door.dz, Palette.of(Material.RED_CONCRETE));
        if (h >= 5) {
            int wyy = y + 4;
            bp.set(doorX + door.dx, wyy, doorZ + door.dz, Palette.SPRUCE_LEAVES);
            bp.set(doorX + door.dx + along.dx, wyy, doorZ + door.dz + along.dz, Palette.SPRUCE_LEAVES);
            bp.set(doorX + door.dx - along.dx, wyy, doorZ + door.dz - along.dz, Palette.SPRUCE_LEAVES);
            bp.set(doorX + door.dx, wyy - 1, doorZ + door.dz, Palette.RED_WOOL);
        }

        // interior lights
        for (int xx = x + 2; xx <= x2 - 2; xx += 4)
            for (int zz = z + 2; zz <= z2 - 2; zz += 4)
                bp.set(xx, top, zz, Palette.LIGHT);

        // striped candy roof
        boolean alongX = w >= d;
        String[] stairs = {"red_nether_brick_stairs", "quartz_stairs"};
        BlockData[] ridge = {Palette.of(Material.RED_NETHER_BRICKS), Palette.QUARTZ};
        RoofStyle style = new RoofStyle() {
            public String stairs(int layer, int column) {
                return stairs[(column / 2) % 2];
            }

            public BlockData ridge(int column) {
                return ridge[(column / 2) % 2];
            }
        };
        int ridgeY = alongX
                ? gableRoof(bp, x - 1, z - 1, x2 + 1, z2 + 1, top + 1, true, style, Palette.BROWN_TERRACOTTA, x, x2)
                : gableRoof(bp, x - 1, z - 1, x2 + 1, z2 + 1, top + 1, false, style, Palette.BROWN_TERRACOTTA, z, z2);

        // gumdrops and snow on the ridge
        BlockData[] gum = {Palette.of(Material.RED_STAINED_GLASS), Palette.of(Material.LIME_STAINED_GLASS),
                Palette.of(Material.YELLOW_STAINED_GLASS), Palette.of(Material.MAGENTA_STAINED_GLASS)};
        int ra = alongX ? x - 1 : z - 1, rbEnd = alongX ? x2 + 1 : z2 + 1;
        int mid = alongX ? (z + z2) / 2 : (x + x2) / 2;
        int span = alongX ? d + 2 : w + 2;
        int[] ridgeRows = span % 2 == 1 ? new int[]{mid} : new int[]{mid, mid + 1};
        for (int c = ra; c <= rbEnd; c++) {
            for (int rr : ridgeRows) {
                int bx = alongX ? c : rr, bz = alongX ? rr : c;
                if (!bp.solid(bx, ridgeY, bz)) continue;
                BlockData on = (c - ra) % 4 == 2 && rr == ridgeRows[0]
                        ? gum[(c - ra) / 4 % gum.length] : Palette.snowLayer(2);
                bp.set(bx, ridgeY + 1, bz, on);
            }
        }

        // string lights hanging under both eaves
        List<BlockData> lights = Palette.LIGHTS;
        int li = (int) ((Shapes.hash(seed, 1, 2, 3) >>> 1) % lights.size());
        for (int c = ra; c <= rbEnd; c += 2) {
            BlockData bulb = lights.get(li++ % lights.size());
            if (alongX) {
                bp.set(c, top, z - 1, bulb);
                bp.set(c, top, z2 + 1, bulb);
            } else {
                bp.set(x - 1, top, c, bulb);
                bp.set(x2 + 1, top, c, bulb);
            }
        }

        // chimney with a smoking campfire
        int chx = x + 1, chz = z + 1;
        for (int yy = top + 1; yy <= ridgeY + 1; yy++) bp.set(chx, yy, chz, Palette.BRICKS);
        bp.set(chx, ridgeY + 2, chz, Palette.CAMPFIRE);
    }

    /**
     * A snowy log cabin on (x, y, z): footprint w (x) by d (z), walls h tall. Log walls with a
     * stone base, lit windows, an open doorway on the {@code door} side with lantern posts,
     * a snow-white roof with a wooden eave, a stone chimney with a smoking campfire, a rug inside.
     */
    public static void cabin(Blueprint bp, int x, int y, int z, int w, int d, int h, Dir door, long seed) {
        w = Math.max(5, w);
        d = Math.max(5, d);
        h = Math.max(4, h);
        int x2 = x + w - 1, z2 = z + d - 1, top = y + h;
        bp.fill(x, y, z, x2, y, z2, Palette.STONE_BRICKS);
        bp.fill(x + 1, y, z + 1, x2 - 1, y, z2 - 1, Palette.SPRUCE_PLANKS);
        bp.fill(x + 1, y + 1, z + 1, x2 - 1, top, z2 - 1, Palette.AIR);
        BlockData logX = Palette.axis("spruce_log", 'x'), logZ = Palette.axis("spruce_log", 'z');
        for (int yy = y + 1; yy <= top; yy++) {
            for (int xx = x; xx <= x2; xx++) {
                bp.set(xx, yy, z, logX);
                bp.set(xx, yy, z2, logX);
            }
            for (int zz = z; zz <= z2; zz++) {
                bp.set(x, yy, zz, logZ);
                bp.set(x2, yy, zz, logZ);
            }
            bp.set(x, yy, z, Palette.STRIPPED_SPRUCE_LOG);
            bp.set(x2, yy, z, Palette.STRIPPED_SPRUCE_LOG);
            bp.set(x, yy, z2, Palette.STRIPPED_SPRUCE_LOG);
            bp.set(x2, yy, z2, Palette.STRIPPED_SPRUCE_LOG);
        }
        int doorX, doorZ;
        switch (door) {
            case NORTH -> { doorX = x + w / 2; doorZ = z; }
            case SOUTH -> { doorX = x + w / 2; doorZ = z2; }
            case WEST -> { doorX = x; doorZ = z + d / 2; }
            default -> { doorX = x2; doorZ = z + d / 2; }
        }
        Dir along = door.right();
        int len = door.alongX() ? d : w;
        int dw = len >= 7 ? 2 : 1, dh = h >= 5 ? 3 : 2;
        // windows
        for (Dir side : Dir.values()) {
            int sl = side.alongX() ? d : w;
            for (int i = 2; i <= sl - 3; i += 3) {
                int wx, wz;
                switch (side) {
                    case NORTH -> { wx = x + i; wz = z; }
                    case SOUTH -> { wx = x + i; wz = z2; }
                    case WEST -> { wx = x; wz = z + i; }
                    default -> { wx = x2; wz = z + i; }
                }
                // keep the doorway (along offsets 0..dw-1) and the wall next to it free
                int o = (wx - doorX) * along.dx + (wz - doorZ) * along.dz;
                if (side == door && o >= -1 && o <= dw) continue;
                bp.set(wx, y + 2, wz, Palette.YELLOW_GLASS);
                if (h >= 5) bp.set(wx, y + 3, wz, Palette.YELLOW_GLASS);
            }
        }
        // doorway + lantern posts
        for (int i = 0; i < dw; i++)
            for (int k = 1; k <= dh; k++)
                bp.set(doorX + along.dx * i, y + k, doorZ + along.dz * i, Palette.AIR);
        for (int side : new int[]{-1, dw}) {
            int px = doorX + along.dx * side + door.dx, pz = doorZ + along.dz * side + door.dz;
            bp.set(px, y + 1, pz, Palette.SPRUCE_FENCE);
            bp.set(px, y + 2, pz, Palette.LANTERN);
        }
        if (h >= dh + 5) wreath(bp, doorX + door.dx, y + dh + 3, doorZ + door.dz, door);
        // interior: rug + lights
        if (w >= 6 && d >= 6) bp.fill(x + 2, y + 1, z + 2, x2 - 2, y + 1, z2 - 2, Palette.of(Material.RED_CARPET));
        for (int xx = x + 2; xx <= x2 - 2; xx += 4)
            for (int zz = z + 2; zz <= z2 - 2; zz += 4)
                bp.set(xx, top, zz, Palette.LIGHT);
        // snowy roof
        boolean alongX = w >= d;
        RoofStyle style = new RoofStyle() {
            public String stairs(int layer, int column) {
                return layer == 0 ? "spruce_stairs" : "smooth_quartz_stairs";
            }

            public BlockData ridge(int column) {
                return Palette.SNOW_BLOCK;
            }
        };
        int ridgeY = alongX
                ? gableRoof(bp, x - 1, z - 1, x2 + 1, z2 + 1, top + 1, true, style, Palette.SPRUCE_PLANKS, x, x2)
                : gableRoof(bp, x - 1, z - 1, x2 + 1, z2 + 1, top + 1, false, style, Palette.SPRUCE_PLANKS, z, z2);
        // chimney outside a gable wall
        int chx = alongX ? x - 1 : x + w / 2, chz = alongX ? z + d / 2 : z - 1;
        if (alongX && door == Dir.WEST) chx = x2 + 1;
        if (!alongX && door == Dir.NORTH) chz = z2 + 1;
        for (int yy = y; yy <= ridgeY + 1; yy++) bp.set(chx, yy, chz, Palette.COBBLESTONE);
        bp.set(chx, ridgeY + 2, chz, Palette.CAMPFIRE);
    }

    // =====================================================================================
    // Ornaments, wreaths
    // =====================================================================================

    /**
     * A big hanging bauble centred on (cx, cy, cz): hollow sphere of {@code colour} with a
     * gold band with sea-lantern gems (opaque colours, r &ge; 3), a gold cap and a chain hook. Glass
     * colours get a glowing core instead of a band.
     *
     * @return the y of the hook's top block (hang your string from just above it)
     */
    public static int ornamentBall(Blueprint bp, int cx, int cy, int cz, double r, Material colour) {
        BlockData c = Palette.of(colour);
        boolean glass = colour.name().contains("GLASS");
        // a clean gold band round the equator with a glowing "gem" every few blocks (glass balls
        // get no band: an opaque ring round a see-through ball reads as a tyre)
        int band = r >= 7 ? 1 : 0;
        boolean banded = r >= 3 && !glass;
        Shapes.sphere(bp, cx, cy, cz, r, (x, y, z) -> banded && Math.abs(y - cy) <= band
                ? (y == cy && Math.floorMod(x + z, 4) == 0 ? Palette.SEA_LANTERN : Palette.GOLD) : c, true);
        if (glass) {
            bp.set(cx, cy, cz, Palette.SEA_LANTERN);
            if (r >= 4) for (Dir d : Dir.values()) bp.set(cx + d.dx, cy, cz + d.dz, Palette.GLOWSTONE);
        }
        int topY = cy + (int) Math.floor(r + 0.3);
        int capH = r >= 4 ? 2 : 1;
        double capR = Math.max(0.3, r * 0.3);
        for (int i = 1; i <= capH; i++) Shapes.disc(bp, cx, topY + i, cz, capR, Palette.GOLD);
        int hook = topY + capH + 1;
        bp.set(cx, hook, cz, Palette.CHAIN);
        return hook;
    }

    /**
     * A wreath centred on (x, y, z) in the vertical plane, facing {@code facing} (hang it on the
     * outside of a wall). Spruce and dark-oak leaves with red berries and a few glowing lights,
     * a red bow and a gold bell at the bottom. About 5x6 blocks.
     */
    public static void wreath(Blueprint bp, int x, int y, int z, Dir facing) {
        Dir l = facing.right();
        long seed = Blueprint.pack(x, y, z);
        for (int a = -3; a <= 3; a++)
            for (int b = -3; b <= 3; b++) {
                double d = Math.sqrt(a * a + b * b);
                if (d > 2.6 || d < 1.1) continue;
                int bx = x + l.dx * a, bz = z + l.dz * a;
                double r = Shapes.rand01(seed, a, b, 0);
                // berries stay off the bottom rows so they don't merge with the red bow
                BlockData block = r < 0.13 && b > -2 ? Palette.RED : r < 0.24 ? Palette.OCHRE_FROGLIGHT
                        : r < 0.45 ? Palette.DARK_OAK_LEAVES : Palette.SPRUCE_LEAVES;
                bp.set(bx, y + b, bz, block);
            }
        // bow
        bp.set(x, y - 2, z, Palette.RED_WOOL);
        bp.set(x + l.dx, y - 2, z + l.dz, Palette.RED_WOOL);
        bp.set(x - l.dx, y - 2, z - l.dz, Palette.RED_WOOL);
        bp.set(x + l.dx, y - 3, z + l.dz, Palette.RED_WOOL);
        bp.set(x - l.dx, y - 3, z - l.dz, Palette.RED_WOOL);
        bp.set(x, y - 3, z, Palette.of("bell[attachment=ceiling,facing=" + facing.id() + ",powered=false]"));
    }

    // =====================================================================================
    // Ground and ice
    // =====================================================================================

    /**
     * Snowy ground over the rectangle: a layer of snow blocks at y, soft drifts of snow layers on
     * top and a few rounded snow mounds (no powder snow anywhere).
     */
    public static void snowGround(Blueprint bp, int x1, int z1, int x2, int z2, int y, long seed) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), az = Math.min(z1, z2), bz = Math.max(z1, z2);
        Random r = new Random(seed);
        int area = (bx - ax + 1) * (bz - az + 1);
        List<int[]> mounds = bx - ax > 8 && bz - az > 8
                ? Shapes.scatter(r, ax + 3, az + 3, bx - 3, bz - 3, Math.max(1, area / 350), 9) : List.of();
        double[] radii = new double[mounds.size()];
        for (int i = 0; i < radii.length; i++) radii[i] = 2.5 + r.nextDouble() * 2.0;
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                bp.set(x, y, z, Palette.SNOW_BLOCK);
                double n = Shapes.noise2(seed, x, z, 9.0);
                int eighths = n < 0.3 ? 0 : (int) ((n - 0.3) / 0.7 * 4) + 1;
                for (int i = 0; i < radii.length; i++) {
                    int[] m = mounds.get(i);
                    double dd = Math.sqrt((x - m[0]) * (x - m[0]) + (z - m[1]) * (z - m[1]));
                    if (dd < radii[i]) eighths += (int) ((1 - (dd / radii[i]) * (dd / radii[i])) * 18);
                }
                int full = eighths / 8, rem = eighths % 8;
                for (int k = 1; k <= full; k++) bp.set(x, y + k, z, Palette.SNOW_BLOCK);
                if (rem > 0) bp.set(x, y + full + 1, z, Palette.snowLayer(rem));
            }
    }

    /**
     * One tapered ice spike (packed ice core, blue ice sparkle) from (x, y, z), pointing up or
     * hanging down as a stalactite.
     */
    public static void iceSpike(Blueprint bp, int x, int y, int z, int length, boolean hanging, long seed) {
        // an even taper (no wide plinth with a thin needle on top)
        double r0 = Math.max(0.8, length / 5.5);
        for (int i = 0; i < length; i++) {
            double t = i / (double) length;
            double rr = r0 * Math.pow(1 - t, 0.9);
            int yy = hanging ? y - i : y + i;
            if (rr < 0.5) {
                bp.set(x, yy, z, Palette.PACKED_ICE);
                continue;
            }
            int ir = (int) Math.ceil(rr) + 1;
            for (int dx = -ir; dx <= ir; dx++)
                for (int dz = -ir; dz <= ir; dz++) {
                    if (dx * dx + dz * dz > rr * rr + 0.3) continue;
                    double d = Math.sqrt(dx * dx + dz * dz);
                    BlockData b = d < rr - 1 ? Palette.PACKED_ICE
                            : Shapes.rand01(seed, x + dx, yy, z + dz) < 0.4 ? Palette.BLUE_ICE : Palette.PACKED_ICE;
                    bp.set(x + dx, yy, z + dz, b);
                }
        }
    }

    /**
     * A cluster of {@code count} ice spikes within {@code spread} blocks of (cx, cz), lengths
     * between a third of and {@code maxLength}.
     */
    public static void iceSpikes(Blueprint bp, int cx, int y, int cz, int spread, int count, int maxLength,
                                 boolean hanging, long seed) {
        Random r = new Random(seed);
        for (int[] p : Shapes.scatter(r, cx - spread, cz - spread, cx + spread, cz + spread, count, 2.5)) {
            int len = Math.max(2, maxLength / 3 + r.nextInt(Math.max(1, maxLength * 2 / 3)));
            iceSpike(bp, p[0], y, p[1], len, hanging, r.nextLong());
        }
    }
}
