package net.petsmc.xmas.games.sneak;

import net.petsmc.xmas.build.Dir;

import java.util.ArrayList;
import java.util.List;

/**
 * One family's house in the village: its footprint, orientation, varied roof/chimney height,
 * interior layout variant, and gameplay spots, all in village-local coordinates.
 * <p>Local frame: {@code lx} runs along the front wall (0..w-1 inside), {@code lz} runs from the back
 * wall (lz 0 = the row against it) to the front wall (lz D-1 = the row inside the door). Walls are at
 * lx -1 / w and lz -1 / D. The door is at the middle of the front wall and faces {@link #f}.
 */
final class SneakHouse {

    static final int D = 9;
    static final int FLOOR = 64;
    static final int TOP = 70;
    /** Default/reference ridge height. Individual houses vary via {@link #ridgeY}. */
    static final int RIDGE = TOP + 7;
    /** Maximum chimney height across all houses (used as upper bound check). */
    static final int CHIMNEY = TOP + 8;

    /** A watcher: name key (messages sneak.watchers.&lt;key&gt;), kid or parent, speed factor, doze chance, path. */
    record WatcherSpec(String nameKey, boolean kid, double speed, double doze, int[][] path) {
    }

    final int index, cx, cz, w, style;
    final int ridgeY, chimneyY;
    final Dir f;
    final boolean mirror;
    final List<WatcherSpec> watchers;
    final int mid;
    /** Fireplace drop column (lx), tree trunk (tx, tz), delivery spot (sx, sz). */
    final int fx = 3, tx, tz = 5, sx, sz = 5;
    /** First lx and width (1 or 2) of the 2-high interior cover island (all houses now have cover!). */
    final int island, islandW;
    /** Left wall furniture: beds (w >= 13) or living/kitchen nook. */
    final boolean beds;

    SneakHouse(int index, int cx, int cz, Dir f, int w, boolean mirror, int style,
               int ridgeY, int chimneyY, List<WatcherSpec> watchers) {
        this.index = index;
        this.cx = cx;
        this.cz = cz;
        this.f = f;
        this.w = w;
        this.mirror = mirror;
        this.style = style;
        this.ridgeY = ridgeY;
        this.chimneyY = chimneyY;
        this.watchers = watchers;
        this.mid = (w - 1) / 2;
        this.tx = w - 3;
        this.sx = w - 6;
        this.beds = w >= 13;
        // Every house (including houses 1-2!) gets a 2-block-tall cover partition at lz = 5
        if (w >= 15) {
            this.island = 5;
            this.islandW = 2;
        } else if (w >= 13) {
            this.island = 4;
            this.islandW = 2;
        } else {
            this.island = 3;
            this.islandW = 1;
        }
    }

    // ------------------------------------------------------------------ frame

    /** World-local x of a local cell. */
    int x(int lx, int lz) {
        int a = mirror ? w - 1 - lx : lx;
        Dir r = f.right();
        return cx + r.dx * (a - (w - 1) / 2) + f.dx * (lz - (D - 1) / 2);
    }

    /** World-local z of a local cell. */
    int z(int lx, int lz) {
        int a = mirror ? w - 1 - lx : lx;
        Dir r = f.right();
        return cz + r.dz * (a - (w - 1) / 2) + f.dz * (lz - (D - 1) / 2);
    }

    /** World direction of +lx. */
    Dir side() {
        return mirror ? f.right().opposite() : f.right();
    }

    /** World direction of a local step (one axis only). */
    Dir dir(int dlx, int dlz) {
        if (dlz > 0) return f;
        if (dlz < 0) return f.opposite();
        return dlx >= 0 ? side() : side().opposite();
    }

    /** World axis ('x'/'z') of the local lx axis. */
    char axisX() {
        return side().axis().charAt(0);
    }

    /** World axis of the local lz axis. */
    char axisZ() {
        return f.axis().charAt(0);
    }

    // ------------------------------------------------------------------ gameplay spots (village-local)

    /** The glowing floor block (x, y, z): stand on it to deliver. */
    int[] spot() {
        return new int[]{x(sx, sz), FLOOR, z(sx, sz)};
    }

    /** Where a spotted Santa lands: on the roof just uphill of the chimney, facing it. {x, y, z, yaw}. */
    double[] roofSpot() {
        return new double[]{x(fx, 2) + 0.5, chimneyY + 1.0, z(fx, 2) + 0.5, f.opposite().yaw};
    }

    /** Top of the chimney hole (particles). */
    double[] chimneyTop() {
        return new double[]{x(fx, 0) + 0.5, chimneyY + 1.1, z(fx, 0) + 0.5};
    }

    /** The name plate in front of the wall above the door: {x, y, z, yaw}. */
    double[] doorDisplay() {
        double px = x(mid, D) + 0.5 + f.dx * 1.56, pz = z(mid, D) + 0.5 + f.dz * 1.56;
        return new double[]{px, TOP - 1 + 0.02, pz, f.yaw};
    }

    /** Outer footprint {minX, maxX, minZ, maxZ} (walls included). */
    int[] bounds() {
        int ax = Math.min(x(-1, -1), x(w, D)), bx = Math.max(x(-1, -1), x(w, D));
        int az = Math.min(z(-1, -1), z(w, D)), bz = Math.max(z(-1, -1), z(w, D));
        return new int[]{ax, bx, az, bz};
    }

    /** Ridge end cells (x, z) at both gable overhangs: lx -2 and lx w+1, lz 4. */
    int[][] ridgeEnds() {
        return new int[][]{{x(-2, 4), z(-2, 4)}, {x(w + 1, 4), z(w + 1, 4)}};
    }

    /** Eave light bulbs under both overhangs: {x, y, z, colour index}. Lit on delivery. */
    List<int[]> roofLights() {
        List<int[]> out = new ArrayList<>();
        int c = index;
        for (int lx = -2; lx <= w + 1; lx += 2) {
            if (lx == ladderX()) continue;
            out.add(new int[]{x(lx, -2), TOP, z(lx, -2), c++});
            out.add(new int[]{x(lx, D + 1), TOP, z(lx, D + 1), c++});
        }
        return out;
    }

    /** Presents that appear under the tree on delivery: {x, y, z, box index, bow index or -1}. */
    List<int[]> presents() {
        int[][] cells = {{tx - 1, tz, 0, 0}, {tx + 1, tz, 1, 1}, {tx, tz - 1, 2, 2}, {tx, tz + 1, 3, -1},
                {tx - 1, tz - 1, 4, -1}, {tx + 1, tz + 1, 5, 3}};
        List<int[]> out = new ArrayList<>();
        for (int[] c : cells) out.add(new int[]{x(c[0], c[1]), FLOOR + 1, z(c[0], c[1]), c[2], c[3]});
        return out;
    }

    /** Exterior back ladder column (lx). */
    int ladderX() {
        return w - 2;
    }

    /** Watcher path in village-local cell centres: {x, z, pause}. */
    double[][] path(WatcherSpec s) {
        double[][] out = new double[s.path().length][];
        for (int i = 0; i < s.path().length; i++) {
            int[] c = s.path()[i];
            out[i] = new double[]{x(c[0], c[1]) + 0.5, z(c[0], c[1]) + 0.5, c[2]};
        }
        return out;
    }
}
