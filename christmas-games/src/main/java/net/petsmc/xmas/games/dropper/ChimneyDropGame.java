package net.petsmc.xmas.games.dropper;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.core.BaseGame;
import net.petsmc.xmas.core.Fx;
import net.petsmc.xmas.core.GameBar;
import net.petsmc.xmas.core.LeaveReason;
import net.petsmc.xmas.core.Msg;
import net.petsmc.xmas.core.Rewards;
import net.petsmc.xmas.core.Sfx;
import net.petsmc.xmas.core.Stats;
import net.petsmc.xmas.games.dropper.DropperLevels.Level;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Chimney Drop (DESIGN.md 4.3): a single-player dropper in five Christmas shafts.
 * <ul>
 *   <li>Each player has their own run (level, fails, timer) and is hidden from the others.</li>
 *   <li>Walk off the board and land in the water. Touching ground anywhere else (not the start room or
 *       board), leaving the shaft or dropping below the pool is a "Splat!": back to that level's start
 *       at once, velocity and fall distance cleared, fail counted (debounced).</li>
 *   <li>Water: the next level's board 1 s later; after the fifth pool the run is finished: personal best,
 *       fireworks on the finish balcony, home 5 s later, then the "complete" rewards (given only once the
 *       player has their own inventory back).</li>
 *   <li>The clock runs from leaving the first board to landing in the last pool: boss bar = total time,
 *       action bar = level and fails.</li>
 * </ul>
 * All checks run in one main-thread task every tick; per-player delayed steps are tracked and cancelled
 * when the player leaves (any reason), and a watchdog moves a run on if such a step was ever lost.
 */
public final class ChimneyDropGame extends BaseGame {

    /** Bump whenever the map code changes: the map is rebuilt on the next start. */
    static final int MAP_VERSION = 4;

    private enum Phase { LEDGE, FALLING, LANDED, FINISHED }

    /** One player's run. */
    private static final class Run {
        int level;
        int fails;
        long startMs = -1;
        long endMs = -1;
        /** When the feet dropped below this level's board (plausibility check of the fall time). */
        long levelDropMs = -1;
        Phase phase = Phase.LEDGE;
        /** Server tick at which the phase last changed to LANDED / FINISHED (watchdog). */
        int phaseTick;
        int cooldown;
        BukkitTask pending;
        GameBar bar;
    }

    /** Effects that change falling or steering: never allowed during a run. */
    private static final PotionEffectType[] BANNED_EFFECTS = {PotionEffectType.SLOW_FALLING,
            PotionEffectType.LEVITATION, PotionEffectType.JUMP_BOOST, PotionEffectType.SPEED,
            PotionEffectType.DOLPHINS_GRACE};

    private final Map<UUID, Run> runs = new HashMap<>();
    /** The floating level signs: entity UUID -> level index (entity objects go stale when their chunk unloads). */
    private final Map<UUID, Integer> signs = new HashMap<>();
    private final Random random = new Random();
    private int ticks;
    private int tickErrors;

    public ChimneyDropGame() {
        super("dropper");
    }

    // =====================================================================================
    // Map
    // =====================================================================================

    @Override
    protected int mapVersion() {
        return MAP_VERSION;
    }

    /** Runs async: builds every shaft and checks each level's fairness (logged PASS/FAIL per level). */
    @Override
    protected Blueprint blueprint() {
        List<DropperFairness.Result> results = new ArrayList<>();
        Blueprint bp = DropperMap.build(results);
        StringBuilder all = new StringBuilder("Chimney Drop fairness report (map v" + MAP_VERSION + ")\n\n");
        boolean allPass = true;
        for (DropperFairness.Result r : results) {
            if (r.pass()) log().info("Chimney Drop fairness " + r.summary());
            else log().severe("Chimney Drop fairness " + r.summary());
            allPass &= r.pass();
            all.append(r.detail()).append('\n');
        }
        log().info("Chimney Drop fairness: " + (allPass ? "every level PASSES" : "SOME LEVELS FAIL") + " ("
                + bp.count() + " blocks)");
        try {
            File f = new File(plugin.getDataFolder(), "dropper-fairness.txt");
            Files.writeString(f.toPath(), all.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log().warning("Could not write dropper-fairness.txt: " + e);
        }
        return bp;
    }

    @Override
    public Location visitLocation() {
        // over the snowy plain (it is also the world spawn), all five towers in view
        return new Location(world, 96.5, 118, 116.5, 180f, 15f);
    }

    @Override
    public String topStat() {
        return Stats.BEST_MS;
    }

    @Override
    public boolean hasFinished(Player p) {
        Run r = runs.get(p.getUniqueId());
        return r != null && r.phase == Phase.FINISHED && isPlaying(p);
    }

    @Override
    protected Material iconMaterial() {
        Material m = Material.matchMaterial(cfgString("icon", "WATER_BUCKET"));
        return m == null ? Material.WATER_BUCKET : m;
    }

    @Override
    protected void onEnable() {
        every(1, this::tick);
    }

    @Override
    protected void onMapReady(boolean freshlyBuilt) {
        signs.clear();
        for (Level lv : DropperLevels.LEVELS) {
            Component text = signText(lv);
            TextDisplay sign = spawn(lv.signAt(world), TextDisplay.class, td -> {
                td.text(text);
                td.setBillboard(Display.Billboard.CENTER);
                td.setShadowed(true);
                td.setAlignment(TextDisplay.TextAlignment.CENTER);
                td.setBackgroundColor(Color.fromARGB(110, 20, 24, 32));
                td.setLineWidth(240);
                td.setViewRange(1.5f);
            });
            signs.put(sign.getUniqueId(), lv.index);
        }
    }

    /** /xmas reload: the floating signs pick up edited messages.yml lines (loaded ones now, the rest on load). */
    @Override
    protected void onReload() {
        for (Map.Entry<UUID, Integer> s : signs.entrySet()) {
            if (Bukkit.getEntity(s.getKey()) instanceof TextDisplay td) td.text(signText(DropperLevels.get(s.getValue())));
        }
    }

    /** A sign whose chunk was unloaded during a reload gets the current text when it loads again. */
    @EventHandler
    public void onSignsLoad(EntitiesLoadEvent e) {
        if (world == null || signs.isEmpty() || !e.getWorld().equals(world)) return;
        for (Entity ent : e.getEntities()) {
            Integer i = signs.get(ent.getUniqueId());
            if (i != null && ent instanceof TextDisplay td) td.text(signText(DropperLevels.get(i)));
        }
    }

    private static Component signText(Level lv) {
        return Msg.component("dropper.sign", "level", String.valueOf(lv.index + 1),
                "levels", String.valueOf(DropperLevels.count()), "name", levelName(lv),
                "difficulty", Msg.raw("dropper.difficulty." + lv.difficulty));
    }

    // =====================================================================================
    // Join / leave
    // =====================================================================================

    @Override
    protected boolean onJoin(Player p) {
        Level first = DropperLevels.get(0);
        if (!prepare(p, first.spawn(world))) return false;
        giveLeaveItem(p);
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
        Run r = new Run();
        r.cooldown = 5;
        r.bar = new GameBar(Msg.component("dropper.bar-ready"), BossBar.Color.RED);
        try {
            runs.put(p.getUniqueId(), r);
            r.bar.show(p);
            if (cfgBool("hide-others", true)) isolate(p);
            stats().addPlay(p, id());
            Msg.title(p, "dropper.welcome-title", "dropper.welcome-subtitle", 10, 50, 15,
                    "level", "1", "levels", String.valueOf(DropperLevels.count()), "name", levelName(first));
            Msg.send(p, "dropper.welcome");
            long best = stats().best(p.getUniqueId(), id());
            if (best >= 0) Msg.send(p, "dropper.your-best", "best", Msg.timeExact(best));
            Sfx.join(p);
        } catch (RuntimeException ex) {
            // the core restores the stash on a failed join, but knows nothing of our bar, run or hiding
            runs.remove(p.getUniqueId());
            r.bar.hideAll();
            showAll(p);
            throw ex;
        }
        return true;
    }

    @Override
    protected void onLeave(Player p, LeaveReason reason) {
        Run r = runs.remove(p.getUniqueId());
        if (r == null) return;
        if (r.pending != null) r.pending.cancel();
        r.bar.hideAll();
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
        // the finish reward is owed by the core (Rewards) and paid once the stash is restored
    }

    @Override
    protected void onDisable() {
        for (Run r : runs.values()) {
            if (r.pending != null) r.pending.cancel();
            r.bar.hideAll();
        }
        runs.clear();
        signs.clear();
    }

    /** No flying during a run (a server /fly would let you glide to every hole). */
    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        if (e.isFlying() && isPlaying(e.getPlayer())) e.setCancelled(true);
    }

    // =====================================================================================
    // The tick
    // =====================================================================================

    private void tick() {
        ticks++;
        if (runs.isEmpty()) return;
        for (Player p : players()) {
            Run r = runs.get(p.getUniqueId());
            if (r == null || !p.isOnline() || p.getWorld() != world) continue;
            try {
                tickPlayer(p, r);
            } catch (Throwable t) {
                // never let one player's odd state break everyone's tick
                if (tickErrors++ < 20) log().log(java.util.logging.Level.SEVERE, "dropper tick for " + p.getName(), t);
            }
        }
    }

    /**
     * One player's checks.
     * <ul>
     *   <li>{@code isOnGround()} is the client's flag (the spec's rule). Server-side, a dropped player whose
     *       feet rest on a collidable block ({@link #restingOnBlock}) splats too: that catches clients that
     *       hide their on-ground flag, and unlike a "not going down" timer it never fires on a client or
     *       network hitch in open air.</li>
     *   <li>Flight, a different game mode and fall/steer-changing effects are taken away at once; if that
     *       happens mid-fall, the drop doesn't count (splat).</li>
     *   <li>The short cooldown after a splat / level change only debounces the fail count: a player who is
     *       off the ledge during it goes back to the start without a fail.</li>
     * </ul>
     */
    @SuppressWarnings("deprecation")
    private void tickPlayer(Player p, Run r) {
        Level lv = DropperLevels.get(r.level);
        Location l = p.getLocation();
        double x = l.getX(), y = l.getY(), z = l.getZ();
        boolean tampered = untamper(p);
        if (r.phase == Phase.LANDED && ticks - r.phaseTick > nextLevelDelay() + 40) {
            // the next-level step was lost (should never happen): move on now
            log().warning("Chimney Drop: next-level step for " + p.getName() + " was lost, moving on");
            if (r.pending != null) r.pending.cancel();
            nextLevel(p, r, DropperLevels.get(r.level + 1));
            return;
        }
        if (r.phase == Phase.FINISHED && ticks - r.phaseTick > finishDelay() + 40) {
            log().warning("Chimney Drop: going-home step for " + p.getName() + " was lost, sending home now");
            if (r.pending != null) r.pending.cancel();
            plugin.games().leave(p, LeaveReason.FINISHED);
            return;
        }
        if (r.phase == Phase.LEDGE || r.phase == Phase.FALLING) {
            boolean onLedge = lv.onLedge(x, y, z);
            if (r.cooldown > 0) {
                r.cooldown--;
                if (!onLedge) toStart(p, r, lv); // debounce: back to the start, no second fail
            } else {
                if (!lv.inBounds(x, y, z) || (tampered && lv.dropped(y) && !onLedge)) {
                    splat(p, r, lv, tampered ? "tampered" : "out of bounds");
                    return;
                }
                if (p.isInWater() && lv.inPoolZone(x, y, z)) {
                    landed(p, r, lv);
                    return;
                }
                if (!onLedge && (p.isOnGround() || (lv.dropped(y) && restingOnBlock(p)))) {
                    splat(p, r, lv, p.isOnGround() ? "on ground (client)" : "resting on a block (server)");
                    return;
                }
                if (lv.dropped(y)) {
                    if (r.phase == Phase.LEDGE) {
                        r.phase = Phase.FALLING;
                        long now = System.currentTimeMillis();
                        r.levelDropMs = now;
                        if (r.startMs < 0) {
                            r.startMs = now; // the clock starts on the first jump
                            Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.6f);
                        }
                    }
                    if (cfgBool("particles", true) && ticks % 3 == 0) fallParticles(p, lv, l);
                } else if (onLedge && p.isOnGround()) {
                    r.phase = Phase.LEDGE;
                }
            }
        }
        if (ticks % 2 == 0) updateBar(r);
        if (ticks % 10 == 0 && r.phase != Phase.FINISHED) {
            Msg.actionBar(p, "dropper.action-bar", "level", String.valueOf(r.level + 1),
                    "levels", String.valueOf(DropperLevels.count()), "name", levelName(lv), "fails", Msg.num(r.fails));
        }
    }

    /**
     * True when a collidable block is directly under the player's feet (server-side, from the world's
     * collision shapes: light blocks, air, water and thin snow have none). The probe is 0.06 deep and
     * shrunk by 0.01 at the sides so touching a wall never counts.
     */
    private boolean restingOnBlock(Player p) {
        BoundingBox bb = p.getBoundingBox();
        BoundingBox under = new BoundingBox(bb.getMinX() + 0.01, bb.getMinY() - 0.06, bb.getMinZ() + 0.01,
                bb.getMaxX() - 0.01, bb.getMinY() - 0.001, bb.getMaxZ() - 0.01);
        return world.hasCollisionsIn(under);
    }

    /**
     * Takes away anything that changes the fall: flight, another game mode, slow falling / levitation /
     * jump boost / speed / dolphin's grace. True when something had to be taken away.
     */
    private boolean untamper(Player p) {
        boolean bad = false;
        if (p.getAllowFlight() || p.isFlying()) {
            p.setFlying(false);
            p.setAllowFlight(false);
            bad = true;
        }
        if (p.getGameMode() != playerGameMode()) {
            p.setGameMode(playerGameMode());
            bad = true;
        }
        for (PotionEffectType t : BANNED_EFFECTS) {
            if (p.hasPotionEffect(t)) {
                p.removePotionEffect(t);
                bad = true;
            }
        }
        return bad;
    }

    private int nextLevelDelay() {
        return Math.max(1, Math.min(200, cfgInt("next-level-delay", 20)));
    }

    private int finishDelay() {
        return Math.max(20, Math.min(1200, cfgInt("finish-delay", 100)));
    }

    private int failCooldown() {
        return Math.max(2, Math.min(20, cfgInt("fail-cooldown", 10)));
    }

    private void updateBar(Run r) {
        int n = DropperLevels.count();
        if (r.startMs < 0) {
            r.bar.set(Msg.component("dropper.bar-ready"), 0f);
            return;
        }
        long ms = (r.endMs >= 0 ? r.endMs : System.currentTimeMillis()) - r.startMs;
        String key = r.endMs >= 0 ? "dropper.bar-finished" : "dropper.bar-running";
        r.bar.set(Msg.component(key, "time", Msg.timeExact(ms), "level", String.valueOf(r.level + 1),
                "levels", String.valueOf(n)), r.endMs >= 0 ? 1f : r.level / (float) n);
    }

    /**
     * Small festive particles around a falling player (only they see them): on a ring beside and above
     * them, never between their eyes and the hole below.
     */
    private void fallParticles(Player p, Level lv, Location l) {
        boolean chimney = lv.index == DropperLevels.count() - 1;
        for (int i = 0; i < 3; i++) {
            double a = random.nextDouble() * Math.PI * 2, rad = 1.6 + random.nextDouble() * 1.2;
            Location at = l.clone().add(Math.cos(a) * rad, 0.5 + random.nextDouble() * 2.5, Math.sin(a) * rad);
            if (chimney) {
                p.spawnParticle(i == 0 ? Particle.SMALL_FLAME : Particle.ASH, at, i == 0 ? 1 : 4, 0.2, 0.4, 0.2, 0.0);
            } else {
                p.spawnParticle(Particle.SNOWFLAKE, at, 1, 0.2, 0.4, 0.2, 0.0);
            }
        }
    }

    // =====================================================================================
    // Outcomes
    // =====================================================================================

    /** Touched the wrong ground (or left the shaft): back to this level's start. */
    private void splat(Player p, Run r, Level lv, String why) {
        if (cfgBool("debug", false)) {
            Location w = p.getLocation();
            log().info(String.format(java.util.Locale.ROOT, "Chimney Drop debug: %s splat on %s (%s) at %.2f %.2f %.2f",
                    p.getName(), lv.key, why, w.getX(), w.getY(), w.getZ()));
        }
        // state first: if anything below throws, the cooldown still stops a fail on every tick
        r.phase = Phase.LEDGE;
        r.cooldown = failCooldown();
        Location where = p.getLocation();
        toStart(p, r, lv);
        r.fails++;
        p.spawnParticle(Particle.ITEM_SNOWBALL, where, 25, 0.4, 0.2, 0.4, 0.1);
        Sfx.fail(p);
        Msg.title(p, "dropper.splat-title", "dropper.splat-subtitle", 0, 20, 8,
                "fails", Msg.num(r.fails), "name", levelName(lv));
    }

    /** Landed in the water: next level after a moment, or the finish. */
    private void landed(Player p, Run r, Level lv) {
        long now = System.currentTimeMillis();
        if (r.levelDropMs > 0 && now - r.levelDropMs < minFallMs(lv)) {
            // faster than free fall from the board allows: a modified client; the landing doesn't count
            log().warning("Chimney Drop: " + p.getName() + " reached the " + lv.key + " pool in "
                    + (now - r.levelDropMs) + " ms (free fall needs at least " + minFallMs(lv) + " ms): splat");
            splat(p, r, lv, "too fast");
            return;
        }
        r.phase = Phase.LANDED;
        r.phaseTick = ticks;
        if (r.startMs < 0) r.startMs = now;
        long ms = now - r.startMs;
        p.setFallDistance(0f);
        p.spawnParticle(Particle.SPLASH, p.getLocation().add(0, 0.8, 0), 40, 0.6, 0.3, 0.6, 0.2);
        Sfx.play(p, Sound.ENTITY_PLAYER_SPLASH, 0.8f, 1.2f);
        if (r.level >= DropperLevels.count() - 1) {
            finish(p, r, ms);
            return;
        }
        Sfx.success(p);
        Level next = DropperLevels.get(r.level + 1);
        Msg.title(p, "dropper.level-title", "dropper.level-subtitle", 4, 30, 10,
                "level", String.valueOf(next.index + 1), "levels", String.valueOf(DropperLevels.count()),
                "name", levelName(next), "time", Msg.timeExact(ms));
        UUID u = p.getUniqueId();
        r.pending = later(nextLevelDelay(), () -> {
            Player q = Bukkit.getPlayer(u);
            if (q == null || runs.get(u) != r || !isPlaying(q) || r.phase != Phase.LANDED) return;
            nextLevel(q, r, next);
        });
    }

    /** Puts a landed player on the next level's board (state first, then the teleport). */
    private void nextLevel(Player p, Run r, Level next) {
        r.pending = null;
        r.level = next.index;
        r.phase = Phase.LEDGE;
        r.cooldown = 5;
        toStart(p, r, next);
        Sfx.play(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.4f);
    }

    /**
     * The shortest honest time from the feet dropping below the board ({@code ledgeY + 0.4}) to the
     * water surface, from vanilla free fall (a jump only makes it longer), with 30% slack for packet
     * timing. About 1.5-2 s on these heights.
     */
    static long minFallMs(Level lv) {
        int t = DropperFairness.ticksTo(lv.ledgeY + 1, DropperLevels.WATER_TOP + 1)
                - DropperFairness.ticksTo(lv.ledgeY + 1, lv.ledgeY + 0.4);
        return (long) (Math.max(0, t) * 50L * 0.7);
    }

    private void finish(Player p, Run r, long ms) {
        r.phase = Phase.FINISHED;
        r.phaseTick = ticks;
        r.endMs = r.startMs + ms;
        long old = stats().best(p.getUniqueId(), id());
        boolean pb = recordBest(p, ms);
        stats().addWin(p, id());
        // owed by the core until the stash is restored (items / XP given now would be wiped by the restore)
        Rewards.give(id(), Rewards.COMPLETE, p);
        // out of the pot onto the finish balcony on the chimney's crown, under the open sky
        Level last = DropperLevels.get(DropperLevels.count() - 1);
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
        p.setRemainingAir(p.getMaximumAir());
        p.teleport(last.finishSpot(world));
        r.bar.colour(BossBar.Color.GREEN);
        updateBar(r);
        fireworks(p);
        String time = Msg.timeExact(ms), fails = Msg.num(r.fails);
        log().info("Chimney Drop: " + p.getName() + " finished in " + time + " with " + r.fails + " fails"
                + (pb ? " (personal best)" : ""));
        Msg.title(p, "dropper.win-title", pb ? "dropper.win-best-subtitle" : "dropper.win-subtitle", 5, 70, 20,
                "time", time, "fails", fails);
        Msg.send(p, "dropper.finished", "time", time, "fails", fails);
        if (pb && old >= 0) Msg.send(p, "dropper.new-best", "old", Msg.timeExact(old));
        else if (pb) Msg.send(p, "dropper.first-best");
        else Msg.send(p, "dropper.your-best", "best", Msg.timeExact(old));
        p.sendActionBar(Msg.component("dropper.action-finished", "time", time));
        int delay = finishDelay();
        Msg.send(p, "dropper.going-home", "seconds", String.valueOf(delay / 20));
        UUID u = p.getUniqueId();
        r.pending = later(delay, () -> {
            Player q = Bukkit.getPlayer(u);
            if (q == null || runs.get(u) != r || !isPlaying(q)) return;
            r.pending = null;
            plugin.games().leave(q, LeaveReason.FINISHED); // restores the stash; the core then pays the owed reward
        });
    }

    /**
     * Harmless fireworks over the village in front of the finish balcony plus the win jingle. Only the
     * finisher sees them: they are hidden from every other dropper player (who are on their own runs).
     */
    private void fireworks(Player p) {
        Sfx.win(p);
        Location base = p.getLocation();
        UUID u = p.getUniqueId();
        for (int i = 0; i < 10; i++) {
            Location at = base.clone().add((random.nextDouble() - 0.5) * 10, 1 + random.nextDouble() * 2,
                    4 + random.nextDouble() * 6);
            later(i * 6L, () -> {
                Firework fw = Fx.firework(at, Fx.randomEffect(random), 1);
                if (fw == null) return;
                for (Player o : players()) {
                    if (!o.getUniqueId().equals(u)) o.hideEntity(plugin, fw);
                }
            });
        }
    }

    /**
     * Back to a level's start with all motion cleared: the start room before the clock runs (level 1),
     * the board root once it runs (no running time spent walking through the room).
     */
    private void toStart(Player p, Run r, Level lv) {
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
        p.setFireTicks(0);
        p.teleport(r.startMs >= 0 ? lv.boardSpawn(world) : lv.spawn(world));
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
    }

    private static String levelName(Level lv) {
        return Msg.raw("dropper.levels." + lv.key);
    }

    // =====================================================================================
    // Menu
    // =====================================================================================

    @Override
    protected List<Component> statusLines(Player viewer) {
        if (isBuilding()) return List.of(Msg.item("menu.status-building"));
        if (!isReady()) return List.of(Msg.item("menu.status-closed"));
        return List.of(Msg.item("dropper.menu-status", "count", String.valueOf(playerCount()),
                "levels", String.valueOf(DropperLevels.count())));
    }

    @Override
    protected String[] menuArgs() {
        return new String[]{"levels", String.valueOf(DropperLevels.count())};
    }
}
