package net.petsmc.xmas.core;

import net.petsmc.xmas.XmasGames;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Holds the registered game modes (loaded by reflection from {@link GameRegistry}), which game
 * each player is in (one at a time), the admins visiting a map, and routes quit / death /
 * world change / the Leave item to {@link GameMode#leave}.
 */
public final class GameManager implements Listener {

    private final XmasGames plugin;
    private final Map<String, GameMode> modes = new LinkedHashMap<>();
    private final Map<UUID, GameMode> playing = new HashMap<>();
    private final Map<UUID, GameMode> worlds = new HashMap<>();
    private final Set<UUID> visitors = new HashSet<>();
    private final Set<String> enabled = new HashSet<>();

    public GameManager(XmasGames plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- lifecycle

    /** Instantiates every class in {@link GameRegistry}; a missing class is a warning and is skipped. */
    public void loadRegistry() {
        for (String cn : GameRegistry.CLASSES) {
            try {
                Class<?> c = Class.forName(cn, true, plugin.getClass().getClassLoader());
                if (!GameMode.class.isAssignableFrom(c)) {
                    plugin.getLogger().warning(cn + " does not implement GameMode, skipped");
                    continue;
                }
                GameMode m = (GameMode) c.getDeclaredConstructor().newInstance();
                if (modes.containsKey(m.id())) {
                    plugin.getLogger().warning("Duplicate game id " + m.id() + " from " + cn + ", skipped");
                    continue;
                }
                modes.put(m.id(), m);
            } catch (ClassNotFoundException e) {
                plugin.getLogger().warning("Game class " + cn + " not found, skipped");
            } catch (Throwable t) {
                plugin.getLogger().severe("Could not create game " + cn + ": " + t);
            }
        }
        plugin.getLogger().info("Games registered: " + String.join(", ", modes.keySet()));
    }

    /** Enables every registered game (one failing game does not stop the others). */
    public void enableAll() {
        for (GameMode m : modes.values()) {
            if (!plugin.getConfig().getBoolean("games." + m.id(), true)) {
                plugin.getLogger().info(m.id() + " is switched off in config (games." + m.id() + ": false), not loaded");
                continue;
            }
            try {
                m.enable(plugin);
                enabled.add(m.id());
            } catch (Throwable t) {
                plugin.getLogger().severe("Game " + m.id() + " failed to enable: " + t);
                t.printStackTrace();
            }
        }
    }

    /** Disables every game; anyone still stashed afterwards is restored directly. */
    public void disableAll() {
        for (UUID u : new ArrayList<>(visitors)) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) endVisit(p, true);
        }
        visitors.clear();
        for (GameMode m : modes.values()) {
            if (!enabled.contains(m.id())) continue;
            try {
                m.disable();
            } catch (Throwable t) {
                plugin.getLogger().severe("Game " + m.id() + " failed to disable: " + t);
            }
        }
        enabled.clear();
        for (UUID u : new ArrayList<>(playing.keySet())) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) plugin.stash().restore(p, true);
        }
        playing.clear();
    }

    /** Calls reload() on every game. */
    public void reloadAll() {
        for (GameMode m : modes.values()) {
            if (!enabled.contains(m.id())) continue;
            try {
                m.reload();
            } catch (Throwable t) {
                plugin.getLogger().warning("Game " + m.id() + " reload failed: " + t);
            }
        }
    }

    // ---------------------------------------------------------------- queries

    /** Registered modes in menu order. */
    public Collection<GameMode> modes() {
        return Collections.unmodifiableCollection(modes.values());
    }

    /** A mode by id, or null. */
    public GameMode mode(String id) {
        return id == null ? null : modes.get(id.toLowerCase(java.util.Locale.ROOT));
    }

    /** True when the mode enabled without errors. */
    public boolean isEnabled(GameMode m) {
        return enabled.contains(m.id());
    }

    /** The game a player is in, or null. */
    public GameMode modeOf(Player p) {
        return playing.get(p.getUniqueId());
    }

    public boolean isInGame(Player p) {
        return playing.containsKey(p.getUniqueId());
    }

    public boolean isVisiting(Player p) {
        return visitors.contains(p.getUniqueId());
    }

    /** Called by a game when it owns a world (BaseGame does this). */
    public void claimWorld(World w, GameMode owner) {
        worlds.put(w.getUID(), owner);
    }

    /** The game that owns a world, or null. */
    public GameMode ownerOf(World w) {
        return w == null ? null : worlds.get(w.getUID());
    }

    /** True for any world claimed by a game or named in config "worlds". */
    public boolean isXmasWorld(World w) {
        if (w == null) return false;
        return worlds.containsKey(w.getUID()) || configuredWorlds.contains(w.getName());
    }

    private final Set<String> configuredWorlds = new HashSet<>();

    /** Re-reads the world names in config "worlds" (called on enable and reload). */
    public void refreshWorldNames() {
        configuredWorlds.clear();
        var sec = plugin.getConfig().getConfigurationSection("worlds");
        if (sec != null) for (String k : sec.getKeys(false)) {
            String n = sec.getString(k);
            if (n != null && !n.isBlank()) configuredWorlds.add(n);
        }
    }

    // ---------------------------------------------------------------- join / leave

    /** Joins a game by id; sends the reason when refused. */
    public boolean join(Player p, String id) {
        GameMode m = mode(id);
        if (m == null || !enabled.contains(m.id())) {
            Msg.send(p, "general.unknown-game", "game", Msg.escape(id));
            return false;
        }
        GameMode cur = playing.get(p.getUniqueId());
        if (cur != null && cur != m && m.isReady() && cur instanceof ArenaGame a
                && (a.isInLobby(p) || a.isSpectator(p))) {
            // waiting in an arena lobby or watching after being knocked out: switching just leaves it
            leave(p, LeaveReason.COMMAND);
            cur = playing.get(p.getUniqueId());
        }
        if (cur != null && m.isReady() && cur.hasFinished(p)) {
            // their solo run is over and they are only waiting for the trip home (a "play again"
            // link clicked during the finish delay): go home now, as the delay would, then join
            leave(p, LeaveReason.FINISHED);
            Rewards.payOwed(p); // the owed reward now, before the new join stashes their things again
            cur = playing.get(p.getUniqueId());
        }
        if (cur != null) {
            Msg.send(p, "general.already-in-game", "game", gameName(cur.id()));
            Sfx.error(p);
            return false;
        }
        if (visitors.contains(p.getUniqueId())) endVisit(p, true);
        if (plugin.stash().has(p)) {
            // a restore is pending (should not happen while online): do it now, then join
            plugin.stash().restore(p, false);
        }
        if (p.isDead()) return false;
        boolean ok;
        try {
            ok = m.join(p);
        } catch (Throwable t) {
            plugin.getLogger().severe("Join failed in " + m.id() + " for " + p.getName() + ": " + t);
            t.printStackTrace();
            ok = false;
            if (plugin.stash().has(p)) plugin.stash().restore(p, true);
        }
        if (ok) playing.put(p.getUniqueId(), m);
        return ok;
    }

    /** Leaves whatever game (or visit) the player is in. False if they were in none. */
    public boolean leave(Player p, LeaveReason reason) {
        GameMode m = playing.get(p.getUniqueId());
        if (m == null) {
            if (visitors.contains(p.getUniqueId())) {
                endVisit(p, reason.teleportBack());
                return true;
            }
            return false;
        }
        try {
            m.leave(p, reason);
        } catch (Throwable t) {
            plugin.getLogger().severe("Leave failed in " + m.id() + " for " + p.getName() + ": " + t);
            t.printStackTrace();
        }
        playing.remove(p.getUniqueId());
        // safety net: a game that forgot to restore
        if (plugin.stash().has(p)) {
            if (reason == LeaveReason.QUIT) plugin.stash().restoreOnQuit(p);
            else plugin.stash().restore(p, reason.teleportBack());
        }
        if (reason == LeaveReason.COMMAND || reason == LeaveReason.ITEM) {
            Msg.send(p, "general.left", "game", gameName(m.id()));
        }
        return true;
    }

    /** Games call this when they remove a player themselves (BaseGame does). */
    public void unbind(Player p) {
        playing.remove(p.getUniqueId());
    }

    /** Games may call this if they add a player outside {@link #join} (rare). */
    public void bind(Player p, GameMode m) {
        playing.put(p.getUniqueId(), m);
    }

    /** Admin spectator visit: stash saved, spectator mode, teleport to the viewpoint. */
    public boolean visit(Player p, GameMode m) {
        if (isInGame(p)) {
            Msg.send(p, "general.already-in-game", "game", gameName(playing.get(p.getUniqueId()).id()));
            return false;
        }
        Location l = m.visitLocation();
        if (l == null || l.getWorld() == null) {
            Msg.send(p, "command.visit-none", "game", gameName(m.id()));
            return false;
        }
        if (!visitors.contains(p.getUniqueId())) {
            if (!plugin.stash().save(p)) {
                Msg.send(p, "general.stash-failed");
                return false;
            }
            visitors.add(p.getUniqueId());
        }
        p.setGameMode(org.bukkit.GameMode.SPECTATOR);
        p.teleport(l);
        Msg.send(p, "command.visit-ok", "game", gameName(m.id()));
        return true;
    }

    /** Ends an admin visit and restores them. */
    public void endVisit(Player p, boolean teleport) {
        if (!visitors.remove(p.getUniqueId())) return;
        plugin.stash().restore(p, teleport);
    }

    /** Display name of a game from messages (menu.games.&lt;id&gt;.name). */
    public static String gameName(String id) {
        String k = "menu.games." + id + ".name";
        return Msg.has(k) ? Msg.raw(k) : Msg.titleCase(id);
    }

    // ---------------------------------------------------------------- events

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (playing.containsKey(p.getUniqueId())) {
            leave(p, LeaveReason.QUIT);
        } else if (visitors.remove(p.getUniqueId())) {
            plugin.stash().restoreOnQuit(p);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || isInGame(p) || isVisiting(p)) return;
            plugin.stash().handleJoin(p);
        }, 1L);
        // rewards owed from a game they quit (or a server stop) at the end, once their things are back
        Bukkit.getScheduler().runTaskLater(plugin, () -> Rewards.payOwed(p), 40L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChangedWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        GameMode m = playing.get(p.getUniqueId());
        if (m != null) {
            World gw = m.world();
            if (gw != null && !p.getWorld().equals(gw)) leave(p, LeaveReason.WORLD_CHANGE);
            return;
        }
        if (visitors.contains(p.getUniqueId()) && !isXmasWorld(p.getWorld())) endVisit(p, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (!playing.containsKey(p.getUniqueId())) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.deathMessage(null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (!playing.containsKey(p.getUniqueId())) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && playing.containsKey(p.getUniqueId())) leave(p, LeaveReason.DEATH);
        }, 1L);
    }

    // ---- Leave item: right-click or click in the inventory leaves; can't be dropped or moved

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLeaveItemUse(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL) return;
        ItemStack it = e.getItem();
        if (!Items.isLeaveItem(it)) return;
        e.setCancelled(true);
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
        if (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            leaveSoon(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLeaveItemClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        boolean hit = Items.isLeaveItem(e.getCurrentItem()) || Items.isLeaveItem(e.getCursor());
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            hit |= Items.isLeaveItem(p.getInventory().getItem(e.getHotbarButton()));
        }
        if (e.getClick() == ClickType.SWAP_OFFHAND) hit |= Items.isLeaveItem(p.getInventory().getItemInOffHand());
        if (!hit) return;
        e.setCancelled(true);
        if (Items.isLeaveItem(e.getCurrentItem())) leaveSoon(p);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLeaveItemDrag(InventoryDragEvent e) {
        if (Items.isLeaveItem(e.getOldCursor())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLeaveItemDrop(PlayerDropItemEvent e) {
        if (Items.isLeaveItem(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLeaveItemSwap(PlayerSwapHandItemsEvent e) {
        if (Items.isLeaveItem(e.getMainHandItem()) || Items.isLeaveItem(e.getOffHandItem())) e.setCancelled(true);
    }

    private final Set<UUID> leaving = new HashSet<>();

    private void leaveSoon(Player p) {
        if (!leaving.add(p.getUniqueId())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            leaving.remove(p.getUniqueId());
            if (!p.isOnline()) return;
            p.closeInventory();
            if (isInGame(p)) {
                leave(p, LeaveReason.ITEM);
            } else {
                // stray Leave item outside a game: just remove it
                for (int i = 0; i < p.getInventory().getSize(); i++) {
                    if (Items.isLeaveItem(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
                }
            }
        });
    }

    /** Online players currently in any game. */
    public List<Player> allPlayers() {
        List<Player> out = new ArrayList<>();
        for (UUID u : playing.keySet()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) out.add(p);
        }
        return out;
    }
}
