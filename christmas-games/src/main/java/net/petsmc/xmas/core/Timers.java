package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.function.IntConsumer;

/**
 * Scheduler shortcuts (all on the main thread). Inside a {@link BaseGame}, prefer
 * {@code later()}/{@code every()} on the game: those tasks are cancelled automatically on disable.
 */
public final class Timers {

    private static Plugin plugin;

    private Timers() {
    }

    static void init(Plugin p) {
        plugin = p;
    }

    /** Runs once after {@code ticks}. */
    public static BukkitTask later(long ticks, Runnable r) {
        return Bukkit.getScheduler().runTaskLater(plugin, r, Math.max(0, ticks));
    }

    /** Runs every {@code period} ticks after {@code delay}. */
    public static BukkitTask repeat(long delay, long period, Runnable r) {
        return Bukkit.getScheduler().runTaskTimer(plugin, r, Math.max(0, delay), Math.max(1, period));
    }

    /** Next tick. */
    public static BukkitTask nextTick(Runnable r) {
        return later(1, r);
    }

    /**
     * A seconds countdown: {@code each} gets N, N-1, ... 1 (one call per second, the first
     * immediately), then {@code done} runs one second after the "1". Cancel with {@link Countdown#cancel()}.
     */
    public static Countdown countdown(int seconds, IntConsumer each, Runnable done) {
        return new Countdown(seconds, each, done);
    }

    /** Handle for {@link #countdown}. Remaining seconds can be changed (e.g. cut to 10 when full). */
    public static final class Countdown {
        private int remaining;
        private final int total;
        private final BukkitTask task;

        private Countdown(int seconds, IntConsumer each, Runnable done) {
            this.total = Math.max(0, seconds);
            this.remaining = total;
            this.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (remaining <= 0) {
                    cancel();
                    done.run();
                    return;
                }
                each.accept(remaining);
                remaining--;
            }, 0L, 20L);
        }

        /** Seconds left (the value the next {@code each} call will get). */
        public int remaining() {
            return remaining;
        }

        public int total() {
            return total;
        }

        /** Cuts or extends the countdown. */
        public void setRemaining(int seconds) {
            remaining = Math.max(0, seconds);
        }

        public void cancel() {
            task.cancel();
        }

        public boolean isCancelled() {
            return task.isCancelled();
        }
    }
}
