package net.petsmc.xmas.build;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Throttled, main-thread block pasting. One global FIFO queue (priority jobs go first) shares a
 * per-tick budget of blocks and milliseconds, so no build ever freezes the server for more than a
 * tick, even with four games building at once.
 * <ul>
 *   <li>Chunks are loaded asynchronously and held with a plugin ticket while being pasted.</li>
 *   <li>Blocks are set with {@code setBlockData(data, false)}: no physics.</li>
 *   <li>Futures complete on the main thread.</li>
 *   <li>Only worlds accepted by the world guard (the plugin's own xmas worlds) can be written.</li>
 * </ul>
 */
public final class BuildQueue {

    private static Plugin plugin;
    private static Logger log;
    private static BukkitTask task;
    private static ExecutorService async;
    private static final Deque<Job> JOBS = new ArrayDeque<>();
    private static final Map<UUID, BoundingBox> TOUCHED = new HashMap<>();
    private static Predicate<World> worldGuard = w -> true;
    private static int defaultPerTick = 60_000;
    private static long maxNanosPerTick = 25_000_000L;
    private static boolean logProgress = true;

    private BuildQueue() {
    }

    /** Called by the plugin on enable. */
    public static void init(Plugin p, Predicate<World> guard, int perTick, int maxMsPerTick, boolean progress) {
        plugin = p;
        log = p.getLogger();
        worldGuard = guard;
        configure(perTick, maxMsPerTick, progress);
        async = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "XmasGames-Blueprint");
            t.setDaemon(true);
            return t;
        });
        task = Bukkit.getScheduler().runTaskTimer(p, BuildQueue::tick, 1L, 1L);
    }

    /** Updates the throttling settings (config reload). */
    public static void configure(int perTick, int maxMsPerTick, boolean progress) {
        defaultPerTick = Math.max(500, perTick);
        maxNanosPerTick = Math.max(2, maxMsPerTick) * 1_000_000L;
        logProgress = progress;
    }

    /** Called by the plugin on disable: pending jobs are cancelled. */
    public static void shutdown() {
        if (task != null) task.cancel();
        task = null;
        for (Job j : JOBS) {
            j.releaseTickets();
            j.future.completeExceptionally(new CancellationException("plugin disabled"));
        }
        JOBS.clear();
        if (async != null) async.shutdownNow();
    }

    /** Default blocks per tick (config build.blocks-per-tick). */
    public static int defaultPerTick() {
        return defaultPerTick;
    }

    // ---------------------------------------------------------------- public API

    /** Pastes with the default speed, normal priority. */
    public static CompletableFuture<Void> paste(World world, Blueprint bp) {
        return paste(world, bp, defaultPerTick, false);
    }

    /** Pastes at most {@code blocksPerTick} blocks a tick, normal priority. */
    public static CompletableFuture<Void> paste(World world, Blueprint bp, int blocksPerTick) {
        return paste(world, bp, blocksPerTick, false);
    }

    /**
     * Pastes a blueprint. The blueprint is sorted off the main thread first, so do not change it
     * after this call. {@code priority} jobs (arena resets) jump ahead of normal jobs (map builds).
     * Must be called on the main thread.
     */
    public static CompletableFuture<Void> paste(World world, Blueprint bp, int blocksPerTick, boolean priority) {
        CompletableFuture<Void> f = new CompletableFuture<>();
        if (!checkWorld(world, f)) return f;
        if (bp.isEmpty()) {
            f.complete(null);
            return f;
        }
        String label = world.getName() + " (" + bp.count() + " blocks)";
        CompletableFuture.supplyAsync(() -> PasteJob.prepare(bp), async).whenComplete((prepared, err) ->
                onMain(f, () -> {
                    if (err != null) {
                        f.completeExceptionally(err);
                        return;
                    }
                    enqueue(new PasteJob(world, label, prepared, blocksPerTick, f), priority);
                }));
        return f;
    }

    /**
     * Generates a blueprint off the main thread (the supplier must only do pure computation and
     * Palette/BlockData parsing, never touch a World or entity), then pastes it.
     */
    public static CompletableFuture<Void> build(World world, Supplier<Blueprint> maker, int blocksPerTick) {
        return buildAndReplace(world, maker, null, blocksPerTick);
    }

    /**
     * Generates and prepares a blueprint off the main thread, then (only after it succeeds) runs
     * {@code beforePaste} on the main thread (for example, invalidating the old version and clearing
     * the old bounding box) before pasting. If {@code maker} throws, {@code beforePaste} is never called,
     * leaving the existing map intact.
     */
    public static CompletableFuture<Void> buildAndReplace(
            World world,
            Supplier<Blueprint> maker,
            Supplier<CompletableFuture<Void>> beforePaste,
            int blocksPerTick) {
        CompletableFuture<Void> f = new CompletableFuture<>();
        if (!checkWorld(world, f)) return f;
        CompletableFuture.supplyAsync(() -> {
            Blueprint bp = maker.get();
            if (bp == null) throw new IllegalStateException("blueprint() returned null");
            return new Object[]{bp, bp.isEmpty() ? null : PasteJob.prepare(bp)};
        }, async).whenComplete((res, err) -> onMain(f, () -> {
            if (err != null) {
                f.completeExceptionally(err);
                return;
            }
            Blueprint bp = (Blueprint) res[0];
            PasteJob.Prepared prep = (PasteJob.Prepared) res[1];
            CompletableFuture<Void> pre;
            try {
                pre = beforePaste == null ? CompletableFuture.completedFuture(null) : beforePaste.get();
            } catch (Throwable t) {
                f.completeExceptionally(t);
                return;
            }
            pre.whenComplete((v, preErr) -> onMain(f, () -> {
                if (preErr != null) {
                    f.completeExceptionally(preErr);
                    return;
                }
                if (bp.isEmpty()) {
                    f.complete(null);
                    return;
                }
                enqueue(new PasteJob(world, world.getName() + " (" + bp.count() + " blocks)",
                        prep, blocksPerTick, f), false);
            }));
        }));
        return f;
    }

    /** Sets every non-air block inside {@code box} to air (throttled). Max corner exclusive. */
    public static CompletableFuture<Void> clear(World world, BoundingBox box, boolean priority) {
        CompletableFuture<Void> f = new CompletableFuture<>();
        if (!checkWorld(world, f)) return f;
        enqueue(new ClearJob(world, box, f), priority);
        return f;
    }

    /** True while any job for this world is queued or running. */
    public static boolean isBusy(World world) {
        for (Job j : JOBS) if (j.world.equals(world)) return true;
        return false;
    }

    /** Union of everything pasted into this world since the last {@link #resetTouched} (null if nothing). */
    public static BoundingBox touched(World world) {
        BoundingBox b = TOUCHED.get(world.getUID());
        return b == null ? null : b.clone();
    }

    /** Forgets the touched bounds of a world (BaseGame does this before a full map build). */
    public static void resetTouched(World world) {
        if (world != null) TOUCHED.remove(world.getUID());
    }

    /** Runs on the main thread if the plugin is still enabled, else fails the future. */
    private static void onMain(CompletableFuture<Void> f, Runnable r) {
        if (plugin == null || !plugin.isEnabled()) {
            f.completeExceptionally(new CancellationException("plugin disabled"));
            return;
        }
        try {
            Bukkit.getScheduler().runTask(plugin, r);
        } catch (Throwable t) {
            f.completeExceptionally(t);
        }
    }

    // ---------------------------------------------------------------- internals

    private static boolean checkWorld(World world, CompletableFuture<Void> f) {
        if (plugin == null) {
            f.completeExceptionally(new IllegalStateException("BuildQueue not initialised"));
            return false;
        }
        if (world == null || !worldGuard.test(world)) {
            f.completeExceptionally(new IllegalArgumentException("refusing to build in world "
                    + (world == null ? "null" : world.getName()) + " (not an xmas world)"));
            return false;
        }
        return true;
    }

    private static void enqueue(Job job, boolean priority) {
        if (priority) {
            // priority jobs keep their order among themselves and run before normal jobs
            // (a started normal job simply pauses; it keeps its chunk tickets)
            job.priority = true;
            Deque<Job> tmp = new ArrayDeque<>();
            while (!JOBS.isEmpty() && JOBS.peekFirst().priority) tmp.add(JOBS.pollFirst());
            tmp.add(job);
            tmp.addAll(JOBS);
            JOBS.clear();
            JOBS.addAll(tmp);
        } else {
            JOBS.addLast(job);
        }
    }

    private static void tick() {
        long deadline = System.nanoTime() + maxNanosPerTick;
        int budgetLeft = defaultPerTick; // shared by every job this tick (config build.blocks-per-tick)
        while (!JOBS.isEmpty() && System.nanoTime() < deadline) {
            Job job = JOBS.peekFirst();
            if (!job.started) {
                job.started = true;
                if (logProgress && job.loud) log.info("[build] start " + job.label);
            }
            if (Bukkit.getWorld(job.world.getUID()) == null) {
                JOBS.pollFirst();
                job.releaseTickets();
                job.future.completeExceptionally(new IllegalStateException("world unloaded: " + job.label));
                continue;
            }
            int budget = Math.min(budgetLeft, job.perTick);
            int used;
            try {
                used = job.step(budget, deadline);
            } catch (Throwable t) {
                JOBS.pollFirst();
                job.releaseTickets();
                log.severe("[build] failed " + job.label + ": " + t);
                job.future.completeExceptionally(t);
                continue;
            }
            if (job.done()) {
                JOBS.pollFirst();
                job.releaseTickets();
                if (logProgress && job.loud) log.info("[build] done " + job.label);
                job.finished();
                job.future.complete(null);
                budgetLeft -= used;
                if (budgetLeft <= 0) break;
                continue;
            }
            break; // job is waiting for chunks or used its budget
        }
    }

    private static void touch(World w, BoundingBox box) {
        if (box == null) return;
        BoundingBox b = TOUCHED.get(w.getUID());
        if (b == null) TOUCHED.put(w.getUID(), box.clone());
        else b.union(box);
    }

    private abstract static class Job {
        final World world;
        final String label;
        final CompletableFuture<Void> future;
        final int perTick;
        boolean started, priority;
        /** Big jobs log start/progress/done; small ones (arena resets) stay quiet. */
        boolean loud = true;
        final Set<Long> tickets = new HashSet<>();
        /** Chunks being loaded async -> server tick of the request (re-requested if it never answers). */
        final Map<Long, Integer> loading = new HashMap<>();
        boolean closed;
        int lastLoggedQuarter;

        Job(World world, String label, int perTick, CompletableFuture<Void> future) {
            this.world = world;
            this.label = label;
            this.perTick = Math.max(100, perTick);
            this.future = future;
        }

        /** Does up to {@code budget} blocks, returns how many were done. */
        abstract int step(int budget, long deadline);

        abstract boolean done();

        /** Called once on success, before the future completes. */
        void finished() {
        }

        /** True when chunk (cx, cz) is loaded and ticketed; otherwise starts an async load. */
        boolean ensureChunk(int cx, int cz) {
            long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
            if (tickets.contains(key) && world.isChunkLoaded(cx, cz)) return true;
            if (world.isChunkLoaded(cx, cz)) {
                world.addPluginChunkTicket(cx, cz, plugin);
                tickets.add(key);
                return true;
            }
            request(cx, cz, key);
            return false;
        }

        void prefetch(int cx, int cz) {
            long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
            if (!world.isChunkLoaded(cx, cz)) request(cx, cz, key);
        }

        /**
         * Async-loads a chunk and pins it with the plugin ticket the moment it is loaded (so it
         * can't unload again before the next tick looks at it). A request that has not answered
         * after 100 ticks is sent again (a lost future would otherwise stall the job forever).
         */
        private void request(int cx, int cz, long key) {
            int now = Bukkit.getCurrentTick();
            Integer since = loading.get(key);
            if (since != null && now - since < 100) return;
            loading.put(key, now);
            world.getChunkAtAsync(cx, cz).whenComplete((c, err) -> {
                Runnable pin = () -> {
                    loading.remove(key);
                    if (c != null && err == null && !closed && tickets.add(key)) world.addPluginChunkTicket(cx, cz, plugin);
                };
                if (Bukkit.isPrimaryThread()) pin.run();
                else if (plugin != null && plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, pin);
            });
        }

        void release(int cx, int cz) {
            long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
            if (tickets.remove(key)) world.removePluginChunkTicket(cx, cz, plugin);
        }

        void releaseTickets() {
            closed = true;
            for (long key : tickets) world.removePluginChunkTicket((int) (key >> 32), (int) key, plugin);
            tickets.clear();
        }

        void progress(long done, long total) {
            if (!logProgress || !loud || total <= 0) return;
            int q = (int) (done * 4 / total);
            if (q > lastLoggedQuarter && q < 4) {
                lastLoggedQuarter = q;
                log.info("[build] " + label + " " + (q * 25) + "%");
            }
        }
    }

    /** Pastes a prepared blueprint chunk by chunk. */
    private static final class PasteJob extends Job {

        /** Blueprint flattened and grouped by chunk (computed off-thread). */
        record Prepared(long[] positions, BlockData[] data, int[] chunkStart, int[] chunkX, int[] chunkZ,
                        BoundingBox bounds) {
        }

        static Prepared prepare(Blueprint bp) {
            Long2ObjectOpenHashMap<LongArrayList> byChunk = new Long2ObjectOpenHashMap<>();
            for (Long2ObjectMap.Entry<BlockData> e : bp.raw().long2ObjectEntrySet()) {
                long p = e.getLongKey();
                int cx = Blueprint.unpackX(p) >> 4, cz = Blueprint.unpackZ(p) >> 4;
                long ck = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
                byChunk.computeIfAbsent(ck, k -> new LongArrayList()).add(p);
            }
            long[] chunks = byChunk.keySet().toLongArray();
            // row by row (serpentine) so neighbouring chunks are pasted close in time
            Arrays.sort(chunks);
            int n = bp.count();
            long[] pos = new long[n];
            BlockData[] data = new BlockData[n];
            int[] start = new int[chunks.length + 1];
            int[] cxs = new int[chunks.length], czs = new int[chunks.length];
            int i = 0;
            for (int c = 0; c < chunks.length; c++) {
                start[c] = i;
                cxs[c] = (int) (chunks[c] >> 32);
                czs[c] = (int) chunks[c];
                long[] list = byChunk.get(chunks[c]).toLongArray();
                Arrays.sort(list);
                for (long p : list) {
                    pos[i] = p;
                    data[i] = bp.raw().get(p);
                    i++;
                }
            }
            start[chunks.length] = i;
            return new Prepared(pos, data, start, cxs, czs, bp.bounds());
        }

        private final Prepared p;
        private int chunk = 0;
        private int index = 0;

        PasteJob(World world, String label, Prepared p, int perTick, CompletableFuture<Void> future) {
            super(world, label, perTick, future);
            this.p = p;
            this.loud = p.positions.length >= 20_000;
        }

        @Override
        void finished() {
            touch(world, p.bounds);
        }

        @Override
        int step(int budget, long deadline) {
            int done = 0;
            int chunks = p.chunkX.length;
            while (chunk < chunks && done < budget) {
                if (!ensureChunk(p.chunkX[chunk], p.chunkZ[chunk])) {
                    for (int k = 1; k <= 4 && chunk + k < chunks; k++) prefetch(p.chunkX[chunk + k], p.chunkZ[chunk + k]);
                    break;
                }
                for (int k = 1; k <= 2 && chunk + k < chunks; k++) prefetch(p.chunkX[chunk + k], p.chunkZ[chunk + k]);
                int end = p.chunkStart[chunk + 1];
                while (index < end && done < budget) {
                    long pos = p.positions[index];
                    int x = Blueprint.unpackX(pos), y = Blueprint.unpackY(pos), z = Blueprint.unpackZ(pos);
                    world.getBlockAt(x, y, z).setBlockData(p.data[index], false);
                    index++;
                    done++;
                    if ((done & 255) == 0 && System.nanoTime() > deadline) break;
                }
                if (index >= end) {
                    release(p.chunkX[chunk], p.chunkZ[chunk]);
                    chunk++;
                }
                if (System.nanoTime() > deadline) break;
            }
            progress(index, p.positions.length);
            return done;
        }

        @Override
        boolean done() {
            return chunk >= p.chunkX.length;
        }
    }

    /** Sets non-air blocks in a box to air, chunk column by chunk column. */
    private static final class ClearJob extends Job {
        private final int minX, minY, minZ, maxX, maxY, maxZ; // inclusive
        private final int cx0, cz0, cx1, cz1;
        private int cx, cz;
        private int x, y, z;
        private boolean columnStarted;
        private final long total;
        private long checked;

        ClearJob(World world, BoundingBox box, CompletableFuture<Void> future) {
            super(world, world.getName() + " clear " + (int) box.getWidthX() + "x" + (int) box.getHeight() + "x"
                    + (int) box.getWidthZ() + " at " + (int) box.getMinX() + "," + (int) box.getMinY() + ","
                    + (int) box.getMinZ(), Integer.MAX_VALUE, future);
            minX = (int) Math.floor(box.getMinX());
            minY = Math.max(world.getMinHeight(), (int) Math.floor(box.getMinY()));
            minZ = (int) Math.floor(box.getMinZ());
            maxX = (int) Math.ceil(box.getMaxX()) - 1;
            maxY = Math.min(world.getMaxHeight() - 1, (int) Math.ceil(box.getMaxY()) - 1);
            maxZ = (int) Math.ceil(box.getMaxZ()) - 1;
            cx0 = minX >> 4;
            cz0 = minZ >> 4;
            cx1 = maxX >> 4;
            cz1 = maxZ >> 4;
            cx = cx0;
            cz = cz0;
            total = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        }

        @Override
        int step(int budget, long deadline) {
            int changed = 0;
            BlockData air = Palette.AIR;
            while (cx <= cx1) {
                if (!ensureChunk(cx, cz)) break;
                int bx0 = Math.max(minX, cx << 4), bx1 = Math.min(maxX, (cx << 4) + 15);
                int bz0 = Math.max(minZ, cz << 4), bz1 = Math.min(maxZ, (cz << 4) + 15);
                if (!columnStarted) {
                    x = bx0;
                    y = minY;
                    z = bz0;
                    columnStarted = true;
                }
                int ops = 0;
                boolean timeUp = false;
                while (y <= maxY) {
                    if (!world.getBlockAt(x, y, z).getType().isAir()) {
                        world.getBlockAt(x, y, z).setBlockData(air, false);
                        changed++;
                    }
                    checked++;
                    if (++z > bz1) {
                        z = bz0;
                        if (++x > bx1) {
                            x = bx0;
                            y++;
                        }
                    }
                    if ((++ops & 1023) == 0 && System.nanoTime() > deadline) {
                        timeUp = true;
                        break;
                    }
                }
                if (y > maxY) {
                    release(cx, cz);
                    columnStarted = false;
                    if (++cz > cz1) {
                        cz = cz0;
                        cx++;
                    }
                }
                if (timeUp || System.nanoTime() > deadline) break;
            }
            progress(checked, total);
            return changed;
        }

        @Override
        boolean done() {
            return cx > cx1;
        }
    }
}
