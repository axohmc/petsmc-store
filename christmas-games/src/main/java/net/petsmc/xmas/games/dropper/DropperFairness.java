package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.games.dropper.DropperLevels.Level;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Static fairness check of a built level (DESIGN.md 4.3), run on the finished Blueprint so it checks
 * exactly the blocks that will be pasted.
 *
 * <h2>Model</h2>
 * <ul>
 *   <li>Each level declares its obstacle <b>layers</b> as data ({@link LayerSpec}: a y range, top to
 *       bottom). The first is the start ledge (the board), the last is the landing pool zone. A
 *       layer's mask is every collidable block in its y range ({@code Material.isCollidable}: light
 *       blocks, air and water are passable). The 1-block margin ring by the walls is always solid.</li>
 *   <li>Player: a 0.6 x 0.6 box; its centre is tracked on a 0.25-block grid. A centre is usable in a
 *       layer when the box overlaps only open blocks of that layer's mask and the centre block is part
 *       of a fully open {@code minHole x minHole} square (holes at least 3x3 on easy levels, 2x2 else).</li>
 *   <li>Falling (vanilla): per tick {@code vy = (vy - 0.08) * 0.98}, then move (gravity first: the
 *       conservative order, slightly less time). Walk-off from the board top with vy = 0.</li>
 *   <li>Steering between two layers (vanilla air strafe, NOT sprinting, starting from rest - the worst
 *       case): {@code v = (v + 0.02) * 0.91} with the position advancing by {@code v + 0.02} each tick,
 *       top speed about 0.22 b/t. Only the ticks after the head has cleared the upper layer and before
 *       the feet reach the lower layer count. The needed sideways move must be at most HALF of that
 *       reach (the fairness rule): reachable(lower) = usable cells within reach/2 of a reachable cell
 *       of the upper layer (straight line, never through a block hanging in the gap).</li>
 *   <li>Blocks inside a gap are allowed only when nothing can land on them: every such column must be
 *       capped by a solid block directly above (e.g. a lollipop stick under its disc).</li>
 *   <li>Start: board-side and board-tip centres within 0.8 of the board. Goal: a reachable centre over
 *       water in the pool zone.</li>
 *   <li>Overshoot slack (momentum): the "from rest" model assumes a player can stop exactly, but air
 *       drag leaves ~10x the last strafe speed as drift, so a keyboard player lands up to ~0.5 block
 *       past where they aimed. So a level also needs a <b>safe line</b>: at every layer a centre whose
 *       whole +/-0.5 square ({@link #TOL}) is usable, within the allowed move of the previous layer's
 *       safe centre. In practice: consecutive route openings must share at least a 2x2 column.</li>
 *   <li>PASS = a complete path AND a complete safe line exist. The report prints both.</li>
 * </ul>
 */
final class DropperFairness {

    /** An obstacle layer: blocks y in [yBottom, yTop]. */
    record LayerSpec(String label, int yTop, int yBottom) {
    }

    /** The outcome: pass flag, one log line, and a multi-line report with ASCII maps and a sample path. */
    record Result(boolean pass, String summary, String detail, List<double[]> path) {
    }

    static final double STEP = 0.25;
    /**
     * Overshoot tolerance in grid steps (2 x 0.25 = +/-0.5 block). Air drag keeps about 10x the last
     * strafe speed as drift after the key is let go, so a keyboard player lands up to ~0.5 block past
     * the spot they aimed for. Besides the strict "half the reach from rest" rule, every level must
     * therefore offer a chain of 1 x 1 block windows: at every layer a centre whose whole +/-0.5 square
     * is usable, reachable from the previous layer's window centre.
     */
    static final int TOL = 2;
    static final double HALF_W = 0.3;
    static final double STRAFE = 0.02, AIR_DRAG = 0.91;
    static final double GRAVITY = 0.08, FALL_DRAG = 0.98;
    private static final double EPS = 1e-6;

    private DropperFairness() {
    }

    // =====================================================================================
    // Physics
    // =====================================================================================

    /** Ticks until feet that start at rest at {@code feetStart} are at or below {@code y}. */
    static int ticksTo(double feetStart, double y) {
        double feet = feetStart, vy = 0;
        int n = 0;
        while (feet > y && n < 2000) {
            vy = (vy - GRAVITY) * FALL_DRAG;
            feet += vy;
            n++;
        }
        return n;
    }

    /** Horizontal distance covered in {@code ticks} of air strafing from rest (no sprint). */
    static double reach(int ticks) {
        double v = 0, s = 0;
        for (int i = 0; i < ticks; i++) {
            s += v + STRAFE;
            v = (v + STRAFE) * AIR_DRAG;
        }
        return s;
    }

    // =====================================================================================
    // Check
    // =====================================================================================

    static Result verify(Blueprint bp, Level lv, List<LayerSpec> layers) {
        int h = lv.h, size = 2 * h + 1;
        double lo = -h + 1 + HALF_W, hi = h - HALF_W;
        int n = (int) Math.floor((hi - lo) / STEP + EPS) + 1;
        StringBuilder out = new StringBuilder();
        String title = "Level " + (lv.index + 1) + " (" + lv.key + ")";
        out.append("==== ").append(title).append(" ledgeY=").append(lv.ledgeY).append(" h=").append(h)
                .append(" minHole=").append(lv.minHole).append(" ====\n");
        List<String> problems = new ArrayList<>();

        double feet0 = lv.ledgeY + 1;
        boolean[][] reach = null;
        boolean[][] robust = null;
        int[] robustCounts = new int[layers.size()];
        int[][] parent = null;
        List<int[][]> parents = new ArrayList<>();
        List<int[][]> robustParents = new ArrayList<>();
        List<boolean[][]> robustSets = new ArrayList<>();
        List<boolean[][]> reachSets = new ArrayList<>();
        int[] counts = new int[layers.size()];

        for (int li = 0; li < layers.size(); li++) {
            LayerSpec L = layers.get(li);
            boolean pool = li == layers.size() - 1;
            boolean[][] mask = mask(bp, lv, L.yBottom(), L.yTop());
            boolean[][] square = squares(mask, h, pool ? 1 : lv.minHole);
            boolean[][] ok = new boolean[n][n];
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++) {
                    double u = lo + i * STEP, w = lo + j * STEP;
                    if (!boxOpen(mask, h, u, w)) continue;
                    int cbx = (int) Math.floor(u) + h, cbz = (int) Math.floor(w) + h;
                    if (!square[cbx][cbz]) continue;
                    if (pool && !overWater(bp, lv, u, w)) continue;
                    ok[i][j] = true;
                }

            boolean[][] next = new boolean[n][n];
            boolean[][] robustNext = new boolean[n][n];
            int[][] par = new int[n][n];
            int[][] rpar = new int[n][n];
            String gapInfo;
            if (li == 0) {
                // start: next to the board (sides and tip), not overlapping it
                for (int i = 0; i < n; i++)
                    for (int j = 0; j < n; j++) {
                        double u = lo + i * STEP, w = lo + j * STEP;
                        double dx = Math.max(0, Math.max(-Level.BOARD_HALF - u, u - (Level.BOARD_HALF + 1)));
                        double dz = Math.max(0, Math.max(-h - w, w - (Level.BOARD_TIP + 1)));
                        if (Math.max(dx, dz) <= 0.8 && ok[i][j]) {
                            next[i][j] = true;
                            robustNext[i][j] = true; // standing on the board you can place yourself exactly
                            par[i][j] = -1;
                            rpar[i][j] = -1;
                        }
                    }
                gapInfo = "start";
            } else {
                LayerSpec A = layers.get(li - 1);
                int t1 = li == 1 ? 0 : ticksTo(feet0, A.yBottom() - 1.8);
                int t2 = ticksTo(feet0, L.yTop() + 1);
                int ticks = Math.max(0, t2 - t1 - 1);
                double allowed = reach(ticks) / 2.0;
                // blocks hanging in the gap: must be capped (nothing to land on) and block straight paths
                boolean[][] stray = new boolean[size][size];
                boolean anyStray = false;
                for (int lx = -h + 1; lx <= h - 1; lx++)
                    for (int lz = -h + 1; lz <= h - 1; lz++) {
                        int top = Integer.MIN_VALUE;
                        for (int y = A.yBottom() - 1; y > L.yTop(); y--) {
                            if (collidable(bp.get(lv.cx + lx, y, lv.cz + lz))) {
                                top = Math.max(top, y);
                            }
                        }
                        if (top == Integer.MIN_VALUE) continue;
                        stray[lx + h][lz + h] = true;
                        anyStray = true;
                        if (!collidable(bp.get(lv.cx + lx, top + 1, lv.cz + lz))) {
                            problems.add("exposed block at " + (lv.cx + lx) + "," + top + "," + (lv.cz + lz)
                                    + " between " + A.label() + " and " + L.label());
                        }
                    }
                gapInfo = String.format(Locale.ROOT, "gap %d ticks, reach %.2f, allowed %.2f%s", ticks, reach(ticks),
                        allowed, anyStray ? ", capped blocks in gap" : "");
                int m = (int) Math.floor(allowed / STEP + EPS);
                double a2 = (allowed + EPS) * (allowed + EPS);
                // a centre with a whole 1 x 1 block square of usable centres round it (+/-0.5 slack)
                boolean[][] wide = new boolean[n][n];
                for (int i = TOL; i < n - TOL; i++)
                    for (int j = TOL; j < n - TOL; j++) {
                        boolean all = true;
                        for (int di = -TOL; di <= TOL && all; di++)
                            for (int dj = -TOL; dj <= TOL && all; dj++) if (!ok[i + di][j + dj]) all = false;
                        wide[i][j] = all;
                    }
                for (int i = 0; i < n; i++)
                    for (int j = 0; j < n; j++) {
                        if (!ok[i][j]) continue;
                        double best = Double.MAX_VALUE;
                        int bestIdx = -1;
                        boolean viaRobust = false;
                        for (int di = -m; di <= m; di++)
                            for (int dj = -m; dj <= m; dj++) {
                                int ri = i + di, rj = j + dj;
                                if (ri < 0 || rj < 0 || ri >= n || rj >= n || !reach[ri][rj]) continue;
                                double d2 = (di * STEP) * (di * STEP) + (dj * STEP) * (dj * STEP);
                                if (d2 > a2) continue;
                                boolean fromRobust = wide[i][j] && robust[ri][rj];
                                if (d2 >= best && !(fromRobust && !viaRobust)) continue;
                                if (anyStray && !segmentClear(stray, h, lo + ri * STEP, lo + rj * STEP,
                                        lo + i * STEP, lo + j * STEP)) continue;
                                if (d2 < best) {
                                    best = d2;
                                    bestIdx = ri * n + rj;
                                }
                                if (fromRobust && !viaRobust) rpar[i][j] = ri * n + rj;
                                viaRobust |= fromRobust;
                            }
                        if (bestIdx >= 0) {
                            next[i][j] = true;
                            par[i][j] = bestIdx;
                        }
                        robustNext[i][j] = viaRobust;
                    }
            }
            robust = robustNext;
            robustParents.add(rpar);
            robustSets.add(robustNext);
            int rc = 0;
            for (boolean[] row : robustNext) for (boolean b : row) if (b) rc++;
            robustCounts[li] = rc;
            reach = next;
            parent = par;
            parents.add(par);
            reachSets.add(next);
            int c = 0;
            for (boolean[] row : next) for (boolean b : row) if (b) c++;
            counts[li] = c;
            out.append(String.format(Locale.ROOT, "-- %s y%d..%d (%s): %d reachable centres, %d with +/-0.5 slack\n",
                    L.label(), L.yBottom(), L.yTop(), gapInfo, c, robustCounts[li]));
            out.append(ascii(mask, h, next, n, lo, pool ? waterMask(bp, lv) : null));
            if (c == 0) {
                problems.add("no reachable spot at " + L.label());
                break;
            }
            if (robustCounts[li] == 0) {
                problems.add("no 1-block-wide line at " + L.label() + " (an overshoot of 0.5 would splat)");
                break;
            }
        }

        boolean pass = problems.isEmpty();
        List<double[]> path = new ArrayList<>();
        if (pass) {
            // a sample path: the most central reachable pool spot, back up through the parents
            int last = layers.size() - 1;
            boolean[][] r = reachSets.get(last);
            int bi = -1, bj = -1;
            double bestScore = -1;
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++) {
                    if (!r[i][j]) continue;
                    int around = 0;
                    for (int di = -4; di <= 4; di++)
                        for (int dj = -4; dj <= 4; dj++) {
                            int a = i + di, b = j + dj;
                            if (a >= 0 && b >= 0 && a < n && b < n && r[a][b]) around++;
                        }
                    if (around > bestScore) {
                        bestScore = around;
                        bi = i;
                        bj = j;
                    }
                }
            int ci = bi, cj = bj;
            for (int li = last; li >= 0 && ci >= 0; li--) {
                path.add(0, new double[]{lv.cx + lo + ci * STEP, layers.get(li).yTop() + 1, lv.cz + lo + cj * STEP});
                int p = parents.get(li)[ci][cj];
                if (p < 0) break;
                ci = p / n;
                cj = p % n;
            }
            out.append("sample path (world x, top y, z):");
            for (double[] p : path) out.append(String.format(Locale.ROOT, " (%.2f, %.0f, %.2f)", p[0], p[1], p[2]));
            out.append('\n');
            // the safe line: window centres with +/-0.5 slack at every layer (aim here)
            boolean[][] rs = robustSets.get(last);
            int si = -1, sj = -1;
            double sBest = Double.MAX_VALUE;
            double mi = 0, mj = 0;
            int cnt = 0;
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++) if (rs[i][j]) { mi += i; mj += j; cnt++; }
            if (cnt > 0) {
                mi /= cnt;
                mj /= cnt;
                for (int i = 0; i < n; i++)
                    for (int j = 0; j < n; j++) {
                        if (!rs[i][j]) continue;
                        double d = (i - mi) * (i - mi) + (j - mj) * (j - mj);
                        if (d < sBest) { sBest = d; si = i; sj = j; }
                    }
                List<double[]> safe = new ArrayList<>();
                for (int li = last; li >= 0 && si >= 0; li--) {
                    safe.add(0, new double[]{lv.cx + lo + si * STEP, layers.get(li).yTop() + 1, lv.cz + lo + sj * STEP});
                    int p = robustParents.get(li)[si][sj];
                    if (p < 0) break;
                    si = p / n;
                    sj = p % n;
                }
                out.append("safe line, +/-0.5 slack (world x, top y, z):");
                for (double[] p : safe) out.append(String.format(Locale.ROOT, " (%.2f, %.0f, %.2f)", p[0], p[1], p[2]));
                out.append('\n');
            }
        }
        StringBuilder sum = new StringBuilder(title + ": " + (pass ? "PASS" : "FAIL") + " (" + layers.size() + " layers, reachable");
        for (int c : counts) sum.append(' ').append(c);
        sum.append("; with +/-0.5 slack");
        for (int c : robustCounts) sum.append(' ').append(c);
        sum.append(')');
        if (!pass) sum.append(" ").append(String.join("; ", problems));
        out.append(sum).append('\n');
        return new Result(pass, sum.toString(), out.toString(), path);
    }

    // =====================================================================================
    // Helpers
    // =====================================================================================

    /**
     * True when a player can stand on / bump into the block. Material.isCollidable() is true for the
     * invisible LIGHT block (its flag is set though its shape is empty), so that one is excluded by hand.
     */
    static boolean collidable(BlockData d) {
        if (d == null) return false;
        Material m = d.getMaterial();
        return m != Material.LIGHT && m.isCollidable();
    }

    /** Solid columns of the interior over y in [y1, y2]; the margin ring is always solid. Index [lx+h][lz+h]. */
    static boolean[][] mask(Blueprint bp, Level lv, int y1, int y2) {
        int h = lv.h, size = 2 * h + 1;
        boolean[][] m = new boolean[size][size];
        for (int lx = -h; lx <= h; lx++)
            for (int lz = -h; lz <= h; lz++) {
                if (Math.abs(lx) == h || Math.abs(lz) == h) {
                    m[lx + h][lz + h] = true;
                    continue;
                }
                for (int y = y1; y <= y2; y++) {
                    if (collidable(bp.get(lv.cx + lx, y, lv.cz + lz))) {
                        m[lx + h][lz + h] = true;
                        break;
                    }
                }
            }
        return m;
    }

    /** Blocks that belong to a fully open k x k square. */
    static boolean[][] squares(boolean[][] mask, int h, int k) {
        int size = 2 * h + 1;
        boolean[][] s = new boolean[size][size];
        for (int a = 0; a + k <= size; a++)
            for (int b = 0; b + k <= size; b++) {
                boolean open = true;
                for (int i = 0; i < k && open; i++)
                    for (int j = 0; j < k && open; j++) if (mask[a + i][b + j]) open = false;
                if (!open) continue;
                for (int i = 0; i < k; i++) for (int j = 0; j < k; j++) s[a + i][b + j] = true;
            }
        return s;
    }

    /** True when the player box centred on local (u, w) overlaps only open blocks. */
    static boolean boxOpen(boolean[][] mask, int h, double u, double w) {
        int x1 = (int) Math.floor(u - HALF_W), x2 = (int) Math.floor(u + HALF_W - EPS);
        int z1 = (int) Math.floor(w - HALF_W), z2 = (int) Math.floor(w + HALF_W - EPS);
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                if (x < -h || x > h || z < -h || z > h) return false;
                if (mask[x + h][z + h]) return false;
            }
        return true;
    }

    private static boolean overWater(Blueprint bp, Level lv, double u, double w) {
        int x1 = (int) Math.floor(u - HALF_W), x2 = (int) Math.floor(u + HALF_W - EPS);
        int z1 = (int) Math.floor(w - HALF_W), z2 = (int) Math.floor(w + HALF_W - EPS);
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                BlockData d = bp.get(lv.cx + x, DropperLevels.WATER_TOP, lv.cz + z);
                if (d == null || d.getMaterial() != Material.WATER) return false;
            }
        return true;
    }

    private static boolean[][] waterMask(Blueprint bp, Level lv) {
        int h = lv.h;
        boolean[][] m = new boolean[2 * h + 1][2 * h + 1];
        for (int lx = -h; lx <= h; lx++)
            for (int lz = -h; lz <= h; lz++) {
                BlockData d = bp.get(lv.cx + lx, DropperLevels.WATER_TOP, lv.cz + lz);
                m[lx + h][lz + h] = d != null && d.getMaterial() == Material.WATER;
            }
        return m;
    }

    /** The straight move from (u1,w1) to (u2,w2) never puts the box into a column marked in {@code stray}. */
    private static boolean segmentClear(boolean[][] stray, int h, double u1, double w1, double u2, double w2) {
        double len = Math.hypot(u2 - u1, w2 - w1);
        int steps = Math.max(1, (int) Math.ceil(len / 0.1));
        for (int s = 0; s <= steps; s++) {
            double t = s / (double) steps;
            if (!boxOpen(stray, h, u1 + (u2 - u1) * t, w1 + (w2 - w1) * t)) return false;
        }
        return true;
    }

    /** One char per block: '+' margin, '#' solid, '*' reachable, '.' open ('~' open water in the pool). */
    private static String ascii(boolean[][] mask, int h, boolean[][] reach, int n, double lo, boolean[][] water) {
        int size = 2 * h + 1;
        boolean[][] hit = new boolean[size][size];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) {
                if (!reach[i][j]) continue;
                int bx = (int) Math.floor(lo + i * STEP) + h, bz = (int) Math.floor(lo + j * STEP) + h;
                hit[bx][bz] = true;
            }
        StringBuilder b = new StringBuilder();
        b.append("    x ").append(-h).append(" .. ").append(h).append("  (north = top, board on the top edge)\n");
        for (int lz = -h; lz <= h; lz++) {
            b.append(String.format(Locale.ROOT, "%4d ", lz));
            for (int lx = -h; lx <= h; lx++) {
                char c;
                if (Math.abs(lx) == h || Math.abs(lz) == h) c = '+';
                else if (hit[lx + h][lz + h]) c = '*';
                else if (mask[lx + h][lz + h]) c = '#';
                else if (water != null && water[lx + h][lz + h]) c = '~';
                else c = '.';
                b.append(c);
            }
            b.append('\n');
        }
        return b.toString();
    }
}
