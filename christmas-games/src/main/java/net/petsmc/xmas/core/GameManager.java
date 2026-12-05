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
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.util.Vector;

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
    /** Players currently preloading destination chunks for a glitch-free cross-world exit. */
    private final Set<UUID> pendingExits = new HashSet<>();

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
        pendingExits.clear();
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
            if (p != null) {
                markOff(p);
                plugin.stash().restore(p, true);
            }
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

    /** True while {@code p} is preloading destination chunks prior to leaving a game world. */
    public boolean isLeaving(Player p) {
        return p != null && pendingExits.contains(p.getUniqueId());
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
    private final Set<String> joinWorlds = new HashSet<>();
    private final List<String> busyMarks = new ArrayList<>();
    private final List<String> quietMarks = new ArrayList<>();
    private String mark = "";

    /**
     * Re-reads the world names in config "worlds" and the join rules ({@code join.worlds},
     * {@code join.busy-marks}, {@code join.quiet-marks}, {@code join.mark}); called on enable and reload.
     */
    public void refreshWorldNames() {
        configuredWorlds.clear();
        var sec = plugin.getConfig().getConfigurationSection("worlds");
        if (sec != null) for (String k : sec.getKeys(false)) {
            String n = sec.getString(k);
            if (n != null && !n.isBlank()) configuredWorlds.add(n);
        }
        joinWorlds.clear();
        for (String w : plugin.getConfig().getStringList("join.worlds")) if (w != null && !w.isBlank()) joinWorlds.add(w.trim());
        busyMarks.clear();
        for (String m : plugin.getConfig().getStringList("join.busy-marks")) if (m != null && !m.isBlank()) busyMarks.add(m.trim());
        quietMarks.clear();
        for (String m : plugin.getConfig().getStringList("join.quiet-marks")) if (m != null && !m.isBlank()) quietMarks.add(m.trim());
        String newMark = plugin.getConfig().getString("join.mark", "xmasgames.game");
        newMark = newMark == null ? "" : newMark.trim();
        if (!newMark.equals(mark)) {
            List<Player> marked = new ArrayList<>(allPlayers());
            for (UUID u : visitors) {
                Player p = Bukkit.getPlayer(u);
                if (p != null) marked.add(p);
            }
            for (Player p : marked) markOff(p);
            mark = newMark;
            for (Player p : marked) markOn(p);
        }
    }

    /**
     * Why this player can't join a game from where they are now (a messages key), or null. Checked before
     * anything is saved: never while another plugin's game holds them (Bukkit metadata in
     * {@code join.busy-marks}: a parkour run, another plugin's minigame, the Pit), and only from a world in
     * {@code join.worlds} (empty = any; {@code xmas.admin} joins from anywhere).
     */
    public String joinRefusal(Player p) {
        if (heldByOther(p)) return "general.busy";
        if (!joinWorlds.isEmpty() && !joinWorlds.contains(p.getWorld().getName())
                && !p.hasPermission(XmasCommand.PERM_ADMIN)) return "general.wrong-world";
        return null;
    }

    /**
     * True while another plugin's game holds this player ({@code join.busy-marks}, for everyone, admins too). Their
     * stash is not given back then: that plugin's own give back would overwrite it, or its round clear wipe it.
     */
    public boolean heldByOther(Player p) {
        for (String m : busyMarks) if (p.hasMetadata(m)) return true;
        return false;
    }

    /**
     * True while another plugin's line owns this player's action bar ({@code join.quiet-marks}, e.g. a spawn event's
     * mini-game): our own action-bar lines outside a game (the Santa's Sneak queue) are not sent over it. Never
     * refuses a join.
     */
    public boolean barTaken(Player p) {
        for (String m : quietMarks) if (p.hasMetadata(m)) return true;
        return false;
    }

    /**
     * Puts {@code join.mark} on a player in a game or on a visit, so other plugins can see they are busy.
     * Bukkit metadata is deprecated in Paper 26.2, but it is how the PetsMC plugins read each other's marks.
     */
    @SuppressWarnings("deprecation")
    private void markOn(Player p) {
        if (!mark.isEmpty()) p.setMetadata(mark, new FixedMetadataValue(plugin, true));
    }

    private void markOff(Player p) {
        if (!mark.isEmpty()) p.removeMetadata(mark, plugin);
    }

    // ---------------------------------------------------------------- join / leave

    /** Joins a game by id; sends the reason when refused. */
    public boolean join(Player p, String id) {
        if (pendingExits.contains(p.getUniqueId())) return false;
        GameMode m = mode(id);
        if (m == null || !enabled.contains(m.id())) {
            Msg.send(p, "general.unknown-game", "game", Msg.escape(id));
            return false;
        }
        GameMode cur = playing.get(p.getUniqueId());
        Location switchBack = null;
        boolean switching = false;
        if (cur != null && cur != m && m.isReady() && cur instanceof ArenaGame a
                && (a.isInLobby(p) || a.isSpectator(p))) {
            // Switch directly between games without bouncing through the player's pre-game location.
            switchBack = plugin.stash().savedReturnLocation(p);
            switching = true;
            leave(p, LeaveReason.SWITCH);
            cur = playing.get(p.getUniqueId());
        }
        if (cur != null && m.isReady() && cur.hasFinished(p)) {
            // Solo run finished ("play again" during the finish delay): switch directly without bouncing home.
            switchBack = plugin.stash().savedReturnLocation(p);
            switching = true;
            leave(p, LeaveReason.SWITCH);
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
        if (plugin.stash().has(p)) {
            // their things from an earlier game still wait to come back (another plugin's game holds them, or its own
            // give back after a restart goes first): nothing new is saved or cleared over them
            Msg.send(p, "general.busy", "game", gameName(m.id()));
            Sfx.error(p);
            if (switching) PlayerStash.moveTo(p, switchBack != null ? switchBack : PlayerStash.fallback());
            return false;
        }
        if (p.isDead()) {
            if (switching) PlayerStash.moveTo(p, switchBack != null ? switchBack : PlayerStash.fallback());
            return false;
        }
        String refused = switching ? (heldByOther(p) ? "general.busy" : null) : joinRefusal(p);
        if (refused != null) {
            // another game mode holds them (its own stash would come back inside ours), or a world they
            // can't be taken from: nothing is saved or cleared
            Msg.send(p, refused, "game", gameName(m.id()));
            Sfx.error(p);
            if (switching) PlayerStash.moveTo(p, switchBack != null ? switchBack : PlayerStash.fallback());
            return false;
        }
        if (switching) plugin.stash().setReturnOverride(p, switchBack);
        boolean ok;
        try {
            ok = m.join(p);
        } catch (Throwable t) {
            plugin.getLogger().severe("Join failed in " + m.id() + " for " + p.getName() + ": " + t);
            t.printStackTrace();
            ok = false;
            if (plugin.stash().has(p)) plugin.stash().restore(p, true);
        } finally {
            plugin.stash().clearReturnOverride(p);
        }
        if (ok) {
            playing.put(p.getUniqueId(), m);
            markOn(p);
        } else if (switching && isXmasWorld(p.getWorld())) {
            // New game refused after leaving the previous one in place: send them cleanly home.
            PlayerStash.moveTo(p, switchBack != null ? switchBack : PlayerStash.fallback());
        }
        return ok;
    }

    /** Leaves whatever game (or visit) the player is in. False if they were in none. */
    public boolean leave(Player p, LeaveReason reason) {
        UUID u = p.getUniqueId();
        GameMode m = playing.get(u);
        if (m == null) {
            pendingExits.remove(u);
            if (visitors.contains(u)) {
                endVisit(p, reason.teleportBack());
                return true;
            }
            return false;
        }
        if (pendingExits.contains(u)) {
            if (reason == LeaveReason.QUIT || reason == LeaveReason.DISABLE || reason == LeaveReason.WORLD_CHANGE) {
                pendingExits.remove(u);
                finishLeave(p, m, reason);
                return true;
            }
            return true; // exit chunk preload already in flight
        }
        // Preload destination 3x3 chunks asynchronously before cross-world teleport so the client never
        // flashes unloaded void/stale view on exit (matching PetsLevels & AxohSkyblock).
        if (reason.teleportBack() && plugin.isEnabled() && p.isOnline()
                && reason != LeaveReason.DISABLE && reason != LeaveReason.QUIT) {
            m.hideBar(p);
            Location target = plugin.stash().resolveReturnLocation(p);
            if (!PlayerStash.chunksLoaded(target)) {
                pendingExits.add(u);
                p.setVelocity(new Vector());
                p.setFallDistance(0f);
                PlayerStash.preloadChunks(target).whenComplete((ignored, err) -> {
                    if (!plugin.isEnabled()) return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!pendingExits.remove(u)) return; // already completed on quit/world-change/disable
                        Player q = Bukkit.getPlayer(u);
                        if (q == null || !q.isOnline()) return;
                        GameMode cur = playing.get(u);
                        if (cur != null) finishLeave(q, cur, reason);
                    });
                });
                return true;
            }
        }
        finishLeave(p, m, reason);
        return true;
    }

    private void finishLeave(Player p, GameMode m, LeaveReason reason) {
        UUID u = p.getUniqueId();
        pendingExits.remove(u);
        m.hideBar(p);
        try {
            m.leave(p, reason);
        } catch (Throwable t) {
            plugin.getLogger().severe("Leave failed in " + m.id() + " for " + p.getName() + ": " + t);
            t.printStackTrace();
        }
        playing.remove(u);
        markOff(p);
        // safety net: a game that forgot to restore
        if (plugin.stash().has(p)) {
            if (reason == LeaveReason.QUIT) plugin.stash().restoreOnQuit(p);
            else plugin.stash().restore(p, reason.teleportBack());
        }
        if (reason == LeaveReason.COMMAND || reason == LeaveReason.ITEM) {
            Msg.send(p, "general.left", "game", gameName(m.id()));
        }
    }

    /** Games call this when they remove a player themselves (BaseGame does). */
    public void unbind(Player p) {
        playing.remove(p.getUniqueId());
        if (!visitors.contains(p.getUniqueId())) markOff(p);
    }

    /** Games may call this if they add a player outside {@link #join} (rare). */
    public void bind(Player p, GameMode m) {
        playing.put(p.getUniqueId(), m);
        markOn(p);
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
            if (!plugin.stash().save(p, true)) {
                Msg.send(p, "general.stash-failed");
                return false;
            }
            visitors.add(p.getUniqueId());
            markOn(p);
        }
        p.setGameMode(org.bukkit.GameMode.SPECTATOR);
        PlayerStash.moveTo(p, l);
        Msg.send(p, "command.visit-ok", "game", gameName(m.id()));
        return true;
    }

    /** Ends an admin visit and restores them. */
    public void endVisit(Player p, boolean teleport) {
        if (!visitors.remove(p.getUniqueId())) return;
        markOff(p);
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
            markOff(p);
            plugin.stash().restoreOnQuit(p);
        }
        markOff(p); // Bukkit keeps player metadata across a rejoin: never leave ours behind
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLeaveTeleport(PlayerTeleportEvent e) {
        Location to = e.getTo();
        if (to == null || to.getWorld() == null) return;
        World from = e.getFrom().getWorld();
        if (from == null || from.equals(to.getWorld())) return;
        Player p = e.getPlayer();
        GameMode m = playing.get(p.getUniqueId());
        if (m != null && from.equals(m.world())) {
            // Hide boss bar BEFORE the cross-world move completes so Bedrock/Geyser clients never keep a ghost bar (PetsLevels T-1528).
            m.hideBar(p);
        }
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
        GameMode m = playing.get(p.getUniqueId());
        if (m == null) return;
        m.hideBar(p);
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
    public void onLeaveItemEntityUse(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (!Items.isLeaveItem(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        leaveSoon(p);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLeaveItemEntityAtUse(PlayerInteractAtEntityEvent e) {
        Player p = e.getPlayer();
        if (!Items.isLeaveItem(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        leaveSoon(p);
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
