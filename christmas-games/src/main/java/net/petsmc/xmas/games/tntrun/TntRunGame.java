package net.petsmc.xmas.games.tntrun;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.core.ArenaGame;
import net.petsmc.xmas.core.CoreActionBar;
import net.petsmc.xmas.core.Items;
import net.petsmc.xmas.core.LeaveReason;
import net.petsmc.xmas.core.Msg;
import net.petsmc.xmas.core.Sfx;
import net.petsmc.xmas.core.TipHook;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * TNT Run, "North Pole Plaza" (DESIGN.md 4.1). Hypixel-style: every floor block (and the TNT
 * under it) vanishes {@code remove-delay} ticks after a player touches it; fall through all four
 * floors and you're out; last one standing wins. Double jumps (feathers in the hotbar) use the
 * allowFlight trick and re-arm only on the ground. After {@code meltdown-after} seconds the floors
 * melt from the edge inwards (the next ring turns to magma first).
 * <p>Config ({@code tntrun:} section): remove-delay, double-jumps, double-jump-cooldown (ticks),
 * double-jump-power, double-jump-height, meltdown-after (s), meltdown-interval (ticks),
 * meltdown-warning (s), plus the core keys (time, snowing, icon, min/max-players, countdowns).
 * Round settings are read once at round start, so a /xmas reload mid-round can't break a round.
 */
public final class TntRunGame extends ArenaGame {

    /** Bump whenever the map code changes: the world rebuilds. */
    static final int MAP_VERSION = 9;

    private static final int FEATHER_SLOT = 0;
    private static final String JUMP_TAG = "tntrun-jump";
    /** Ticks standing on something that is not a floor before a player is out (anti-perch). */
    private static final int OFF_FLOOR_TICKS = 10;
    /** Ticks after the meltdown took the last ring before anyone still "alive" is out. */
    private static final int MELTED_GRACE = 100;
    private static final Material TELEGRAPH = Material.MAGMA_BLOCK;

    private TntRunMap.Floors floors;
    /** Pending removals: due tick and packed position, in order (the delay is fixed per round). */
    private final LongArrayFIFOQueue dueTicks = new LongArrayFIFOQueue();
    private final LongArrayFIFOQueue duePos = new LongArrayFIFOQueue();
    /** Floor tops already scheduled or removed this round. */
    private final LongOpenHashSet gone = new LongOpenHashSet();
    private final Map<UUID, Integer> jumps = new HashMap<>();
    private final Map<UUID, Integer> jumpReadyAt = new HashMap<>();
    private final Map<UUID, Integer> offFloor = new HashMap<>();
    private record Credit(UUID player, long atMs) {}
    /** Floor block position -> player who triggered it (for cut-off kill attribution). */
    private final Long2ObjectOpenHashMap<Credit> blockTriggers = new Long2ObjectOpenHashMap<>();
    /** Victim -> last opponent whose triggered floor hole cut them off. */
    private final Map<UUID, Credit> lastCutoff = new HashMap<>();
    private final Map<UUID, Integer> roundKills = new HashMap<>();
    private int now;
    private int meltRing, telegraphed;
    private int[] meltIdx = new int[TntRunMap.FLOORS];
    private boolean meltWarned, melting;
    private int meltedAt = -1;
    private int fxBudget, soundBudget;
    /** Round settings (snapshot at round start). */
    private int delay = 8, meltAt = 3000, meltInterval = 40, warnS = 10;
    private TextDisplay sign;

    public TntRunGame() {
        super("tntrun");
    }

    @Override
    protected int mapVersion() {
        return MAP_VERSION;
    }

    @Override
    protected Blueprint blueprint() {
        return TntRunMap.build();
    }

    // =====================================================================================
    // Settings
    // =====================================================================================

    private int removeDelay() {
        return Math.max(1, cfgInt("remove-delay", 8));
    }

    private int doubleJumps() {
        return Math.max(0, cfgInt("double-jumps", 3));
    }

    private int jumpCooldown() {
        return Math.max(0, cfgInt("double-jump-cooldown", 20));
    }

    private int meltdownAfterTicks() {
        return Math.max(0, cfgInt("meltdown-after", 150)) * 20;
    }

    private int meltdownInterval() {
        return Math.max(1, cfgInt("meltdown-interval", 40));
    }

    private int meltdownWarning() {
        return Math.max(0, cfgInt("meltdown-warning", 10));
    }

    // =====================================================================================
    // Map, spots
    // =====================================================================================

    @Override
    protected void onEnable() {
        floors = TntRunMap.floors();
        StringBuilder sb = new StringBuilder("TNT Run floors (blocks):");
        for (int f = 0; f < TntRunMap.FLOORS; f++) sb.append(' ').append(floors.counts[f]);
        sb.append(" (clipped to nest:");
        for (int f = 0; f < TntRunMap.FLOORS; f++) sb.append(' ').append(floors.clipped[f]);
        log().fine(sb.append(')').toString()); // a map-check line for development, not every boot's log
    }

    @Override
    protected void onMapReady(boolean freshlyBuilt) {
        if (sign != null) despawn(sign);
        sign = spawn(new Location(world, 0.5, TntRunMap.DECK + 5.2, -52.5), TextDisplay.class, t -> {
            t.text(Msg.component(key("lobby-sign")));
            t.setBillboard(Display.Billboard.VERTICAL);
            t.setShadowed(true);
            t.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            t.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                    new org.joml.AxisAngle4f(), new org.joml.Vector3f(1.8f, 1.8f, 1.8f), new org.joml.AxisAngle4f()));
        });
    }

    @Override
    protected void onReload() {
        if (sign != null && sign.isValid()) sign.text(Msg.component(key("lobby-sign")));
    }

    @Override
    protected void beforeRebuild() {
        clearRemovals();
        gone.clear();
        offFloor.clear();
    }

    @Override
    public Location visitLocation() {
        return new Location(world, 36.5, 126, -34.5, 42f, 22f);
    }

    @Override
    protected Location lobbySpawn() {
        return world == null ? null : new Location(world, 0.5, TntRunMap.DECK + 1, -43.5, 0f, 22f);
    }

    @Override
    protected boolean inLobby(Location l) {
        if (l.getWorld() != world) return false;
        return l.getX() >= TntRunMap.LOBBY_X1 - 1 && l.getX() <= TntRunMap.LOBBY_X2 + 2
                && l.getZ() >= TntRunMap.LOBBY_Z1 - 1 && l.getZ() <= TntRunMap.LOBBY_Z2 + 2
                && l.getY() >= TntRunMap.DECK - 5;
    }

    /** Start spots: the six arm spots first (shuffled), then the hexagon ring, then the middle. */
    @Override
    protected List<Location> spawnPoints() {
        List<double[]> all = TntRunMap.spawnSpots();
        List<Location> out = new ArrayList<>();
        int[][] groups = {{0, 6}, {6, 12}, {12, all.size()}};
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int[] g : groups) {
            List<Location> part = new ArrayList<>();
            for (int i = g[0]; i < g[1]; i++) {
                double[] s = all.get(i);
                part.add(new Location(world, s[0], TntRunMap.FLOOR_Y[0] + 1, s[1], (float) s[2], 10f));
            }
            Collections.shuffle(part, rnd);
            out.addAll(part);
        }
        return out;
    }

    @Override
    protected Location spectateSpot() {
        return new Location(world, 0.5, 122, 38.5, 180f, 36f);
    }

    @Override
    protected boolean inBounds(Location l) {
        double r2 = l.getX() * l.getX() + l.getZ() * l.getZ();
        return r2 <= TntRunMap.BOUNDS_R * TntRunMap.BOUNDS_R && l.getY() < 160;
    }

    @Override
    protected double deathY() {
        return TntRunMap.DEATH_Y;
    }

    // =====================================================================================
    // Round
    // =====================================================================================

    @Override
    protected void onLobbyJoin(Player p) {
        Msg.send(p, key("how-to"));
    }

    @Override
    protected void prepareKit(Player p) {
        int n = doubleJumps();
        jumps.put(p.getUniqueId(), n);
        jumpReadyAt.put(p.getUniqueId(), 0);
        p.setAllowFlight(false);
        p.setFlying(false);
        updateFeathers(p, n);
        p.getInventory().setHeldItemSlot(FEATHER_SLOT);
    }

    @Override
    protected void onRoundStart(List<Player> players) {
        clearRemovals();
        // the floors are whole at every round start (pasted on reset, or freshly built)
        gone.clear();
        offFloor.clear();
        blockTriggers.clear();
        lastCutoff.clear();
        roundKills.clear();
        delay = removeDelay();
        meltAt = meltdownAfterTicks();
        meltInterval = meltdownInterval();
        warnS = Math.min(meltdownWarning(), meltAt / 20);
        now = 0;
        meltRing = 0;
        telegraphed = 0;
        meltedAt = -1;
        meltIdx = new int[TntRunMap.FLOORS];
        meltWarned = false;
        melting = false;
        for (Player p : players) Msg.send(p, key("round-start"), "jumps", String.valueOf(doubleJumps()));
    }

    @Override
    protected void onGo() {
        for (Player p : alivePlayers()) {
            if (jumps.getOrDefault(p.getUniqueId(), 0) > 0) p.setAllowFlight(true);
        }
    }

    @Override
    protected void onTick(int tick) {
        now = tick;
        fxBudget = 14;
        soundBudget = 4;
        List<Player> alive = alivePlayers();
        // 1) schedule the blocks under everyone
        for (Player p : alive) {
            if (p.getWorld() != world) continue;
            markUnder(p, tick + delay);
        }
        // 2) remove what is due
        while (!dueTicks.isEmpty() && dueTicks.firstLong() <= tick) {
            dueTicks.dequeueLong();
            removeTop(duePos.dequeueLong(), true);
        }
        // 3) re-arm double jumps on the ground (also at 0 jumps, so a try says "none left")
        for (Player p : alive) {
            UUID u = p.getUniqueId();
            if (p.getAllowFlight()) continue;
            if (tick >= jumpReadyAt.getOrDefault(u, 0) && grounded(p)) p.setAllowFlight(true);
        }
        // 4) anti-perch: standing on anything that is not a floor (decor, a ledge) puts you out
        for (Player p : alive) {
            if (p.getWorld() != world) continue;
            UUID u = p.getUniqueId();
            if (!standingOffFloor(p)) {
                offFloor.remove(u);
                continue;
            }
            int n = offFloor.merge(u, 1, Integer::sum);
            if (n >= OFF_FLOOR_TICKS) {
                offFloor.remove(u);
                Location l = p.getLocation();
                log().info(String.format("TNT Run: %s stood on a non-floor block at %.1f %.1f %.1f",
                        p.getName(), l.getX(), l.getY(), l.getZ()));
                eliminate(p, "perch");
                if (!isGo()) return; // that ended the round
            }
        }
        // 5) meltdown
        int warnAt = meltAt - warnS * 20;
        if (!meltWarned && warnS > 0 && tick >= warnAt && tick < meltAt) {
            meltWarned = true;
            Msg.broadcast(participants(), key("meltdown-warning"), "seconds", String.valueOf(warnS));
            for (Player p : participants()) Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 0.6f);
        }
        if (!melting && tick >= meltAt - meltInterval) telegraph(1);
        if (tick >= meltAt && (!melting || (tick - meltAt) % meltInterval == 0)) meltStep(!melting);
        if (melting && meltedAt < 0 && allMelted()) meltedAt = tick;
        if (meltedAt >= 0 && tick - meltedAt >= MELTED_GRACE) {
            // nothing is left to stand on: whoever is somehow still up is out (the round must end)
            for (Player p : alivePlayers()) {
                eliminate(p, "fell");
                if (!isGo()) return;
            }
        }
        // 6) action bar
        if (tick % 10 == 0) {
            String aliveN = String.valueOf(alive.size());
            for (Player p : alive) {
                String j = String.valueOf(jumps.getOrDefault(p.getUniqueId(), 0));
                if (melting) {
                    Msg.actionBar(p, key("hud-meltdown"), "jumps", j, "alive", aliveN);
                } else if (warnS > 0 && tick >= warnAt) {
                    Msg.actionBar(p, key("hud-meltdown-soon"), "jumps", j, "alive", aliveN,
                            "seconds", String.valueOf(Math.max(1, (meltAt - tick + 19) / 20)));
                } else {
                    Msg.actionBar(p, key("hud"), "jumps", j, "alive", aliveN,
                            "time", Msg.time(Math.max(0, meltAt - tick) * 50L));
                }
            }
        }
    }

    @Override
    protected void onRoundEnd() {
        clearRemovals();
        melting = false;
        offFloor.clear();
        blockTriggers.clear();
        lastCutoff.clear();
        roundKills.clear();
        for (Player p : alivePlayers()) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
        for (Player p : players()) CoreActionBar.clear(p);
    }

    @Override
    protected String[] activeSidebarDetail(Player p) {
        int left = jumps.getOrDefault(p.getUniqueId(), 0);
        return new String[]{"Double Jumps", (left > 0 ? "&#4DDC1E" : "&#FF4444") + left};
    }

    @Override
    protected void onEliminated(Player p, String cause) {
        log().info("TNT Run: " + p.getName() + " is out (" + cause + ") after " + (now / 20) + " s");
        Credit cr = lastCutoff.remove(p.getUniqueId());
        if (cr != null && System.currentTimeMillis() - cr.atMs() <= 7500L) {
            Player killer = Bukkit.getPlayer(cr.player());
            if (killer != null && killer.isOnline() && !killer.equals(p)) {
                int kills = roundKills.merge(killer.getUniqueId(), 1, Integer::sum);
                awardKillCandyCanes(killer, p, kills);
            }
        }
        jumps.remove(p.getUniqueId());
        jumpReadyAt.remove(p.getUniqueId());
        offFloor.remove(p.getUniqueId());
    }

    @Override
    protected void onPlayerLeave(Player p, LeaveReason reason) {
        jumps.remove(p.getUniqueId());
        jumpReadyAt.remove(p.getUniqueId());
        offFloor.remove(p.getUniqueId());
        lastCutoff.remove(p.getUniqueId());
    }

    @Override
    protected void resetArena(Runnable done) {
        clearRemovals();
        gone.clear();
        paste(floors.bp).whenComplete((v, err) -> {
            if (err != null) log().warning("TNT Run floor reset failed: " + err);
            done.run();
        });
    }

    private void clearRemovals() {
        dueTicks.clear();
        duePos.clear();
    }

    // =====================================================================================
    // Floor removal
    // =====================================================================================

    /** Schedules every floor top under the player's bounding box (and up to 2 below while airborne). */
    private void markUnder(Player p, int due) {
        Location l = p.getLocation();
        double x = l.getX(), y = l.getY(), z = l.getZ();
        int base = (int) Math.floor(y - 0.1);
        long nowMs = System.currentTimeMillis();
        UUID pu = p.getUniqueId();
        for (int cx = 0; cx < 2; cx++)
            for (int cz = 0; cz < 2; cz++) {
                int bx = (int) Math.floor(x + (cx == 0 ? -0.3 : 0.3));
                int bz = (int) Math.floor(z + (cz == 0 ? -0.3 : 0.3));
                for (int dy = 0; dy <= 2; dy++) {
                    long pos = Blueprint.pack(bx, base - dy, bz);
                    if (floors.tops.contains(pos)) {
                        if (gone.add(pos)) {
                            dueTicks.enqueue(due);
                            duePos.enqueue(pos);
                            blockTriggers.put(pos, new Credit(pu, nowMs));
                        } else {
                            // Stepping over/falling through a hole recently opened by another player = cut-off credit!
                            Credit cr = blockTriggers.get(pos);
                            if (cr != null && !cr.player().equals(pu) && nowMs - cr.atMs() <= 5500L) {
                                lastCutoff.put(pu, new Credit(cr.player(), nowMs));
                            }
                        }
                    }
                }
            }
    }

    /** Sets a floor top, the TNT under it and any icicle under that to air (no physics). */
    private void removeTop(long pos, boolean fx) {
        int x = Blueprint.unpackX(pos), y = Blueprint.unpackY(pos), z = Blueprint.unpackZ(pos);
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
        Block top = world.getBlockAt(x, y, z);
        if (top.getType().isAir()) return;
        top.setType(Material.AIR, false);
        Block tnt = world.getBlockAt(x, y - 1, z);
        if (tnt.getType() == Material.TNT) tnt.setType(Material.AIR, false);
        for (int i = 2; i <= 9; i++) {
            Block c = world.getBlockAt(x, y - i, z);
            Material m = c.getType();
            if (m == Material.END_ROD) { // the icicle's tip ends it
                c.setType(Material.AIR, false);
                break;
            }
            if (m != Material.PACKED_ICE && m != Material.BLUE_ICE && m != Material.ICE) break;
            c.setType(Material.AIR, false);
        }
        if (fx && fxBudget-- > 0) {
            world.spawnParticle(Particle.SNOWFLAKE, x + 0.5, y + 0.6, z + 0.5, 4, 0.3, 0.1, 0.3, 0.01);
            if (soundBudget-- > 0) {
                world.playSound(new Location(world, x + 0.5, y + 0.5, z + 0.5), Sound.BLOCK_SNOW_BREAK,
                        org.bukkit.SoundCategory.BLOCKS, 0.35f, 1.3f + (float) Math.random() * 0.4f);
            }
        }
    }

    /** One meltdown step: every floor loses its next outer ring; the ring after it turns to magma. */
    private void meltStep(boolean first) {
        if (first) {
            melting = true;
            for (Player p : participants()) {
                Msg.title(p, key("meltdown-title"), key("meltdown-subtitle"), 5, 40, 10);
                Sfx.play(p, Sound.ENTITY_WITHER_SPAWN, 0.35f, 1.6f);
            }
            Msg.broadcast(participants(), key("meltdown-start"));
        }
        meltRing++;
        for (int f = 0; f < TntRunMap.FLOORS; f++) {
            long[] ring = floors.byRing[f];
            double[] dist = floors.dist[f];
            if (ring.length == 0) continue;
            double thr = dist[0] - meltRing + 1;
            int i = meltIdx[f];
            int k = 0;
            while (i < ring.length && dist[i] >= thr) {
                long pos = ring[i++];
                // also blocks already scheduled under someone: the meltdown takes them now
                gone.add(pos);
                removeTop(pos, (k++ % 4) == 0);
            }
            meltIdx[f] = i;
        }
        telegraph(meltRing + 1);
    }

    /** Turns the tops of meltdown ring {@code ring} (1 = outermost) to magma: they go next. */
    private void telegraph(int ring) {
        if (ring <= telegraphed) return;
        telegraphed = ring;
        for (int f = 0; f < TntRunMap.FLOORS; f++) {
            long[] tops = floors.byRing[f];
            double[] dist = floors.dist[f];
            if (tops.length == 0) continue;
            double thr = dist[0] - ring + 1;
            for (int i = meltIdx[f]; i < tops.length && dist[i] >= thr; i++) {
                long pos = tops[i];
                int x = Blueprint.unpackX(pos), y = Blueprint.unpackY(pos), z = Blueprint.unpackZ(pos);
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                Block b = world.getBlockAt(x, y, z);
                if (!b.getType().isAir()) b.setType(TELEGRAPH, false);
            }
        }
    }

    private boolean allMelted() {
        for (int f = 0; f < TntRunMap.FLOORS; f++) if (meltIdx[f] < floors.byRing[f].length) return false;
        return true;
    }

    /** True when solid ground is right under the player's feet (server-side check). */
    private boolean grounded(Player p) {
        Location l = p.getLocation();
        double y = l.getY();
        if (y - Math.floor(y) > 0.02) return false;
        int by = (int) Math.floor(y) - 1;
        for (int cx = 0; cx < 2; cx++)
            for (int cz = 0; cz < 2; cz++) {
                int bx = (int) Math.floor(l.getX() + (cx == 0 ? -0.3 : 0.3));
                int bz = (int) Math.floor(l.getZ() + (cz == 0 ? -0.3 : 0.3));
                if (world.getBlockAt(bx, by, bz).getType().isSolid()) return true;
            }
        return false;
    }

    /** On the ground, but no floor top under any corner of the feet (or one block lower: fences). */
    @SuppressWarnings("deprecation")
    private boolean standingOffFloor(Player p) {
        if (!grounded(p) && !p.isOnGround()) return false;
        Location l = p.getLocation();
        int by = (int) Math.floor(l.getY() - 0.01);
        for (int cx = 0; cx < 2; cx++)
            for (int cz = 0; cz < 2; cz++) {
                int bx = (int) Math.floor(l.getX() + (cx == 0 ? -0.3 : 0.3));
                int bz = (int) Math.floor(l.getZ() + (cz == 0 ? -0.3 : 0.3));
                for (int dy = 0; dy <= 1; dy++)
                    if (floors.tops.contains(Blueprint.pack(bx, by - dy, bz))) return false;
            }
        return true;
    }

    // =====================================================================================
    // Double jump
    // =====================================================================================

    private static boolean isJumpItem(ItemStack it) {
        return it != null && JUMP_TAG.equals(Items.tagOf(it));
    }

    /** Puts the jump counter in slot 1 (feathers, or a grey "none left" marker) and nowhere else. */
    private void updateFeathers(Player p, int n) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (isJumpItem(inv.getItem(i))) inv.setItem(i, null);
        if (isJumpItem(inv.getItemInOffHand())) inv.setItemInOffHand(null);
        ItemStack it;
        if (n <= 0) {
            it = Items.named(Material.GRAY_DYE, key("item-jump-none-name"), key("item-jump-none-lore"));
        } else {
            it = Items.named(Material.FEATHER, key("item-jump-name"), key("item-jump-lore"),
                    "jumps", String.valueOf(n));
            it.setAmount(Math.min(64, n));
        }
        inv.setItem(FEATHER_SLOT, TipHook.restyle(Items.tag(it, JUMP_TAG), p));
    }

    private void doubleJump(Player p) {
        UUID u = p.getUniqueId();
        int left = jumps.getOrDefault(u, 0);
        if (left <= 0) {
            Msg.actionBar(p, key("jump-none"));
            return;
        }
        if (now < jumpReadyAt.getOrDefault(u, 0)) return;
        Vector dir = p.getLocation().getDirection().setY(0);
        double power = cfgDouble("double-jump-power", 0.75), height = cfgDouble("double-jump-height", 0.62);
        if (dir.lengthSquared() < 1e-6) dir = new Vector(0, 0, 0);
        else dir.normalize().multiply(power);
        dir.setY(height);
        p.setVelocity(dir);
        p.setFallDistance(0f);
        left--;
        jumps.put(u, left);
        jumpReadyAt.put(u, now + jumpCooldown());
        updateFeathers(p, left);
        Location l = p.getLocation();
        world.spawnParticle(Particle.CLOUD, l.getX(), l.getY() + 0.1, l.getZ(), 10, 0.3, 0.05, 0.3, 0.02);
        world.spawnParticle(Particle.SNOWFLAKE, l.getX(), l.getY() + 0.2, l.getZ(), 10, 0.4, 0.1, 0.4, 0.02);
        world.playSound(l, Sound.ENTITY_ENDER_DRAGON_FLAP, org.bukkit.SoundCategory.PLAYERS, 0.5f, 1.7f);
        Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.4f + 0.1f * left);
        Msg.actionBar(p, key("jump-used"), "jumps", String.valueOf(left));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!isPlaying(p) || p.getWorld() != world) return;
        org.bukkit.GameMode gm = p.getGameMode();
        if (gm == org.bukkit.GameMode.CREATIVE || gm == org.bukkit.GameMode.SPECTATOR) return;
        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        if (!e.isFlying() || !isAlive(p) || !isGo()) return;
        doubleJump(p);
    }

    /**
     * Right-clicking the feather also double-jumps (handy for players who don't know the trick),
     * under the same rule as the jump key: one per landing (allowFlight is only set on the ground).
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onFeather(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (!isPlaying(p) || p.getWorld() != world) return;
        if (!isJumpItem(e.getItem())) return;
        e.setCancelled(true);
        if (!isAlive(p) || !isGo()) return;
        if (jumps.getOrDefault(p.getUniqueId(), 0) <= 0) {
            Msg.actionBar(p, key("jump-none"));
            return;
        }
        if (!p.getAllowFlight()) {
            Msg.actionBar(p, key("jump-wait"));
            return;
        }
        p.setFlying(false);
        p.setAllowFlight(false);
        doubleJump(p);
    }

    /** No in-world teleports for players in the round (a /tpa or a pet's warp would save a falling player). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        if (!isGo() || !isAlive(p) || e.getTo() == null) return;
        if (e.getTo().getWorld() != world || e.getFrom().getWorld() != world) return;
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        if (c == PlayerTeleportEvent.TeleportCause.COMMAND || c == PlayerTeleportEvent.TeleportCause.PLUGIN) e.setCancelled(true);
    }

    // =====================================================================================
    // The jump counter stays put in slot 1 (no moving, dragging or offhand swaps)
    // =====================================================================================

    private boolean locksInventory(Player p) {
        // Only lock inventory during an active round (never in the lobby, so players can use their Backpack!).
        return isAlive(p) && isInActiveMultiplayerMatch(p) && p.getWorld() == world
                && p.getGameMode() != org.bukkit.GameMode.CREATIVE;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (locksInventory(p) || (isPlaying(p) && (isJumpItem(e.getCurrentItem()) || isJumpItem(e.getCursor())))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (locksInventory(p) || (isPlaying(p) && isJumpItem(e.getOldCursor()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (locksInventory(p) || (isPlaying(p) && (isJumpItem(e.getMainHandItem()) || isJumpItem(e.getOffHandItem())))) {
            e.setCancelled(true);
        }
    }

    // =====================================================================================
    // TNT never primes or explodes here (the core guards it too)
    // =====================================================================================

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTntPrime(TNTPrimeEvent e) {
        if (e.getBlock().getWorld() == world) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplosionPrime(ExplosionPrimeEvent e) {
        if (e.getEntity().getWorld() == world) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTntSpawn(EntitySpawnEvent e) {
        if (e.getEntity() instanceof TNTPrimed && e.getLocation().getWorld() == world) e.setCancelled(true);
    }
}
