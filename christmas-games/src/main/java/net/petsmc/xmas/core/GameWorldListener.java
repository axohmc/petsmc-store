package net.petsmc.xmas.core;

import net.petsmc.xmas.XmasGames;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.MoistureChangeEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.world.PortalCreateEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Protections for every xmas world. All cancels run at {@link EventPriority#LOW}, so a game's own
 * handler at NORMAL or higher sees the cancelled event and may un-cancel it; the cleaner way is
 * the policy hooks on {@link GameMode} ({@code damagePolicy()}, {@code buildPolicy()},
 * {@code allowDrop}, {@code allowPickup}, {@code allowInteract}).
 * <ul>
 * <li>No hunger; no damage to players or entities unless the game's DamagePolicy allows it.
 *     Plugin fireworks never hurt anyone, anywhere.</li>
 * <li>No explosions, TNT priming, fire, leaf decay, physics, fading/melting, forming, flowing,
 *     growing; no natural creature spawns (plugin spawns are fine); no portals or beds.</li>
 * <li>No breaking/placing/buckets/item frames/armour stands unless bypass or the BuildPolicy allows.</li>
 * <li>No block use (doors, chests, buttons...) unless bypass or allowInteract; item use is untouched.</li>
 * <li>No drops/pickups unless the game allows them.</li>
 * </ul>
 */
public final class GameWorldListener implements Listener {

    private final XmasGames plugin;
    private final Set<UUID> bypass = new HashSet<>();

    public GameWorldListener(XmasGames plugin) {
        this.plugin = plugin;
    }

    /** Toggles builder bypass for an admin; returns the new state. */
    public boolean toggleBypass(Player p) {
        if (!bypass.remove(p.getUniqueId())) {
            bypass.add(p.getUniqueId());
            return true;
        }
        return false;
    }

    /** True when this player ignores the build/interact protections. */
    public boolean isBypass(Player p) {
        return bypass.contains(p.getUniqueId());
    }

    private boolean xmas(World w) {
        return plugin.games().isXmasWorld(w);
    }

    private GameMode owner(World w) {
        return plugin.games().ownerOf(w);
    }

    // ---------------------------------------------------------------- players: hunger, damage

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (!xmas(e.getEntity().getWorld())) return;
        if (e.getFoodLevel() < e.getEntity().getFoodLevel()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onFireworkDamage(EntityDamageByEntityEvent e) {
        if (Fx.isSafe(e.getDamager())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        Entity victim = e.getEntity();
        World w = victim.getWorld();
        if (!xmas(w)) return;
        if (e instanceof EntityDamageByEntityEvent ed && Fx.isSafe(ed.getDamager())) {
            e.setCancelled(true);
            return;
        }
        GameMode g = owner(w);
        boolean allowed = false;
        if (g != null) {
            try {
                allowed = g.damagePolicy().allow(victim, e);
            } catch (Throwable t) {
                plugin.getLogger().warning("damagePolicy of " + g.id() + " threw: " + t);
            }
        }
        if (allowed) return;
        e.setCancelled(true);
        // people who are not in a game (admins) and fall into the void go back to spawn
        if (victim instanceof Player p && e.getCause() == EntityDamageEvent.DamageCause.VOID
                && !plugin.games().isInGame(p)) {
            p.teleport(w.getSpawnLocation());
        }
    }

    // ---------------------------------------------------------------- world: explosions, fire, physics

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (!xmas(e.getLocation().getWorld())) return;
        e.blockList().clear();
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!xmas(e.getBlock().getWorld())) return;
        e.blockList().clear();
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPrime(ExplosionPrimeEvent e) {
        if (xmas(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onTntPrime(TNTPrimeEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onIgnite(BlockIgniteEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBurn(BlockBurnEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSpread(BlockSpreadEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDecay(LeavesDecayEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPhysics(BlockPhysicsEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onFade(BlockFadeEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onForm(BlockFormEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onFlow(BlockFromToEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onGrow(BlockGrowEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onFertilize(BlockFertilizeEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onMoisture(MoistureChangeEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onWeather(WeatherChangeEvent e) {
        World w = e.getWorld();
        if (!xmas(w)) return;
        if (WorldUtil.isSnowing(w) != e.toWeatherState()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onThunder(ThunderChangeEvent e) {
        if (xmas(e.getWorld()) && e.toThunderState()) e.setCancelled(true);
    }

    // ---------------------------------------------------------------- spawns, portals, beds

    @EventHandler(priority = EventPriority.LOW)
    public void onSpawn(CreatureSpawnEvent e) {
        if (!xmas(e.getLocation().getWorld())) return;
        switch (e.getSpawnReason()) {
            case CUSTOM, COMMAND, DEFAULT, SPAWNER_EGG -> {
            }
            default -> e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityDeath(EntityDeathEvent e) {
        if (!xmas(e.getEntity().getWorld()) || e instanceof org.bukkit.event.entity.PlayerDeathEvent) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPortal(PlayerPortalEvent e) {
        if (xmas(e.getFrom().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityPortal(EntityPortalEvent e) {
        if (xmas(e.getFrom().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPortalCreate(PortalCreateEvent e) {
        if (xmas(e.getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBed(PlayerBedEnterEvent e) {
        if (xmas(e.getBed().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        World from = e.getFrom().getWorld();
        if (!xmas(from) || isBypass(e.getPlayer())) return;
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        if (c == PlayerTeleportEvent.TeleportCause.ENDER_PEARL || c == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT) {
            e.setCancelled(true);
        } else if (c == PlayerTeleportEvent.TeleportCause.SPECTATE && plugin.games().isInGame(e.getPlayer())
                && e.getTo() != null && e.getTo().getWorld() != from) {
            e.setCancelled(true); // game spectators can't hop to other worlds
        }
    }

    // ---------------------------------------------------------------- building

    @EventHandler(priority = EventPriority.LOW)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!xmas(b.getWorld())) return;
        Player p = e.getPlayer();
        e.setDropItems(false);
        e.setExpToDrop(0);
        if (isBypass(p)) return;
        GameMode g = owner(b.getWorld());
        boolean ok = false;
        if (g != null) {
            try {
                ok = g.buildPolicy().canBreak(p, b);
            } catch (Throwable t) {
                plugin.getLogger().warning("buildPolicy of " + g.id() + " threw: " + t);
            }
        }
        if (!ok) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlace(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (!xmas(b.getWorld())) return;
        Player p = e.getPlayer();
        if (isBypass(p)) return;
        GameMode g = owner(b.getWorld());
        boolean ok = false;
        if (g != null) {
            try {
                ok = g.buildPolicy().canPlace(p, b);
            } catch (Throwable t) {
                plugin.getLogger().warning("buildPolicy of " + g.id() + " threw: " + t);
            }
        }
        if (!ok) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBlockDrop(BlockDropItemEvent e) {
        if (xmas(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (xmas(e.getBlock().getWorld()) && !isBypass(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (xmas(e.getBlock().getWorld()) && !isBypass(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onHangingBreak(HangingBreakEvent e) {
        if (!xmas(e.getEntity().getWorld())) return;
        if (e instanceof HangingBreakByEntityEvent he && he.getRemover() instanceof Player p && isBypass(p)) return;
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (!xmas(t.getWorld()) || isBypass(e.getPlayer())) return;
        if (t instanceof Hanging || t instanceof ArmorStand) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (xmas(e.getRightClicked().getWorld()) && !isBypass(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || !xmas(b.getWorld()) || isBypass(e.getPlayer())) return;
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.PHYSICAL) return;
        GameMode g = owner(b.getWorld());
        boolean ok = false;
        if (g != null) {
            try {
                ok = g.allowInteract(e.getPlayer(), b);
            } catch (Throwable t) {
                plugin.getLogger().warning("allowInteract of " + g.id() + " threw: " + t);
            }
        }
        if (ok) return;
        if (e.getAction() == Action.PHYSICAL) e.setCancelled(true);
        else e.setUseInteractedBlock(Event.Result.DENY);
    }

    // ---------------------------------------------------------------- items

    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (!xmas(p.getWorld())) return;
        GameMode g = owner(p.getWorld());
        boolean ok = g != null && g.allowDrop(p, e.getItemDrop().getItemStack());
        if (!ok && !(isBypass(p) && !plugin.games().isInGame(p))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPickup(EntityPickupItemEvent e) {
        if (!xmas(e.getEntity().getWorld())) return;
        if (!(e.getEntity() instanceof Player p)) {
            e.setCancelled(true);
            return;
        }
        GameMode g = owner(p.getWorld());
        boolean ok = g != null && g.allowPickup(p, e.getItem());
        if (!ok && !(isBypass(p) && !plugin.games().isInGame(p))) e.setCancelled(true);
    }
}
