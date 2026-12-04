package net.petsmc.xmas.games.dropper;

import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.games.dropper.DropperLevels.Stage;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Static fairness verifier for a built {@link Stage}, run on the finished {@link Blueprint} before
 * pasting. Any FAIL aborts the map build (the core computes the blueprint before clearing the old map).
 *
 * <h2>Model (v5)</h2>
 * <ul>
 *   <li><b>Grid &amp; state:</b> player centre {@code (u, w)} on a 0.25-block grid aligned to block
 *       centres ({@code int + 0.00 / 0.25 / 0.50 / 0.75}) plus a 2D sideways-velocity bucket
 *       {@code (vxBucket, vzBucket)} in {@code {-1, 0, +1}} (9 velocity states).</li>
 *   <li><b>Physics:</b> vanilla fall {@code vy = (vy - 0.08) * 0.98}. Between layer A and layer L,
 *       only ticks after the head clears A and before the feet reach L count. The first
 *       {@link #REACTION_TICKS} (5 ticks = 0.25 s) coast with air drag {@code 0.91}; the remaining
 *       ticks apply full air strafe ({@code 0.02} on easy, {@code 0.026} sprint on medium/hard)
 *       within a Euclidean input circle.</li>
 *   <li><b>Openings:</b> each layer declares an {@link OpeningSpec}: {@code OPEN_3X3} (easy),
 *       {@code OPEN_2X2} or {@code OPEN_1X2} (medium), or {@code OPEN_1X1} (hard).</li>
 *   <li><b>Safe-line tolerance:</b> inflated 0.6x0.6 player box must remain open under overshoot
 *       {@code +/-0.50} (easy), {@code +/-0.30} (medium; {@code +/-0.15} on the 1-wide axis of a
 *       {@code 1x2} slot), or {@code +/-0.15} (hard; a 1x1 hole leaves +/-0.20 clearance).</li>
 *   <li><b>Two valid lines:</b> after finding a primary safe line, a second pass verifies another
 *       complete safe line exists that differs from the primary line by at least {@link #ALT_LINE_DIST}
 *       (2.0 blocks) at some layer.</li>
 *   <li><b>Gap &amp; margin rules:</b> the 1-block margin ring is always solid; any solid block
 *       hanging in a gap between layers must be capped directly above (nothing to land on) and may not
 *       intersect the straight segment between layers.</li>
 * </ul>
 */
final class DropperFairness {

    /** Per-layer minimum opening requirement. */
    enum OpeningSpec {
        OPEN_3X3("3x3"),
        OPEN_2X2("2x2"),
        OPEN_1X2("1x2"),
        OPEN_1X1("1x1");

        final String text;

        OpeningSpec(String text) {
            this.text = text;
        }

        static OpeningSpec defaultFor(String difficulty) {
            return switch (difficulty) {
                case DropperLevels.EASY -> OPEN_3X3;
                case DropperLevels.MEDIUM -> OPEN_2X2;
                default -> OPEN_1X1;
            };
        }
    }

    /** An obstacle layer: blocks y in [yBottom, yTop], with its opening spec. */
    record LayerSpec(String label, int yTop, int yBottom, OpeningSpec opening) {
        LayerSpec(String label, int yTop, int yBottom) {
            this(label, yTop, yBottom, OpeningSpec.OPEN_1X1);
        }
    }

    /** Verification result: pass flag, one-line summary, full ASCII report, and primary/alternate safe lines. */
    record Result(boolean pass, String summary, String detail, List<double[]> safeLine1, List<double[]> safeLine2) {
    }

    static final double STEP = 0.25;
    static final double HALF_W = 0.30;
    static final double STRAFE = 0.02;
    static final double SPRINT_STRAFE = 0.026;
    static final double AIR_DRAG = 0.91;
    static final double GRAVITY = 0.08;
    static final double FALL_DRAG = 0.98;
    static final int REACTION_TICKS = 5;
    /** Conservative velocity represented by bucket -1 / +1 (blocks/tick). */
    static final double BUCKET_VEL = 0.12;
    static final double BUCKET_THRESH = 0.055;
    static final double ALT_LINE_DIST = 2.0;
    private static final double EPS = 1e-6;

    private DropperFairness() {
    }

    // =====================================================================================
    // Physics
    // =====================================================================================

    /**
     * Verifies 3D falling-physics reachability for a full-height {@code .xdrop} shaft directly
     * against the built {@link Blueprint}: simulates Minecraft gravity + conservative horizontal
     * steering from the diving-board jump edge down to the bottom water catch pool.
     */
    static Result checkXdrop(Blueprint bp, Stage st) {
        int x0 = st.originX(), z0 = st.originZ();
        int W = 39, D = 39;
        java.util.Set<Integer> cur = new java.util.HashSet<>();
        for (int dx = st.jumpEdge; dx < Math.min(W - 2, st.jumpEdge + 5); dx++) {
            for (int dz = 16; dz <= 22; dz++) {
                if (isPassableData(bp.get(x0 + dx, st.ledgeY + 1, z0 + dz))) {
                    cur.add((dx << 8) | dz);
                }
            }
        }
        double vy = 0.0;
        double yf = st.ledgeY + 1.0;
        int stepY = st.ledgeY + 1;
        double steer = 0.0;
        java.util.Set<Integer> waterHits = new java.util.HashSet<>();
        int[] ndx = {0, 1, -1, 0, 0};
        int[] ndz = {0, 0, 0, 1, -1};

        for (int tick = 0; tick < 260 && !cur.isEmpty(); tick++) {
            vy = (vy - GRAVITY) * FALL_DRAG;
            double nextYf = yf + vy;
            int nextY = Math.max(st.poolY - 1, (int) Math.floor(nextYf));
            steer += 0.34;
            boolean move = steer >= 1.0;
            if (move) steer -= 1.0;

            java.util.Set<Integer> nxt = new java.util.HashSet<>();
            int lim = move ? 5 : 1;
            for (int packed : cur) {
                int cx = packed >> 8, cz = packed & 0xFF;
                for (int d = 0; d < lim; d++) {
                    int nx = cx + ndx[d], nz = cz + ndz[d];
                    if (nx < 1 || nx >= W - 1 || nz < 1 || nz >= D - 1) continue;
                    boolean ok = true;
                    boolean landed = false;
                    for (int yy = stepY; yy >= nextY; yy--) {
                        BlockData bd = bp.get(x0 + nx, yy, z0 + nz);
                        if (bd != null && bd.getMaterial() == Material.WATER) {
                            waterHits.add((nx << 8) | nz);
                            landed = true;
                            break;
                        }
                        if (!isPassableData(bd)) {
                            ok = false;
                            break;
                        }
                    }
                    if (ok && !landed) nxt.add((nx << 8) | nz);
                }
            }
            cur = nxt;
            yf = nextYf;
            stepY = nextY;
            if (!waterHits.isEmpty() || stepY <= st.poolY - 1) break;
        }
        boolean pass = !waterHits.isEmpty();
        String summary = st.id() + " [" + st.difficulty + "]: " + (pass ? "PASS" : "FAIL")
                + " (drop=" + st.fallHeight() + " blk, reachable water cells=" + waterHits.size() + ")";
        return new Result(pass, summary, summary + "\n", List.of(), List.of());
    }

    private static boolean isPassableData(BlockData bd) {
        if (bd == null) return true;
        Material m = bd.getMaterial();
        return m.isAir() || m == Material.WATER || m == Material.SNOW || m == Material.LIGHT
                || m.name().endsWith("_CARPET");
    }

    /** Ticks until feet starting at rest at {@code feetStart} reach {@code <= y}. */
    static int ticksTo(double feetStart, double y) {
        return ticksTo(feetStart, y, GRAVITY);
    }

    static int ticksTo(double feetStart, double y, double gravity) {
        double feet = feetStart, vy = 0;
        int n = 0;
        while (feet > y && n < 2400) {
            vy = (vy - gravity) * FALL_DRAG;
            feet += vy;
            n++;
        }
        return n;
    }

    /** Horizontal distance covered in {@code ticks} of full air strafing from rest. */
    static double reach(int ticks, double strafe) {
        double v = 0, s = 0;
        for (int i = 0; i < ticks; i++) {
            s += v + strafe;
            v = (v + strafe) * AIR_DRAG;
        }
        return s;
    }

    /** Ending horizontal velocity after {@code ticks} of constant strafing from rest. */
    static double endVel(int ticks, double strafe) {
        double v = 0;
        for (int i = 0; i < ticks; i++) v = (v + strafe) * AIR_DRAG;
        return v;
    }

    /** Drift distance over {@code ticks} with zero input starting from {@code v0}. */
    static double drift(double v0, int ticks) {
        double v = v0, s = 0;
        for (int i = 0; i < ticks; i++) {
            s += v;
            v *= AIR_DRAG;
        }
        return s;
    }

    private static double bucketVel(int b) {
        return b == 0 ? 0.0 : b < 0 ? -BUCKET_VEL : BUCKET_VEL;
    }

    private static int velBucket(double v) {
        if (v < -BUCKET_THRESH) return -1;
        if (v > BUCKET_THRESH) return 1;
        return 0;
    }

    static double difficultyTolerance(String diff) {
        return switch (diff) {
            case DropperLevels.EASY -> 0.50;
            case DropperLevels.MEDIUM -> 0.30;
            default -> 0.15;
        };
    }

    static double difficultyStrafe(String diff) {
        return DropperLevels.EASY.equals(diff) ? STRAFE : SPRINT_STRAFE;
    }

    // =====================================================================================
    // Verify
    // =====================================================================================

    static Result verify(Blueprint bp, Stage st, List<LayerSpec> layers) {
        int h = st.h, size = 2 * h + 1;
        // Quarter-block grid aligned to block centres: -h + 1.50 .. h - 0.50
        double lo = -h + 1.50;
        double hi = h - 0.50;
        int n = (int) Math.round((hi - lo) / STEP) + 1;
        double diffTol = difficultyTolerance(st.difficulty);
        double strafe = difficultyStrafe(st.difficulty);
        // Conservative usable reach factor so players have real steering headroom
        double reachScale = DropperLevels.EASY.equals(st.difficulty) ? 0.72
                : DropperLevels.MEDIUM.equals(st.difficulty) ? 0.80 : 0.88;

        String title = "Map " + (st.levelIndex + 1) + " (" + st.levelKey + ") Stage " + (st.stageIndex + 1);
        StringBuilder out = new StringBuilder();
        out.append("==== ").append(title).append(" cx=").append(st.cx).append(" cz=").append(st.cz)
                .append(" ledgeY=").append(st.ledgeY).append(" poolY=").append(st.poolY)
                .append(" fall=").append(st.fallHeight()).append(" h=").append(h)
                .append(" diff=").append(st.difficulty).append(" tol=+/-").append(diffTol).append(" ====\n");

        List<String> problems = new ArrayList<>();
        int Lcount = layers.size();

        // State per layer: [i][j] bitmask of reachable 9 velocity buckets (bit = (vx+1)*3 + (vz+1))
        int[][][] reachBits = new int[Lcount][n][n];
        int[][][] safeBits = new int[Lcount][n][n];
        // Parent pointers for safe line 1: packed ((prevI * n + prevJ) * 9 + prevV)
        int[][][][] safeParent = new int[Lcount][n][n][9];
        boolean[][][] safeOkAll = new boolean[Lcount][n][n];
        boolean[][][] strayAll = new boolean[Lcount][][];
        int[] gapTicksArr = new int[Lcount];
        double[] reachArr = new double[Lcount];
        int[] reachCounts = new int[Lcount];
        int[] safeCounts = new int[Lcount];

        double feet0 = st.ledgeY + 1.0;

        for (int li = 0; li < Lcount; li++) {
            LayerSpec L = layers.get(li);
            boolean pool = li == Lcount - 1;
            OpeningSpec spec = pool ? OpeningSpec.OPEN_1X1 : L.opening();
            boolean[][] mask = mask(bp, st, L.yBottom(), L.yTop());
            boolean[][] openSpec = openingMask(mask, h, spec);
            boolean[][] ok = new boolean[n][n];
            boolean[][] safeOk = new boolean[n][n];

            for (int i = 0; i < n; i++) {
                double u = lo + i * STEP;
                for (int j = 0; j < n; j++) {
                    double w = lo + j * STEP;
                    if (!boxOpen(mask, h, u, w, HALF_W, HALF_W)) continue;
                    int cbx = (int) Math.floor(u) + h, cbz = (int) Math.floor(w) + h;
                    if (cbx < 0 || cbz < 0 || cbx >= size || cbz >= size || !openSpec[cbx][cbz]) continue;
                    if (pool && !overWater(bp, st, u, w)) continue;
                    ok[i][j] = true;
                    if (li == 0) {
                        safeOk[i][j] = true;
                    } else if (pool) {
                        safeOk[i][j] = overWaterTol(bp, st, u, w, HALF_W + diffTol);
                    } else {
                        safeOk[i][j] = safeOpen(mask, h, u, w, spec, diffTol);
                    }
                }
            }
            safeOkAll[li] = safeOk;

            String gapInfo;
            if (li == 0) {
                for (int i = 0; i < n; i++) {
                    double u = lo + i * STEP;
                    for (int j = 0; j < n; j++) {
                        double w = lo + j * STEP;
                        double dx = Math.max(0, Math.max(-Stage.BOARD_HALF - u, u - (Stage.BOARD_HALF + 1)));
                        double dz = Math.max(0, Math.max(-h - w, w - (st.boardTip + 1)));
                        if (Math.max(dx, dz) <= 0.85 && ok[i][j]) {
                            int v0 = 4; // (0, 0)
                            reachBits[0][i][j] = 1 << v0;
                            safeBits[0][i][j] = 1 << v0;
                            safeParent[0][i][j][v0] = -1;
                        }
                    }
                }
                gapInfo = "start";
            } else {
                LayerSpec A = layers.get(li - 1);
                int t1 = li == 1 ? 0 : ticksTo(feet0, A.yBottom() - 1.8);
                int t2 = ticksTo(feet0, L.yTop() + 1.0);
                int gapTicks = Math.max(0, t2 - t1 - 1);
                int steerTicks = Math.max(0, gapTicks - (li == 1 ? 2 : REACTION_TICKS));
                double R = reach(steerTicks, strafe) * reachScale;
                double maxEndV = endVel(steerTicks, strafe);
                gapTicksArr[li] = gapTicks;
                reachArr[li] = R;

                boolean[][] stray = new boolean[size][size];
                boolean anyStray = false;
                for (int lx = -h + 1; lx <= h - 1; lx++) {
                    for (int lz = -h + 1; lz <= h - 1; lz++) {
                        int top = Integer.MIN_VALUE;
                        for (int y = A.yBottom() - 1; y > L.yTop(); y--) {
                            if (collidable(bp.get(st.cx + lx, y, st.cz + lz))) {
                                top = Math.max(top, y);
                            }
                        }
                        if (top == Integer.MIN_VALUE) continue;
                        stray[lx + h][lz + h] = true;
                        anyStray = true;
                        if (!collidable(bp.get(st.cx + lx, top + 1, st.cz + lz))) {
                            problems.add("exposed block at " + (st.cx + lx) + "," + top + "," + (st.cz + lz)
                                    + " between " + A.label() + " and " + L.label());
                        }
                    }
                }
                strayAll[li] = anyStray ? stray : null;
                gapInfo = String.format(Locale.ROOT, "gap %dt, steer %dt, R=%.2f, open=%s%s",
                        gapTicks, steerTicks, R, spec.text, anyStray ? ", capped-in-gap" : "");

                // Precompute drift & decay for each of 9 velocity buckets
                double[] dxDrift = new double[9];
                double[] dzDrift = new double[9];
                double[] vxDecay = new double[9];
                double[] vzDecay = new double[9];
                double decayAll = Math.pow(AIR_DRAG, gapTicks);
                for (int vb = 0; vb < 9; vb++) {
                    double vx0 = bucketVel(vb / 3 - 1);
                    double vz0 = bucketVel(vb % 3 - 1);
                    dxDrift[vb] = drift(vx0, gapTicks);
                    dzDrift[vb] = drift(vz0, gapTicks);
                    vxDecay[vb] = vx0 * decayAll;
                    vzDecay[vb] = vz0 * decayAll;
                }

                // Propagate from previous layer (push from reachable cells: super fast)
                double R2 = (R + 0.16) * (R + 0.16);
                int rad = (int) Math.ceil((R + 0.25) / STEP);
                int[][] prevReach = reachBits[li - 1];
                int[][] prevSafe = safeBits[li - 1];

                for (int pi = 0; pi < n; pi++) {
                    double u0 = lo + pi * STEP;
                    for (int pj = 0; pj < n; pj++) {
                        int rb = prevReach[pi][pj];
                        int sb = prevSafe[pi][pj];
                        if (rb == 0 && sb == 0) continue;
                        double w0 = lo + pj * STEP;
                        for (int vb = 0; vb < 9; vb++) {
                            boolean isR = (rb & (1 << vb)) != 0;
                            boolean isS = (sb & (1 << vb)) != 0;
                            if (!isR && !isS) continue;
                            double cu = u0 + dxDrift[vb], cw = w0 + dzDrift[vb];
                            int ci = (int) Math.round((cu - lo) / STEP);
                            int cj = (int) Math.round((cw - lo) / STEP);
                            int i0 = Math.max(0, ci - rad), i1 = Math.min(n - 1, ci + rad);
                            int j0 = Math.max(0, cj - rad), j1 = Math.min(n - 1, cj + rad);
                            int packedPrev = (pi * n + pj) * 9 + vb;
                            for (int i = i0; i <= i1; i++) {
                                double u = lo + i * STEP;
                                double du = u - cu;
                                double du2 = du * du;
                                if (du2 > R2) continue;
                                for (int j = j0; j <= j1; j++) {
                                    if (!ok[i][j]) continue;
                                    double w = lo + j * STEP;
                                    double dw = w - cw;
                                    if (du2 + dw * dw > R2) continue;
                                    if (anyStray && !segmentClear(stray, h, u0, w0, u, w)) continue;
                                    double ux = R > EPS ? Math.max(-1, Math.min(1, du / R)) : 0;
                                    double uz = R > EPS ? Math.max(-1, Math.min(1, dw / R)) : 0;
                                    int nvb = (velBucket(vxDecay[vb] + ux * maxEndV) + 1) * 3
                                            + (velBucket(vzDecay[vb] + uz * maxEndV) + 1);
                                    int bit = 1 << nvb;
                                    if (isR) reachBits[li][i][j] |= bit;
                                    if (isS && safeOk[i][j]) {
                                        if ((safeBits[li][i][j] & bit) == 0) {
                                            safeBits[li][i][j] |= bit;
                                            safeParent[li][i][j][nvb] = packedPrev;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            boolean[][] anyReach = new boolean[n][n];
            int rc = 0, sc = 0;
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    if (reachBits[li][i][j] != 0) {
                        anyReach[i][j] = true;
                        rc++;
                    }
                    if (safeBits[li][i][j] != 0) sc++;
                }
            }
            reachCounts[li] = rc;
            safeCounts[li] = sc;
            out.append(String.format(Locale.ROOT, "-- %s y%d..%d (%s): %d reachable, %d safe (+/-%.2f)\n",
                    L.label(), L.yBottom(), L.yTop(), gapInfo, rc, sc, diffTol));
            out.append(ascii(mask, h, anyReach, n, lo, pool ? waterMask(bp, st) : null));
            if (rc == 0) {
                problems.add("no reachable spot at " + L.label());
                break;
            }
            if (sc == 0) {
                problems.add("no safe line (+/-" + diffTol + ") at " + L.label());
                break;
            }
        }

        List<double[]> line1 = new ArrayList<>();
        List<double[]> line2 = new ArrayList<>();
        if (problems.isEmpty()) {
            // Reconstruct primary safe line from the most central safe landing spot
            int last = Lcount - 1;
            int si = -1, sj = -1, sv = -1;
            double mi = 0, mj = 0;
            int cnt = 0;
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++)
                    if (safeBits[last][i][j] != 0) { mi += i; mj += j; cnt++; }
            if (cnt > 0) {
                mi /= cnt;
                mj /= cnt;
                double bestD = Double.MAX_VALUE;
                for (int i = 0; i < n; i++)
                    for (int j = 0; j < n; j++) {
                        int sb = safeBits[last][i][j];
                        if (sb == 0) continue;
                        double d = (i - mi) * (i - mi) + (j - mj) * (j - mj);
                        if (d < bestD) {
                            bestD = d;
                            si = i;
                            sj = j;
                            sv = Integer.numberOfTrailingZeros(sb);
                        }
                    }
                double[] l1u = new double[Lcount];
                double[] l1w = new double[Lcount];
                int ci = si, cj = sj, cv = sv;
                for (int li = last; li >= 0 && ci >= 0; li--) {
                    l1u[li] = lo + ci * STEP;
                    l1w[li] = lo + cj * STEP;
                    line1.add(0, new double[]{st.cx + l1u[li], layers.get(li).yTop() + 1, st.cz + l1w[li]});
                    int p = safeParent[li][ci][cj][cv];
                    if (p < 0) break;
                    cv = p % 9;
                    int cell = p / 9;
                    ci = cell / n;
                    cj = cell % n;
                }
                out.append("safe line 1 (world x, top y, z):");
                for (double[] pt : line1) out.append(String.format(Locale.ROOT, " (%.2f, %.0f, %.2f)", pt[0], pt[1], pt[2]));
                out.append('\n');

                // Second pass: verify a second safe line that differs by >= 2.0 blocks at some layer
                line2 = findAlternateLine(st, layers, safeBits, safeOkAll, strayAll,
                        gapTicksArr, reachArr, strafe, n, lo, l1u, l1w);
                if (line2.isEmpty()) {
                    problems.add("only 1 safe line found (need 2 lines differing by >=2 blocks)");
                } else {
                    out.append("safe line 2 (world x, top y, z):");
                    for (double[] pt : line2) out.append(String.format(Locale.ROOT, " (%.2f, %.0f, %.2f)", pt[0], pt[1], pt[2]));
                    out.append('\n');
                }
            }
        }

        boolean pass = problems.isEmpty();
        StringBuilder sum = new StringBuilder(title + ": " + (pass ? "PASS" : "FAIL")
                + " (" + Lcount + " layers, safe");
        for (int c : safeCounts) sum.append(' ').append(c);
        sum.append(pass ? ", 2+ lines)" : ") " + String.join("; ", problems));
        out.append(sum).append('\n');
        return new Result(pass, sum.toString(), out.toString(), line1, line2);
    }

    /**
     * Finds a second complete safe line that stays within safe cells at every layer and differs from
     * {@code (l1u, l1w)} by at least {@link #ALT_LINE_DIST} at one or more obstacle layers (or any layer
     * if there are no interior obstacle layers).
     */
    private static List<double[]> findAlternateLine(
            Stage st, List<LayerSpec> layers, int[][][] safeBits, boolean[][][] safeOkAll, boolean[][][] strayAll,
            int[] gapTicksArr, double[] reachArr, double strafe, int n, double lo, double[] l1u, double[] l1w) {
        int Lcount = layers.size();
        int h = st.h;
        double d2Min = ALT_LINE_DIST * ALT_LINE_DIST;
        // 2-state DP: div=0 (not yet diverged >=2 blocks), div=1 (already diverged)
        int[][][][] bits = new int[Lcount][2][n][n];
        int[][][][][] par = new int[Lcount][2][n][n][9];

        boolean hasObstacleLayers = Lcount > 2;
        for (int i = 0; i < n; i++) {
            double u = lo + i * STEP;
            for (int j = 0; j < n; j++) {
                int sb = safeBits[0][i][j];
                if (sb == 0) continue;
                double w = lo + j * STEP;
                int div = (!hasObstacleLayers && sq(u - l1u[0]) + sq(w - l1w[0]) >= d2Min) ? 1 : 0;
                bits[0][div][i][j] = sb;
                for (int v = 0; v < 9; v++) par[0][div][i][j][v] = -1;
            }
        }

        for (int li = 1; li < Lcount; li++) {
            int gapTicks = gapTicksArr[li];
            int steerTicks = Math.max(0, gapTicks - (li == 1 ? 2 : REACTION_TICKS));
            double R = reachArr[li];
            double R2 = (R + 0.16) * (R + 0.16);
            int rad = (int) Math.ceil((R + 0.25) / STEP);
            double maxEndV = endVel(steerTicks, strafe);
            double decayAll = Math.pow(AIR_DRAG, gapTicks);
            double[] dxDrift = new double[9], dzDrift = new double[9], vxDecay = new double[9], vzDecay = new double[9];
            for (int vb = 0; vb < 9; vb++) {
                double vx0 = bucketVel(vb / 3 - 1), vz0 = bucketVel(vb % 3 - 1);
                dxDrift[vb] = drift(vx0, gapTicks);
                dzDrift[vb] = drift(vz0, gapTicks);
                vxDecay[vb] = vx0 * decayAll;
                vzDecay[vb] = vz0 * decayAll;
            }
            boolean[][] safeOk = safeOkAll[li];
            boolean[][] stray = strayAll[li];
            boolean countDivHere = !hasObstacleLayers || (li > 0 && li < Lcount - 1);

            for (int div = 0; div <= 1; div++) {
                for (int pi = 0; pi < n; pi++) {
                    double u0 = lo + pi * STEP;
                    for (int pj = 0; pj < n; pj++) {
                        int sb = bits[li - 1][div][pi][pj];
                        if (sb == 0) continue;
                        double w0 = lo + pj * STEP;
                        for (int vb = 0; vb < 9; vb++) {
                            if ((sb & (1 << vb)) == 0) continue;
                            double cu = u0 + dxDrift[vb], cw = w0 + dzDrift[vb];
                            int ci = (int) Math.round((cu - lo) / STEP);
                            int cj = (int) Math.round((cw - lo) / STEP);
                            int i0 = Math.max(0, ci - rad), i1 = Math.min(n - 1, ci + rad);
                            int j0 = Math.max(0, cj - rad), j1 = Math.min(n - 1, cj + rad);
                            int packedPrev = ((div * n * n + pi * n + pj) * 9) + vb;
                            for (int i = i0; i <= i1; i++) {
                                double u = lo + i * STEP;
                                double du = u - cu;
                                double du2 = du * du;
                                if (du2 > R2) continue;
                                for (int j = j0; j <= j1; j++) {
                                    if (!safeOk[i][j]) continue;
                                    double w = lo + j * STEP;
                                    double dw = w - cw;
                                    if (du2 + dw * dw > R2) continue;
                                    if (stray != null && !segmentClear(stray, h, u0, w0, u, w)) continue;
                                    double ux = R > EPS ? Math.max(-1, Math.min(1, du / R)) : 0;
                                    double uz = R > EPS ? Math.max(-1, Math.min(1, dw / R)) : 0;
                                    int nvb = (velBucket(vxDecay[vb] + ux * maxEndV) + 1) * 3
                                            + (velBucket(vzDecay[vb] + uz * maxEndV) + 1);
                                    int ndiv = (div == 1 || (countDivHere && sq(u - l1u[li]) + sq(w - l1w[li]) >= d2Min)) ? 1 : 0;
                                    int bit = 1 << nvb;
                                    if ((bits[li][ndiv][i][j] & bit) == 0) {
                                        bits[li][ndiv][i][j] |= bit;
                                        par[li][ndiv][i][j][nvb] = packedPrev;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        int last = Lcount - 1;
        int bi = -1, bj = -1, bv = -1;
        double bestFar = -1;
        for (int i = 0; i < n; i++) {
            double u = lo + i * STEP;
            for (int j = 0; j < n; j++) {
                int sb = bits[last][1][i][j];
                if (sb == 0) continue;
                double w = lo + j * STEP;
                double d = sq(u - l1u[last]) + sq(w - l1w[last]);
                if (d > bestFar) {
                    bestFar = d;
                    bi = i;
                    bj = j;
                    bv = Integer.numberOfTrailingZeros(sb);
                }
            }
        }
        if (bi < 0) return List.of();

        List<double[]> out = new ArrayList<>();
        int ci = bi, cj = bj, cv = bv, cdiv = 1;
        for (int li = last; li >= 0 && ci >= 0; li--) {
            out.add(0, new double[]{st.cx + lo + ci * STEP, layers.get(li).yTop() + 1, st.cz + lo + cj * STEP});
            int p = par[li][cdiv][ci][cj][cv];
            if (p < 0) break;
            cv = p % 9;
            int rest = p / 9;
            cdiv = rest / (n * n);
            int cell = rest % (n * n);
            ci = cell / n;
            cj = cell % n;
        }
        return out;
    }

    private static double sq(double v) {
        return v * v;
    }

    // =====================================================================================
    // Masks and geometry helpers
    // =====================================================================================

    /** True when a player can collide with / stand on the block (excludes invisible LIGHT). */
    static boolean collidable(BlockData d) {
        if (d == null) return false;
        Material m = d.getMaterial();
        return m != Material.LIGHT && m.isCollidable();
    }

    /** Solid columns of the interior over y in [y1, y2]; the margin ring is always solid. */
    static boolean[][] mask(Blueprint bp, Stage st, int y1, int y2) {
        int h = st.h, size = 2 * h + 1;
        boolean[][] m = new boolean[size][size];
        for (int lx = -h; lx <= h; lx++) {
            for (int lz = -h; lz <= h; lz++) {
                if (Math.abs(lx) == h || Math.abs(lz) == h) {
                    m[lx + h][lz + h] = true;
                    continue;
                }
                for (int y = y1; y <= y2; y++) {
                    if (collidable(bp.get(st.cx + lx, y, st.cz + lz))) {
                        m[lx + h][lz + h] = true;
                        break;
                    }
                }
            }
        }
        return m;
    }

    /** Blocks belonging to a valid opening of {@code spec}. */
    static boolean[][] openingMask(boolean[][] mask, int h, OpeningSpec spec) {
        int size = 2 * h + 1;
        boolean[][] s = new boolean[size][size];
        switch (spec) {
            case OPEN_1X1 -> {
                for (int a = 0; a < size; a++)
                    for (int b = 0; b < size; b++) s[a][b] = !mask[a][b];
            }
            case OPEN_1X2 -> {
                // 1x2 along Z or 2x1 along X
                for (int a = 0; a < size; a++) {
                    for (int b = 0; b < size; b++) {
                        if (a + 1 < size && !mask[a][b] && !mask[a + 1][b]) {
                            s[a][b] = true;
                            s[a + 1][b] = true;
                        }
                        if (b + 1 < size && !mask[a][b] && !mask[a][b + 1]) {
                            s[a][b] = true;
                            s[a][b + 1] = true;
                        }
                    }
                }
            }
            case OPEN_2X2 -> markSquares(mask, s, size, 2);
            case OPEN_3X3 -> markSquares(mask, s, size, 3);
        }
        return s;
    }

    private static void markSquares(boolean[][] mask, boolean[][] s, int size, int k) {
        for (int a = 0; a + k <= size; a++) {
            for (int b = 0; b + k <= size; b++) {
                boolean open = true;
                for (int i = 0; i < k && open; i++)
                    for (int j = 0; j < k && open; j++) if (mask[a + i][b + j]) open = false;
                if (!open) continue;
                for (int i = 0; i < k; i++) for (int j = 0; j < k; j++) s[a + i][b + j] = true;
            }
        }
    }

    /** True when the player box with half-widths (hx, hz) centred on (u, w) hits only open blocks. */
    static boolean boxOpen(boolean[][] mask, int h, double u, double w, double hx, double hz) {
        int x1 = (int) Math.floor(u - hx + EPS), x2 = (int) Math.floor(u + hx - EPS);
        int z1 = (int) Math.floor(w - hz + EPS), z2 = (int) Math.floor(w + hz - EPS);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if (x < -h || x > h || z < -h || z > h) return false;
                if (mask[x + h][z + h]) return false;
            }
        }
        return true;
    }

    /** True when (u, w) meets the safe-line overshoot tolerance for this layer's opening spec. */
    private static boolean safeOpen(boolean[][] mask, int h, double u, double w, OpeningSpec spec, double diffTol) {
        if (spec == OpeningSpec.OPEN_1X2) {
            double narrow = Math.min(diffTol, 0.15);
            return boxOpen(mask, h, u, w, HALF_W + narrow, HALF_W + diffTol)
                    || boxOpen(mask, h, u, w, HALF_W + diffTol, HALF_W + narrow);
        }
        double tol = spec == OpeningSpec.OPEN_1X1 ? Math.min(diffTol, 0.15) : diffTol;
        return boxOpen(mask, h, u, w, HALF_W + tol, HALF_W + tol);
    }

    private static boolean overWater(Blueprint bp, Stage st, double u, double w) {
        return overWaterTol(bp, st, u, w, HALF_W);
    }

    private static boolean overWaterTol(Blueprint bp, Stage st, double u, double w, double half) {
        int x1 = (int) Math.floor(u - half + EPS), x2 = (int) Math.floor(u + half - EPS);
        int z1 = (int) Math.floor(w - half + EPS), z2 = (int) Math.floor(w + half - EPS);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                BlockData d = bp.get(st.cx + x, st.poolY, st.cz + z);
                if (d == null || d.getMaterial() != Material.WATER) return false;
            }
        }
        return true;
    }

    private static boolean[][] waterMask(Blueprint bp, Stage st) {
        int h = st.h;
        boolean[][] m = new boolean[2 * h + 1][2 * h + 1];
        for (int lx = -h; lx <= h; lx++) {
            for (int lz = -h; lz <= h; lz++) {
                BlockData d = bp.get(st.cx + lx, st.poolY, st.cz + lz);
                m[lx + h][lz + h] = d != null && d.getMaterial() == Material.WATER;
            }
        }
        return m;
    }

    private static boolean segmentClear(boolean[][] stray, int h, double u1, double w1, double u2, double w2) {
        double len = Math.hypot(u2 - u1, w2 - w1);
        int steps = Math.max(1, (int) Math.ceil(len / 0.1));
        for (int s = 0; s <= steps; s++) {
            double t = s / (double) steps;
            if (!boxOpen(stray, h, u1 + (u2 - u1) * t, w1 + (w2 - w1) * t, HALF_W, HALF_W)) return false;
        }
        return true;
    }

    private static String ascii(boolean[][] mask, int h, boolean[][] reach, int n, double lo, boolean[][] water) {
        int size = 2 * h + 1;
        boolean[][] hit = new boolean[size][size];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (!reach[i][j]) continue;
                int bx = (int) Math.floor(lo + i * STEP) + h, bz = (int) Math.floor(lo + j * STEP) + h;
                if (bx >= 0 && bz >= 0 && bx < size && bz < size) hit[bx][bz] = true;
            }
        }
        StringBuilder b = new StringBuilder();
        b.append("    x ").append(-h).append(" .. ").append(h).append("  (north = top, board on top edge)\n");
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
