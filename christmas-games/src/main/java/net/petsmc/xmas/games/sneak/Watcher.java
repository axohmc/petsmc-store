package net.petsmc.xmas.games.sneak;

import net.kyori.adventure.text.Component;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Random;

/**
 * One watcher (a kid or a parent) in one instance. The villager has no AI: this class moves it
 * along its house's waypoints with small teleports every tick, turns its head, pauses to look
 * around, sometimes dozes ("Zzz", can't see) and checks whether it can see Santa.
 * <p>Seeing is not instant: {@link #alert} fills while Santa stays in sight (the game decides how
 * fast) and the watcher's name shows a "?" meanwhile; only a full meter (or a bump) spots him.
 * Main thread only.
 */
final class Watcher {

    enum State { MOVE, PAUSE, DOZE, SLEEP }

    /** {@link #look} results. */
    static final int NONE = 0, FAR = 1, NEAR = 2, BUMP = 3;

    /** Largest head turn per tick while looking around (degrees). */
    private static final float SWEEP_RATE = 6f;

    final int house;
    final SneakHouse.WatcherSpec spec;
    /** World cell centres {x, z, pause ticks}. */
    private final double[][] path;
    private final double y;
    private final double speed;
    private final double doze;
    private final Random rnd;
    private final Component name, dozingName, suspiciousName;
    private Component shown;

    Villager entity;
    double x, z;
    float yaw, pitch;
    /** Notice meter 0..1 (1 = spotted); kept by the game. */
    double alert;
    private int target = 1;
    State state = State.PAUSE;
    private int ticks, len;
    private float baseYaw;
    private int sweepSign = 1;

    Watcher(int house, SneakHouse.WatcherSpec spec, double[][] path, double y, double speedBase, double dozeScale,
            long seed, Component name, Component dozingName, Component suspiciousName) {
        this.house = house;
        this.spec = spec;
        this.path = path;
        this.y = y;
        this.speed = Math.max(0.01, speedBase * spec.speed());
        this.doze = Math.max(0, Math.min(1, spec.doze() * dozeScale));
        this.rnd = new Random(seed);
        this.name = name;
        this.dozingName = dozingName;
        this.suspiciousName = suspiciousName;
        this.shown = name;
        this.x = path[0][0];
        this.z = path[0][1];
        this.target = 0; // standing on waypoint 0, pausing; then walks to 1
        int next = path.length > 1 ? 1 : 0;
        this.yaw = next == 0 ? 0f : yawTo(path[next][0] - x, path[next][1] - z);
        this.baseYaw = yaw;
        this.len = 20 + rnd.nextInt(30);
    }

    Location location(World w) {
        return new Location(w, x, y, z, yaw, pitch);
    }

    double eyeY() {
        return y + (spec.kid() ? 0.78 : 1.55);
    }

    boolean awake() {
        return state == State.MOVE || state == State.PAUSE;
    }

    /** Falls asleep for good (the house got its present): never sees or bumps again. */
    void sleepForGood() {
        state = State.SLEEP;
        pitch = 35f;
        alert = 0;
        refreshName();
    }

    /** Puts the right name on the villager: dozing/asleep, noticing ("?") or plain. */
    void refreshName() {
        Component want = !awake() ? dozingName : alert > 0 ? suspiciousName : name;
        if (want == shown) return;
        shown = want;
        if (entity != null && entity.isValid()) entity.customName(want);
    }

    // ------------------------------------------------------------------ movement

    void tick(World w, long tick) {
        switch (state) {
            case MOVE -> move();
            case PAUSE -> pause();
            case DOZE -> {
                if (++ticks >= len) wake();
                else if (ticks % 16 == 0) zzz(w);
            }
            case SLEEP -> {
                if (tick % 24 == 0) zzz(w);
            }
        }
        if (entity != null && entity.isValid()) {
            Location l = location(w);
            entity.teleport(l);
            entity.setBodyYaw(yaw);
            if (spec.kid() && entity.isAdult()) entity.setBaby();
        }
    }

    private void move() {
        double tx = path[target][0], tz = path[target][1];
        double dx = tx - x, dz = tz - z, dist = Math.sqrt(dx * dx + dz * dz);
        float want = dist < 1e-3 ? yaw : yawTo(dx, dz);
        yaw = approach(yaw, want, 14f);
        pitch = approach(pitch, 0f, 6f);
        if (Math.abs(wrap(want - yaw)) > 35f) return; // turn first
        if (dist <= speed) {
            x = tx;
            z = tz;
            arrive();
        } else {
            x += dx / dist * speed;
            z += dz / dist * speed;
        }
    }

    private void arrive() {
        state = State.PAUSE;
        ticks = 0;
        double p = path[target][2];
        len = (int) Math.max(10, p * (0.75 + rnd.nextDouble() * 0.5));
        int next = (target + 1) % path.length;
        baseYaw = next == target ? yaw : yawTo(path[next][0] - x, path[next][1] - z);
        sweepSign = rnd.nextBoolean() ? 1 : -1;
    }

    private void pause() {
        ticks++;
        double ph = ticks / (double) Math.max(1, len);
        float want = baseYaw + (float) (sweepSign * 70 * Math.sin(ph * 2 * Math.PI));
        yaw = approach(yaw, want, SWEEP_RATE);
        pitch = approach(pitch, (float) (8 * Math.sin(ph * 4 * Math.PI)), 3f);
        if (ticks < len) return;
        if (rnd.nextDouble() < doze) {
            state = State.DOZE;
            ticks = 0;
            len = 60 + rnd.nextInt(50);
            pitch = 35f;
            alert = 0;
            refreshName();
            return;
        }
        nextTarget();
    }

    private void wake() {
        pitch = 0f;
        nextTarget();
        refreshName();
    }

    private void nextTarget() {
        state = State.MOVE;
        ticks = 0;
        target = (target + 1) % path.length;
    }

    private void zzz(World w) {
        if (entity == null || !entity.isValid()) return;
        Location l = entity.getLocation().add(0, spec.kid() ? 1.3 : 2.3, 0);
        w.spawnParticle(Particle.CLOUD, l, 1, 0.05, 0.05, 0.05, 0.005);
    }

    // ------------------------------------------------------------------ vision

    /**
     * What this watcher makes of the player this tick: {@link #BUMP} within {@code bump} blocks
     * (also while dozing, never once asleep for good); otherwise, only while awake, {@link #NEAR}
     * (within {@code near} blocks) or {@link #FAR} when the player is in range (shorter when
     * sneaking), inside the ±half-angle cone and in clear line of sight (passable blocks ignored);
     * else {@link #NONE}.
     */
    int look(Player p, double range, double rangeSneaking, double cosHalf, double bump, double near) {
        if (state == State.SLEEP) return NONE;
        Location pl = p.getLocation();
        double dx = pl.getX() - x, dz = pl.getZ() - z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < bump && Math.abs(pl.getY() - y) < 1.8) return BUMP;
        if (!awake()) return NONE;
        double r = p.isSneaking() ? rangeSneaking : range;
        if (horiz > r + 1) return NONE;
        World w = p.getWorld();
        Vector eye = new Vector(x, eyeY(), z);
        double lx = -Math.sin(Math.toRadians(yaw)), lz = Math.cos(Math.toRadians(yaw));
        Vector[] targets = {p.getEyeLocation().toVector(), pl.toVector().add(new Vector(0, p.isSneaking() ? 0.55 : 0.9, 0))};
        for (Vector t : targets) {
            Vector v = t.clone().subtract(eye);
            double d = v.length();
            if (d > r || d < 1e-3) continue;
            double hz = Math.sqrt(v.getX() * v.getX() + v.getZ() * v.getZ());
            if (hz < 1e-3) continue;
            double cos = (v.getX() * lx + v.getZ() * lz) / hz;
            if (cos < cosHalf) continue;
            if (Math.abs(v.getY()) / d > 0.8) continue;
            RayTraceResult hit = w.rayTraceBlocks(eye.toLocation(w), v.clone().normalize(), d - 0.05,
                    FluidCollisionMode.NEVER, true);
            if (hit == null) return horiz <= near ? NEAR : FAR;
        }
        return NONE;
    }

    // ------------------------------------------------------------------ math

    static float yawTo(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    static float wrap(float a) {
        a %= 360f;
        if (a >= 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }

    static float approach(float cur, float want, float max) {
        float d = wrap(want - cur);
        if (Math.abs(d) <= max) return want;
        return cur + Math.signum(d) * max;
    }
}
