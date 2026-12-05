package net.petsmc.xmas.games.skate;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.core.BaseGame;
import net.petsmc.xmas.core.Fx;
import net.petsmc.xmas.core.GameBar;
import net.petsmc.xmas.core.Items;
import net.petsmc.xmas.core.LeaveReason;
import net.petsmc.xmas.core.MenuRowInfo;
import net.petsmc.xmas.core.Msg;
import net.petsmc.xmas.core.Rewards;
import net.petsmc.xmas.core.Sfx;
import net.petsmc.xmas.core.SidebarInfo;
import net.petsmc.xmas.core.Stats;
import net.petsmc.xmas.core.TipHook;
import net.petsmc.xmas.games.skate.IceSkateMap.Checkpoint;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.boat.SpruceBoat;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * North Pole Ice Skating / Ice Drift Circuit ("skate"): solo Christmas blue-ice boat drift race!
 * <ul>
 *   <li>3 laps around a sweeping ~480-block Blue-Ice alpine circuit with 6 ordered checkpoints
 *       (Start Pavilion, Gingerbread Village, Giant Tree, Crystal Ice Cavern, Covered Bridge, Candy-Cane Chicane).</li>
 *   <li>Every player gets their own Spruce Ice Sled with full player &amp; boat isolation so unlimited
 *       players can race solo simultaneously without collisions.</li>
 *   <li>Awards Candy Canes on every lap (+150), full race completion (+500), and personal best (+150).</li>
 *   <li>Slot 9 stays free for the player's Backpack (no Leave bed).</li>
 * </ul>
 */
public final class IceSkateGame extends BaseGame {

    static final int MAP_VERSION = 1;

    private static final String TAG_CHECKPOINT = "skate-cp";
    private static final String TAG_RESTART = "skate-restart";

    private static final class Run {
        int lap = 1;           // 1..totalLaps
        int nextCp = 1;        // 1..CHECKPOINTS-1, then 0 = Start/Finish line to complete lap
        int lastCp = 0;        // last cleared checkpoint index (0 = start)
        long startMs = -1;     // -1 until player starts moving off the grid
        long endMs = -1;
        boolean finished;
        boolean mounted;
        boolean allowDismount;
        Boat boat;
        double lastX, lastZ;
        double speedBps;
        GameBar bar;
        BukkitTask pending;
    }

    private final Map<UUID, Run> runs = new HashMap<>();
    private final Random random = new Random();
    private TextDisplay startSign;
    private int ticks;

    public IceSkateGame() {
        super("skate");
    }

    @Override
    protected int mapVersion() {
        return MAP_VERSION;
    }

    @Override
    protected Blueprint blueprint() {
        return IceSkateMap.build();
    }

    @Override
    public Location visitLocation() {
        return IceSkateMap.visitLocation(world);
    }

    @Override
    public String topStat() {
        return Stats.BEST_MS;
    }

    @Override
    public boolean hasFinished(Player p) {
        Run r = runs.get(p.getUniqueId());
        return r != null && r.finished && isPlaying(p);
    }

    @Override
    protected Material iconMaterial() {
        Material m = Material.matchMaterial(cfgString("icon", "BLUE_ICE"));
        return m == null ? Material.BLUE_ICE : m;
    }

    private int totalLaps() {
        return Math.max(1, Math.min(10, cfgInt("laps", 3)));
    }

    private int finishDelay() {
        return Math.max(20, Math.min(600, cfgInt("finish-delay", 100)));
    }

    @Override
    protected void onEnable() {
        every(1, this::tick);
    }

    @Override
    protected void onMapReady(boolean freshlyBuilt) {
        if (startSign != null) despawn(startSign);
        Checkpoint start = IceSkateMap.checkpoints().get(0);
        Location at = new Location(world, start.x(), IceSkateMap.TRACK_Y + 5.8, start.z());
        startSign = spawn(at, TextDisplay.class, td -> {
            td.text(Msg.component("skate.sign"));
            td.setBillboard(Display.Billboard.VERTICAL);
            td.setShadowed(true);
            td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            td.setLineWidth(320);
        });
    }

    @Override
    protected void onReload() {
        if (startSign != null && startSign.isValid()) startSign.text(Msg.component("skate.sign"));
    }

    // =====================================================================================
    // Join / Leave / Kit / Sled Spawning
    // =====================================================================================

    @Override
    protected boolean onJoin(Player p) {
        Location start = IceSkateMap.startLocation(world);
        if (!prepare(p, start)) return false;

        Run r = new Run();
        r.lastX = start.getX();
        r.lastZ = start.getZ();
        r.bar = new GameBar(Msg.component("skate.bar-ready", "laps", String.valueOf(totalLaps())), BossBar.Color.PINK);
        r.bar.progress(0f);
        runs.put(p.getUniqueId(), r);
        r.bar.show(p);

        if (cfgBool("hide-others", true)) {
            isolate(p);
            // Hide other racers' boats from this player
            for (Map.Entry<UUID, Run> e : runs.entrySet()) {
                if (!e.getKey().equals(p.getUniqueId()) && e.getValue().boat != null) {
                    p.hideEntity(plugin, e.getValue().boat);
                }
            }
        }

        giveKit(p);
        stats().addPlay(p, id());
        Sfx.join(p);

        int laps = totalLaps();
        Msg.title(p, "skate.welcome-title", "skate.welcome-subtitle", 10, 50, 15, "laps", String.valueOf(laps));
        Msg.send(p, "skate.welcome", "laps", String.valueOf(laps));
        long best = bestTime(p.getUniqueId());
        if (best >= 0) Msg.send(p, "skate.your-best", "best", Msg.timeExact(best));

        // Mount into Ice Sled 2 ticks after teleport so client always receives the mount cleanly!
        UUID u = p.getUniqueId();
        later(2, () -> {
            Player q = Bukkit.getPlayer(u);
            Run cur = runs.get(u);
            if (q != null && cur == r && isPlaying(q)) {
                mountAt(q, cur, IceSkateMap.startLocation(world));
            }
        });
        return true;
    }

    @Override
    public void hideBar(Player p) {
        Run r = runs.get(p.getUniqueId());
        if (r != null && r.bar != null) r.bar.hide(p);
    }

    @Override
    protected void onLeave(Player p, LeaveReason reason) {
        Run r = runs.remove(p.getUniqueId());
        if (r == null) return;
        if (r.pending != null) r.pending.cancel();
        r.bar.hideAll();
        releaseBoatForExit(r, reason);
    }

    @Override
    protected void onDisable() {
        for (Run r : runs.values()) {
            if (r.pending != null) r.pending.cancel();
            r.bar.hideAll();
            removeBoat(r);
        }
        runs.clear();
    }

    private void giveKit(Player p) {
        // Unified minigame hotbar: 0 Checkpoint, 1 Restart, 7 Leave Game, 8 Backpack.
        ItemStack cpItem = TipHook.restyle(Items.tag(Items.checkpointButton("skate.item-cp-name", "skate.item-cp-lore"), TAG_CHECKPOINT), p);
        ItemStack rsItem = TipHook.restyle(Items.tag(Items.resetButton("skate.item-restart-name", "skate.item-restart-lore"), TAG_RESTART), p);
        p.getInventory().setItem(0, cpItem);
        p.getInventory().setItem(1, rsItem);
        Items.giveLeaveItem(p);
        p.getInventory().setHeldItemSlot(0);
    }

    /**
     * Releases the Ice Sled when leaving the game world without calling {@code boat.eject()}, so Paper's
     * {@code ServerPlayer.teleport} detaches the rider silently instead of firing a Boat dismount side-jump.
     */
    private void releaseBoatForExit(Run r, LeaveReason reason) {
        r.allowDismount = true;
        r.mounted = false;
        Boat boat = r.boat;
        r.boat = null;
        if (boat == null) return;
        if (reason == LeaveReason.DISABLE || !plugin.isEnabled()) {
            boat.eject();
            despawn(boat);
        } else {
            later(1, () -> despawn(boat));
        }
    }

    private void removeBoat(Run r) {
        r.allowDismount = true;
        r.mounted = false;
        if (r.boat != null) {
            r.boat.eject();
            despawn(r.boat);
            r.boat = null;
        }
    }

    private void mountAt(Player p, Run r, Location at) {
        removeBoat(r);
        Location loc = at.clone();
        loc.setY(IceSkateMap.TRACK_Y + 1.05);
        p.teleport(loc);
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
        SpruceBoat boat = spawn(loc, SpruceBoat.class, b -> {
            b.setInvulnerable(true);
            b.setRotation(loc.getYaw(), 0f);
        });
        r.boat = boat;
        if (cfgBool("hide-others", true)) {
            for (Player other : players()) {
                if (!other.equals(p)) other.hideEntity(plugin, boat);
            }
        }
        boat.addPassenger(p);
        r.allowDismount = false;
        r.mounted = true;
        r.lastX = loc.getX();
        r.lastZ = loc.getZ();
    }

    // =====================================================================================
    // Hotbar Items & Boat Protection
    // =====================================================================================

    private static boolean isSkateButton(ItemStack it) {
        String tag = Items.tagOf(it);
        return TAG_CHECKPOINT.equals(tag) || TAG_RESTART.equals(tag);
    }

    private boolean handleButton(Player p, ItemStack item) {
        Run r = runs.get(p.getUniqueId());
        if (r == null || r.finished || p.getWorld() != world) return false;
        String tag = Items.tagOf(item);
        if (TAG_CHECKPOINT.equals(tag)) {
            Checkpoint cp = IceSkateMap.checkpoints().get(r.lastCp);
            Location to = (r.lastCp == 0 && r.startMs < 0) ? IceSkateMap.startLocation(world) : cp.spawn(world);
            mountAt(p, r, to);
            Sfx.play(p, Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.5f);
            Msg.actionBar(p, "skate.reset-cp");
            return true;
        }
        if (TAG_RESTART.equals(tag)) {
            r.lap = 1;
            r.nextCp = 1;
            r.lastCp = 0;
            r.startMs = -1;
            r.endMs = -1;
            mountAt(p, r, IceSkateMap.startLocation(world));
            Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.2f);
            Msg.actionBar(p, "skate.restarted");
            return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onItemUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isSkateButton(e.getItem())) return;
        e.setCancelled(true);
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
        handleButton(e.getPlayer(), e.getItem());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityRightClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        handleEntityClick(e.getPlayer(), e);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityAtRightClick(PlayerInteractAtEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        handleEntityClick(e.getPlayer(), e);
    }

    private void handleEntityClick(Player p, org.bukkit.event.Cancellable e) {
        if (p.getWorld() != world || !runs.containsKey(p.getUniqueId())) return;
        ItemStack held = p.getInventory().getItemInMainHand();
        if (isSkateButton(held)) {
            e.setCancelled(true);
            handleButton(p, held);
        } else if (Items.isLeaveItem(held)) {
            e.setCancelled(true);
            plugin.games().leave(p, LeaveReason.ITEM);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !runs.containsKey(p.getUniqueId())) return;
        boolean hit = isSkateButton(e.getCurrentItem()) || isSkateButton(e.getCursor());
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            hit |= isSkateButton(p.getInventory().getItem(e.getHotbarButton()));
        }
        if (e.getClick() == ClickType.SWAP_OFFHAND) hit |= isSkateButton(p.getInventory().getItemInOffHand());
        if (hit) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvDrag(InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p && runs.containsKey(p.getUniqueId()) && isSkateButton(e.getOldCursor())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrop(PlayerDropItemEvent e) {
        if (runs.containsKey(e.getPlayer().getUniqueId()) && isSkateButton(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        if (runs.containsKey(e.getPlayer().getUniqueId())
                && (isSkateButton(e.getMainHandItem()) || isSkateButton(e.getOffHandItem()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onVehicleDamage(VehicleDamageEvent e) {
        if (e.getVehicle().getWorld() == world) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onVehicleDestroy(VehicleDestroyEvent e) {
        if (e.getVehicle().getWorld() == world) e.setCancelled(true);
    }

    /**
     * Allows cross-world teleports (/spawn, /is, /levels, /pets nursery, /tp, Leave Game) to detach from the
     * Ice Sled cleanly without the dismount guard cancelling the exit or jumping the player to a side block.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLeaveTeleport(PlayerTeleportEvent e) {
        Location to = e.getTo();
        if (to == null || to.getWorld() == null || to.getWorld().equals(world)) return;
        if (!e.getFrom().getWorld().equals(world)) return;
        Run r = runs.get(e.getPlayer().getUniqueId());
        if (r == null) return;
        r.allowDismount = true;
        r.mounted = false;
        if (r.bar != null) r.bar.hide(e.getPlayer());
        Boat boat = r.boat;
        r.boat = null;
        if (boat != null) later(1, () -> despawn(boat));
    }

    /** Racers stay locked in their Ice Sled until checkpoint reset, restart, or leaving the game. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleExit(VehicleExitEvent e) {
        if (!(e.getExited() instanceof Player p)) return;
        Run r = runs.get(p.getUniqueId());
        if (r != null && !r.allowDismount && e.getVehicle().getWorld() == world) {
            e.setCancelled(true);
        }
    }

    /** Companion dismount guard for Paper 26.2 + Bedrock sneak-dismount packets. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDismount(EntityDismountEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Run r = runs.get(p.getUniqueId());
        if (r != null && !r.allowDismount && e.getDismounted().getWorld() == world) {
            e.setCancelled(true);
        }
    }

    /** Prevents entering any vehicle other than the player's own Ice Sled. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleEnter(VehicleEnterEvent e) {
        if (!(e.getEntered() instanceof Player p)) return;
        Run r = runs.get(p.getUniqueId());
        if (r != null && r.boat != null && !r.boat.equals(e.getVehicle()) && e.getVehicle().getWorld() == world) {
            e.setCancelled(true);
        }
    }

    // =====================================================================================
    // Tick Loop (Checkpoints, Laps, Speedometer, Drift Particles)
    // =====================================================================================

    private void tick() {
        ticks++;
        if (runs.isEmpty()) return;
        List<Checkpoint> cps = IceSkateMap.checkpoints();
        int laps = totalLaps();

        for (Player p : players()) {
            if (isLeaving(p)) continue;
            Run r = runs.get(p.getUniqueId());
            if (r == null || !p.isOnline() || p.getWorld() != world) continue;

            // Enforce boat lock on every tick (guards against client/Bedrock dismount desyncs)
            if (r.mounted && !r.allowDismount) {
                if (r.boat == null || !r.boat.isValid() || r.boat.isDead()) {
                    Location rejoin = p.getLocation();
                    if (rejoin.getY() < IceSkateMap.TRACK_Y - 2) rejoin = cps.get(r.lastCp).spawn(world);
                    mountAt(p, r, rejoin);
                    continue;
                }
                if (p.getVehicle() != r.boat) {
                    r.boat.addPassenger(p);
                }
            }

            if (r.finished) {
                if (ticks % 4 == 0) updateBar(r, laps);
                continue;
            }

            Location l = p.getLocation();
            double px = l.getX(), py = l.getY(), pz = l.getZ();

            // Safety net: if somehow fallen below track, bounce cleanly back to last checkpoint
            if (py < IceSkateMap.TRACK_Y - 8) {
                Checkpoint back = cps.get(r.lastCp);
                mountAt(p, r, back.spawn(world));
                Sfx.fail(p);
                continue;
            }

            // Compute live speed in blocks/sec (smoothed)
            double stepDist = Math.hypot(px - r.lastX, pz - r.lastZ);
            r.lastX = px;
            r.lastZ = pz;
            double instantBps = Math.min(80.0, stepDist * 20.0);
            r.speedBps = r.speedBps * 0.7 + instantBps * 0.3;

            // Start the clock once the racer leaves the start pad
            if (r.startMs < 0) {
                Location start = IceSkateMap.startLocation(world);
                if (Math.hypot(px - start.getX(), pz - start.getZ()) > 3.0) {
                    r.startMs = System.currentTimeMillis();
                    Sfx.go(p);
                }
            }

            // Sparkly snow/frost drift particles behind the sled at speed!
            if (ticks % 2 == 0 && r.speedBps > 10.0) {
                p.spawnParticle(Particle.SNOWFLAKE, px, py + 0.15, pz, 3, 0.35, 0.1, 0.35, 0.02);
                if (r.speedBps > 28.0) {
                    p.spawnParticle(Particle.END_ROD, px, py + 0.2, pz, 1, 0.25, 0.05, 0.25, 0.01);
                }
            }

            // Ordered checkpoint & lap crossing check!
            Checkpoint target = cps.get(r.nextCp);
            if (target.contains(px, pz)) {
                if (r.nextCp == 0) {
                    // Crossed Start/Finish after clearing all checkpoints -> Lap complete!
                    onLapComplete(p, r, laps);
                } else {
                    r.lastCp = r.nextCp;
                    r.nextCp = (r.nextCp + 1) % IceSkateMap.CHECKPOINTS;
                    Sfx.play(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.25f + r.lastCp * 0.08f);
                    p.spawnParticle(Particle.HAPPY_VILLAGER, px, py + 1.0, pz, 12, 0.6, 0.4, 0.6, 0.05);
                }
            }

            if (ticks % 3 == 0) updateBar(r, laps);
            if (ticks % 5 == 0) {
                String nextName = cpName(cps.get(r.nextCp));
                Msg.actionBar(p, "skate.hud",
                        "speed", String.format(java.util.Locale.ROOT, "%.1f", r.speedBps),
                        "lap", String.valueOf(r.lap),
                        "laps", String.valueOf(laps),
                        "cp", String.valueOf(r.lastCp),
                        "total", String.valueOf(IceSkateMap.CHECKPOINTS - 1),
                        "next", nextName);
            }
        }
    }

    private void onLapComplete(Player p, Run r, int laps) {
        long now = System.currentTimeMillis();
        if (r.startMs < 0) r.startMs = now;
        long elapsed = now - r.startMs;

        if (r.lap < laps) {
            int doneLap = r.lap;
            r.lap++;
            r.lastCp = 0;
            r.nextCp = 1;
            int lapCandy = Rewards.skateLapCandyCanes();
            int awarded = 0;
            if (lapCandy > 0) {
                awarded = Rewards.giveDailyCandyCanes(p, id(), "lap-" + doneLap, lapCandy, "Ice Skating Lap " + doneLap);
            }
            Sfx.success(p);
            boolean finalLap = (r.lap == laps);
            String titleKey = awarded > 0
                    ? "skate.lap-canes-title"
                    : (finalLap ? "skate.final-lap-title" : "skate.lap-title");
            String subKey = finalLap ? "skate.final-lap-subtitle" : "skate.lap-subtitle";
            Msg.title(p, titleKey, subKey, 2, 26, 8,
                    "canes", Msg.comma(awarded),
                    "lap", String.valueOf(r.lap),
                    "laps", String.valueOf(laps),
                    "time", Msg.timeExact(elapsed));
            return;
        }

        // Completed all laps -> Finish!
        finish(p, r, elapsed, laps);
    }

    private void finish(Player p, Run r, long ms, int laps) {
        r.finished = true;
        r.endMs = r.startMs + ms;

        long old = bestTime(p.getUniqueId());
        boolean pb = recordBest(p, ms);
        stats().addWin(p, id());

        // Candy Canes payouts: Finish bonus + PB bonus!
        int awarded = 0;
        int finishCandy = Rewards.skateFinishCandyCanes();
        if (finishCandy > 0) {
            awarded += Rewards.giveDailyCandyCanes(p, id(), "finish", finishCandy, "Ice Skating Finish");
        }
        if (pb) {
            int pbCandy = Rewards.skatePbCandyCanes();
            if (pbCandy > 0) {
                awarded += Rewards.giveDailyCandyCanes(p, id(), "pb", pbCandy, "Ice Skating New Personal Best");
            }
        }
        Rewards.give(id(), Rewards.COMPLETE, p);

        updateBar(r, laps);
        celebrateSolo(p);

        String time = Msg.timeExact(ms);
        Msg.actionBar(p, "skate.action-finished", "time", time);
        log().info("Ice Skating: " + p.getName() + " finished " + laps + " laps in " + time + (pb ? " (PB)" : ""));
        Msg.title(p,
                awarded > 0 ? "skate.win-canes-title" : "skate.win-title",
                pb ? "skate.win-best-subtitle" : "skate.win-subtitle", 5, 70, 20,
                "canes", Msg.comma(awarded), "time", time);
        Msg.send(p, "skate.finished", "laps", String.valueOf(laps), "time", time);
        if (pb && old >= 0) {
            Msg.send(p, "skate.new-best", "old", Msg.timeExact(old));
        } else if (pb) {
            Msg.send(p, "skate.first-best");
        } else {
            Msg.send(p, "skate.your-best", "best", Msg.timeExact(old));
        }

        int delay = finishDelay();
        Msg.send(p, "skate.going-home", "seconds", String.valueOf(delay / 20));
        UUID u = p.getUniqueId();
        r.pending = later(delay, () -> {
            Player q = Bukkit.getPlayer(u);
            if (q == null || runs.get(u) != r || !isPlaying(q)) return;
            r.pending = null;
            plugin.games().leave(q, LeaveReason.FINISHED);
        });
    }

    private void celebrateSolo(Player p) {
        Sfx.win(p);
        Location base = p.getLocation();
        UUID u = p.getUniqueId();
        for (int i = 0; i < 8; i++) {
            Location at = base.clone().add((random.nextDouble() - 0.5) * 10, 2 + random.nextDouble() * 3,
                    (random.nextDouble() - 0.5) * 10);
            later(i * 6L, () -> {
                Firework fw = Fx.firework(at, Fx.randomEffect(random), 1);
                if (fw == null) return;
                for (Player o : players()) {
                    if (!o.getUniqueId().equals(u)) o.hideEntity(plugin, fw);
                }
            });
        }
    }

    private void updateBar(Run r, int laps) {
        if (r.startMs < 0) {
            r.bar.set(Msg.component("skate.bar-ready", "laps", String.valueOf(laps)), 0f);
            return;
        }
        long ms = (r.endMs >= 0 ? r.endMs : System.currentTimeMillis()) - r.startMs;
        if (r.finished) {
            r.bar.set(Msg.component("skate.bar-finished", "time", Msg.timeExact(ms)), 1f);
            return;
        }
        int totalSteps = laps * IceSkateMap.CHECKPOINTS;
        int doneSteps = (r.lap - 1) * IceSkateMap.CHECKPOINTS + r.lastCp;
        float prog = Math.max(0f, Math.min(1f, doneSteps / (float) Math.max(1, totalSteps)));
        r.bar.set(Msg.component("skate.bar-running",
                "lap", String.valueOf(r.lap),
                "laps", String.valueOf(laps),
                "cp", String.valueOf(r.lastCp),
                "total", String.valueOf(IceSkateMap.CHECKPOINTS - 1),
                "time", Msg.timeExact(ms)), prog);
    }

    private static String cpName(Checkpoint cp) {
        String k = "skate.checkpoints." + cp.nameKey();
        return Msg.has(k) ? Msg.raw(k) : cp.nameKey();
    }

    @Override
    protected List<Component> statusLines(Player viewer) {
        if (isBuilding()) return List.of(Msg.item("menu.status-building"));
        if (!isReady()) return List.of(Msg.item("menu.status-closed"));
        return List.of(Msg.item("menu.status-playing", "count", String.valueOf(playerCount())));
    }

    @Override
    public SidebarInfo sidebarInfo(Player p) {
        Run r = runs.get(p.getUniqueId());
        int laps = totalLaps();
        long best = bestTime(p.getUniqueId());
        String bestStr = best < 0 ? "None yet" : Msg.timeExact(best);
        if (r == null) return new SidebarInfo("Ready", "Speed", "&#FF94280.0 b/s", "Best", bestStr, "Ready");
        String status = r.finished ? "Finished" : (r.startMs < 0 ? "Ready" : "Lap " + r.lap + "/" + laps);
        String speed = "&#FF9428" + String.format(java.util.Locale.ROOT, "%.1f b/s", r.speedBps);
        String timeStr = r.startMs < 0 ? "Ready"
                : Msg.time((r.endMs >= 0 ? r.endMs : System.currentTimeMillis()) - r.startMs);
        return new SidebarInfo(status, "Speed", speed, "Best", bestStr, timeStr);
    }

    private int maxRunCanes() {
        int laps = totalLaps();
        return Math.max(0, laps - 1) * Rewards.skateLapCandyCanes()
                + Rewards.skateFinishCandyCanes()
                + Rewards.skatePbCandyCanes();
    }

    @Override
    public MenuRowInfo menuRowInfo(Player viewer) {
        String payout = Rewards.candyCanesEnabled() ? MenuRowInfo.formatPayout(maxRunCanes()) : "";
        String left = "SOLO · " + totalLaps() + " LAPS";
        if (isBuilding()) return new MenuRowInfo(payout, left, "gold", "BUILDING");
        if (!isReady()) return new MenuRowInfo(payout, left, "red", "CLOSED");
        int n = playerCount();
        return new MenuRowInfo(payout, left, n > 0 ? "green" : "grey", n + " PLAYING");
    }

    @Override
    protected String[] menuArgs() {
        return new String[]{
                "laps", String.valueOf(totalLaps()),
                "max_canes", Msg.comma(maxRunCanes())
        };
    }
}
