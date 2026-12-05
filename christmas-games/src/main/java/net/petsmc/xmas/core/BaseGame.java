package net.petsmc.xmas.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.petsmc.xmas.XmasGames;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.BuildQueue;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Base class for every game. It does the plumbing so a game only writes its map and rules:
 * <ul>
 *   <li>creates/loads the void world {@code worlds.<id>} from config (SNOWY_PLAINS, time and
 *       snowfall from {@link #worldTime()} / {@link #snowing()}), claims it for the protections;</li>
 *   <li>registers the game itself as a Listener (just add {@code @EventHandler} methods);</li>
 *   <li>map versions: builds {@link #blueprint()} (off-thread) through {@link BuildQueue} when
 *       {@link #mapVersion()} differs from plugins/XmasGames/maps.yml, refusing joins until ready;</li>
 *   <li>join/leave bookkeeping, stash restore, Leave item, tracked tasks and entities, menu icon.</li>
 * </ul>
 * Solo games extend this directly; last-one-standing games extend {@link ArenaGame}.
 */
public abstract class BaseGame implements GameMode, Listener {

    private final String id;
    /** The plugin (set in enable). */
    protected XmasGames plugin;
    /** The game's own world (set in enable, before {@link #onEnable()}). */
    protected World world;

    private boolean ready, building, enabled;
    private final Set<UUID> players = new LinkedHashSet<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private final List<Listener> listeners = new ArrayList<>();
    private final Set<UUID> tracked = new HashSet<>();
    private NamespacedKey ownerKey, sessionKey;
    private final String session = UUID.randomUUID().toString();
    private int tickErrors;

    /** @param id "tntrun" | "spleef" | "dropper" | "sneak" */
    protected BaseGame(String id) {
        this.id = id;
    }

    // =====================================================================================
    // Hooks a game implements
    // =====================================================================================

    /** Bump this (a static final MAP_VERSION) whenever the map code changes: the map rebuilds. */
    protected abstract int mapVersion();

    /**
     * The whole map. Runs OFF the main thread: pure computation only (Blueprint, Shapes, Decor,
     * Palette, Bukkit.createBlockData); never touch the World, entities or players here.
     * Override {@link #buildMap(World)} instead for multi-step builds.
     */
    protected abstract Blueprint blueprint();

    /**
     * A player joins (already checked: map ready, not in another game). Typically:
     * {@code if (!prepare(p, start)) return false;} then give items, start their run.
     * Return false to refuse (send your own message).
     */
    protected abstract boolean onJoin(Player p);

    /**
     * A player is leaving (still in {@link #players()}). Stop their run, hide bars. The stash
     * restore, unbinding, Leave-item and title cleanup happen after this automatically.
     */
    protected abstract void onLeave(Player p, LeaveReason reason);

    @Override
    public abstract Location visitLocation();

    // ---- optional hooks

    /** After the world exists and listeners are registered, before the map check. */
    protected void onEnable() {
    }

    /**
     * The map is ready (built just now when {@code freshlyBuilt}, or already up to date). Spawn
     * your displays/NPCs here with {@link #spawn}; they are removed on rebuild/disable.
     */
    protected void onMapReady(boolean freshlyBuilt) {
    }

    /** Plugin disable, after every player was restored. */
    protected void onDisable() {
    }

    /** /xmas reload happened (config() and Msg already reloaded). */
    protected void onReload() {
    }

    /** Before a /xmas rebuild clears and rebuilds the map (players already removed). */
    protected void beforeRebuild() {
    }

    /** Menu icon item (default: config "icon" or SNOWBALL). */
    protected Material iconMaterial() {
        Material m = Material.matchMaterial(cfgString("icon", "SNOWBALL"));
        return m == null ? Material.SNOWBALL : m;
    }

    /** Live status lines for the menu lore (default: building / players in game). */
    protected List<Component> statusLines(Player viewer) {
        if (building) return List.of(Msg.item("menu.status-building"));
        if (!ready) return List.of(Msg.item("menu.status-closed"));
        return List.of(Msg.item("menu.status-playing", "count", String.valueOf(players.size())));
    }

    /**
     * The drawn menu's live line (default): BUILDING / CLOSED, else a solo game's best time with the trophy
     * (SOLO before the first finish), or how many play a game that counts wins.
     */
    @Override
    public MenuLine menuLine(Player viewer) {
        if (building) return MenuLine.of("building");
        if (!ready) return MenuLine.of("closed");
        if (Stats.isTimeField(topStat())) {
            long best = viewer == null ? -1 : plugin.stats().best(viewer.getUniqueId(), id, topStat());
            return best < 0 ? MenuLine.of("solo") : MenuLine.best(MenuLine.cardTime(best));
        }
        return MenuLine.of("playing", "count", String.valueOf(players.size()));
    }

    @Override
    public MenuRowInfo menuRowInfo(Player viewer) {
        if (building) return new MenuRowInfo("", "SOLO", "gold", "BUILDING");
        if (!ready) return new MenuRowInfo("", "SOLO", "red", "CLOSED");
        int n = players.size();
        return new MenuRowInfo("", "SOLO", n > 0 ? "green" : "grey", n + " PLAYING");
    }

    /** World time (config "time", default 6000 = noon; 18000 = midnight). */
    protected long worldTime() {
        return cfgLong("time", 6000L);
    }

    /** Snowfall (config "snowing", default true). */
    protected boolean snowing() {
        return cfgBool("snowing", true);
    }

    /** Biome everywhere (default SNOWY_PLAINS). */
    protected Biome biome() {
        return Biome.SNOWY_PLAINS;
    }

    /** World name (config worlds.&lt;id&gt;, default "xmas_&lt;id&gt;"). */
    protected String worldName() {
        return plugin.getConfig().getString("worlds." + id, "xmas_" + id);
    }

    /** Builds the map. Default: {@link #blueprint()} off-thread, then a throttled paste. */
    protected CompletableFuture<Void> buildMap(World w) {
        return BuildQueue.build(w, this::blueprint, BuildQueue.defaultPerTick());
    }

    /**
     * Computes the blueprint off-thread first and only invokes {@code beforePaste} (clearing the old
     * map) once the blueprint succeeds.
     */
    protected CompletableFuture<Void> buildMap(World w, Supplier<CompletableFuture<Void>> beforePaste) {
        return BuildQueue.buildAndReplace(w, this::blueprint, beforePaste, BuildQueue.defaultPerTick());
    }

    // package hooks used by ArenaGame
    void coreEnable() {
    }

    void coreMapReady(boolean fresh) {
    }

    void coreBeforeDisable() {
    }

    void coreDisable() {
    }

    void coreBeforeRebuild() {
    }

    // =====================================================================================
    // GameMode implementation
    // =====================================================================================

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final void enable(XmasGames plugin) {
        this.plugin = plugin;
        this.ownerKey = new NamespacedKey(plugin, "owner");
        this.sessionKey = new NamespacedKey(plugin, "session");
        this.world = WorldUtil.voidWorld(worldName(), biome(), worldTime(), snowing());
        plugin.games().claimWorld(world, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        enabled = true;
        coreEnable();
        onEnable();
        if (plugin.maps().needsBuild(id, mapVersion(), world)) {
            log().info(Msg.plain(name()) + ": map version " + plugin.maps().builtVersion(id) + " -> " + mapVersion() + ", building");
            startBuild(true, null);
        } else {
            ready = true;
            mapReady(false);
        }
    }

    @Override
    public final void disable() {
        try {
            coreBeforeDisable();
        } catch (Throwable t) {
            log().warning(id + " coreBeforeDisable: " + t);
        }
        for (Player p : players()) leave(p, LeaveReason.DISABLE);
        try {
            coreDisable();
            onDisable();
        } catch (Throwable t) {
            log().warning(id + " onDisable threw: " + t);
        }
        cancelTasks();
        HandlerList.unregisterAll(this);
        for (Listener l : listeners) HandlerList.unregisterAll(l);
        listeners.clear();
        removeTrackedEntities();
        ready = false;
        enabled = false;
    }

    @Override
    public final boolean join(Player p) {
        if (!ready) {
            Msg.send(p, building ? "general.building" : "general.not-ready", "game", name());
            Sfx.error(p);
            return false;
        }
        if (!players.add(p.getUniqueId())) return false;
        boolean ok;
        try {
            ok = onJoin(p);
        } catch (Throwable t) {
            log().severe(id + " onJoin threw for " + p.getName() + ": " + t);
            t.printStackTrace();
            ok = false;
        }
        if (!ok) {
            players.remove(p.getUniqueId());
            if (plugin.stash().has(p)) plugin.stash().restore(p, true);
        }
        return ok;
    }

    @Override
    public final void leave(Player p, LeaveReason reason) {
        if (!players.contains(p.getUniqueId())) return;
        try {
            onLeave(p, reason);
        } catch (Throwable t) {
            log().severe(id + " onLeave threw for " + p.getName() + ": " + t);
            t.printStackTrace();
        }
        players.remove(p.getUniqueId());
        plugin.games().unbind(p);
        cleanup(p);
        if (reason == LeaveReason.QUIT) {
            HotbarHook.allowBackpack(p);
            plugin.stash().restoreOnQuit(p);
        } else {
            plugin.stash().restore(p, reason.teleportBack());
            HotbarHook.allowBackpack(p);
            p.setFallDistance(0f);
            if (reason == LeaveReason.STOPPED || reason == LeaveReason.REBUILD) {
                Msg.send(p, "general.stopped", "game", name());
            }
            // rewards earned in the game are owed until now (the restore would have wiped items / XP)
            if (reason != LeaveReason.DISABLE && reason != LeaveReason.SWITCH && plugin.isEnabled()) {
                UUID u = p.getUniqueId();
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    Player q = Bukkit.getPlayer(u);
                    if (q != null) Rewards.payOwed(q);
                }, 1L);
            }
        }
    }

    private void cleanup(Player p) {
        p.clearTitle();
        CoreActionBar.clear(p);
        showAll(p);
    }

    @Override
    public boolean isPlaying(Player p) {
        return players.contains(p.getUniqueId());
    }

    /** True while this player's exit chunks are preloading before leaving the game world. */
    protected boolean isLeaving(Player p) {
        return plugin.games().isLeaving(p);
    }

    @Override
    public World world() {
        return world;
    }

    @Override
    public boolean isReady() {
        return ready;
    }

    /** True while the map is being built. */
    public boolean isBuilding() {
        return building;
    }

    /**
     * The menu tooltip, in the PetsMC order: the description (one sentence a line), the facts
     * (menu.games.&lt;id&gt;.facts, values from {@link #menuArgs()}), your best or your wins, the live state, one
     * empty line, then the Click line.
     */
    @Override
    public ItemStack menuIcon(Player p) {
        // a game whose messages section is not written yet still gets a readable icon (no raw keys)
        String base = "menu.games." + id;
        String[] args = menuArgs();
        List<Component> lore = new ArrayList<>();
        if (Msg.has(base + ".description")) lore.addAll(Msg.lore(base + ".description", args));
        if (Msg.has(base + ".facts")) lore.addAll(Msg.lore(base + ".facts", args));
        if (Stats.isTimeField(topStat())) {
            long best = plugin.stats().best(p.getUniqueId(), id, topStat());
            lore.add(best < 0 ? Msg.item("menu.no-best") : Msg.item("menu.your-best", "time", Msg.time(best)));
        } else {
            long wins = plugin.stats().get(p.getUniqueId(), id, Stats.WINS);
            lore.add(Msg.item("menu.your-wins", "wins", Msg.num(wins)));
        }
        lore.addAll(statusLines(p).stream().map(Msg::noItalic).toList());
        lore.add(Component.empty());
        lore.add(Msg.item(ready ? "menu.click-to-play" : "menu.not-ready"));
        return Items.named(iconMaterial(), Msg.noItalic(Msg.parse(name()).decorate(TextDecoration.BOLD)), lore);
    }

    /** Placeholder pairs for the menu tooltip's description and facts (arenas: min, max). */
    protected String[] menuArgs() {
        return new String[0];
    }

    @Override
    public void forceStart(CommandSender s) {
        Msg.send(s, "command.forcestart-solo", "game", name());
    }

    @Override
    public void stop(CommandSender s) {
        for (Player p : players()) leave(p, LeaveReason.STOPPED);
        Msg.send(s, "command.stop-ok", "game", name());
    }

    @Override
    public void rebuild(CommandSender s) {
        if (building) {
            Msg.send(s, "command.rebuild-busy", "game", name());
            return;
        }
        try {
            coreBeforeRebuild(); // arenas: stop timers and the round first, so leaving is no elimination
        } catch (Throwable t) {
            log().warning(id + " coreBeforeRebuild threw: " + t);
        }
        for (Player p : players()) leave(p, LeaveReason.REBUILD);
        try {
            beforeRebuild();
        } catch (Throwable t) {
            log().warning(id + " beforeRebuild threw: " + t);
        }
        Msg.send(s, "command.rebuild-start", "game", name());
        startBuild(true, s);
    }

    @Override
    public void reload() {
        try {
            WorldUtil.applyRules(world, worldTime(), snowing());
            onReload();
        } catch (Throwable t) {
            log().warning(id + " reload threw: " + t);
        }
    }

    // =====================================================================================
    // Map building
    // =====================================================================================

    private void startBuild(boolean clearOld, CommandSender notify) {
        boolean wasReady = ready;
        building = true;
        ready = false;
        BoundingBox old = plugin.maps().bounds(id);
        AtomicBoolean cleared = new AtomicBoolean(false);
        long t0 = System.currentTimeMillis();
        Supplier<CompletableFuture<Void>> beforePaste = () -> {
            cleared.set(true);
            removeTrackedEntities();
            plugin.maps().invalidate(id);
            BuildQueue.resetTouched(world);
            if (clearOld && old != null) {
                return BuildQueue.clear(world, old, false);
            }
            return CompletableFuture.completedFuture(null);
        };
        CompletableFuture<Void> f = buildMap(world, beforePaste);
        f.whenComplete((v, err) -> runMain(() -> {
            building = false;
            if (!enabled) return;
            if (err != null) {
                log().severe(Msg.plain(name()) + ": map build FAILED: " + err);
                if (err.getCause() != null) err.getCause().printStackTrace();
                if (!cleared.get() && wasReady) {
                    ready = true; // blueprint threw before touching the live map; keep the previous map open
                }
                if (notify != null && (!(notify instanceof Player np) || np.isOnline())) {
                    Msg.send(notify, "command.rebuild-failed", "game", name());
                }
                return;
            }
            plugin.maps().markBuilt(id, mapVersion(), world, BuildQueue.touched(world));
            log().info(Msg.plain(name()) + ": map v" + mapVersion() + " ready in " + Msg.time(System.currentTimeMillis() - t0));
            ready = true;
            if (notify != null && (!(notify instanceof Player np) || np.isOnline())) {
                Msg.send(notify, "command.rebuild-done", "game", name());
            }
            mapReady(true);
        }));
    }

    private void mapReady(boolean fresh) {
        Location v = visitLocation();
        if (v != null && v.getWorld() == world) world.setSpawnLocation(v);
        try {
            onMapReady(fresh);
        } catch (Throwable t) {
            log().severe(id + " onMapReady threw: " + t);
            t.printStackTrace();
        }
        try {
            coreMapReady(fresh);
        } catch (Throwable t) {
            log().severe(id + " map ready (core) threw: " + t);
            t.printStackTrace();
        }
    }

    /** Pastes a blueprint into this game's world now (priority: arena resets). Main thread. */
    protected CompletableFuture<Void> paste(Blueprint bp) {
        return BuildQueue.paste(world, bp, BuildQueue.defaultPerTick(), true);
    }

    // =====================================================================================
    // Helpers for games
    // =====================================================================================

    /** Display name from messages (menu.games.&lt;id&gt;.name). */
    public String name() {
        return GameManager.gameName(id);
    }

    /** Message key for this game: {@code key("spotted")} → "sneak.spotted". */
    protected String key(String suffix) {
        return id + "." + suffix;
    }

    /** Online players in this game (lobby, playing and spectating). */
    public List<Player> players() {
        List<Player> out = new ArrayList<>(players.size());
        for (UUID u : players) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) out.add(p);
        }
        return out;
    }

    /** Number of players in this game. */
    public int playerCount() {
        return players.size();
    }

    /**
     * Saves the player's stash, clears them, sets {@link #playerGameMode()} and teleports (off any
     * vehicle, a held pet put down first). Returns false (after telling them) if the stash could not be
     * saved, or the teleport was refused (another plugin, a vehicle): everything is back then. Refuse the
     * join on false.
     */
    protected boolean prepare(Player p, Location at) {
        if (!plugin.stash().prepare(p, this, null)) {
            Msg.send(p, "general.stash-failed");
            return false;
        }
        if (at != null && !PlayerStash.moveTo(p, at)) {
            log().warning(Msg.plain(name()) + ": could not move " + p.getName()
                    + " into the game (the teleport was refused), join undone");
            plugin.stash().restore(p, false);
            Msg.send(p, "general.move-failed", "game", name());
            return false;
        }
        // Keep hotbar slot 9 open for PetsHotbar's Backpack (no Leave bed).
        later(1, () -> {
            if (p.isOnline() && isPlaying(p) && !isInActiveMultiplayerMatch(p)) HotbarHook.allowBackpack(p);
        });
        return true;
    }

    /** Gives the unified Leave Game door in {@link Items#LEAVE_SLOT} (slot 8 / index 7, left of Backpack). */
    protected void giveLeaveItem(Player p) {
        Items.giveLeaveItem(p);
    }

    /** Msg.send to every player in this game. */
    protected void broadcast(String key, String... kv) {
        Msg.broadcast(players(), key, kv);
    }

    /** Runs every {@code period} ticks (cancelled automatically on disable). */
    protected BukkitTask every(long period, Runnable r) {
        BukkitTask t = Bukkit.getScheduler().runTaskTimer(plugin, guard(r), 1L, Math.max(1, period));
        tasks.add(t);
        pruneTasks();
        return t;
    }

    /** Runs once after {@code delay} ticks (cancelled automatically on disable). */
    protected BukkitTask later(long delay, Runnable r) {
        BukkitTask t = Bukkit.getScheduler().runTaskLater(plugin, guard(r), Math.max(0, delay));
        tasks.add(t);
        pruneTasks();
        return t;
    }

    private Runnable guard(Runnable r) {
        return () -> {
            try {
                r.run();
            } catch (Throwable t) {
                if (tickErrors++ < 20) {
                    log().severe(id + " task threw: " + t);
                    t.printStackTrace();
                }
            }
        };
    }

    private void pruneTasks() {
        if (tasks.size() > 64) tasks.removeIf(t -> t.isCancelled() || !Bukkit.getScheduler().isQueued(t.getTaskId())
                && !Bukkit.getScheduler().isCurrentlyRunning(t.getTaskId()));
    }

    private void cancelTasks() {
        for (BukkitTask t : tasks) t.cancel();
        tasks.clear();
    }

    /** Registers an extra listener (unregistered automatically on disable). */
    protected void listen(Listener l) {
        Bukkit.getPluginManager().registerEvents(l, plugin);
        listeners.add(l);
    }

    /**
     * Spawns an entity owned by this game (TextDisplay, Villager...). It is tagged and tracked:
     * removed on rebuild/disable, and stale copies from an earlier run are removed when their
     * chunk loads. Spawn these in {@link #onMapReady}.
     */
    protected <T extends Entity> T spawn(Location at, Class<T> type, Consumer<T> setup) {
        T e = at.getWorld().spawn(at, type, ent -> {
            ent.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, id);
            ent.getPersistentDataContainer().set(sessionKey, PersistentDataType.STRING, session);
            if (setup != null) setup.accept(ent);
        });
        tracked.add(e.getUniqueId());
        return e;
    }

    /** Removes a tracked entity. */
    protected void despawn(Entity e) {
        if (e == null) return;
        tracked.remove(e.getUniqueId());
        e.remove();
    }

    private void removeTrackedEntities() {
        for (UUID u : tracked) {
            Entity e = Bukkit.getEntity(u);
            if (e != null) e.remove();
        }
        tracked.clear();
        if (world != null && ownerKey != null) {
            for (Entity e : world.getEntities()) {
                if (!(e instanceof Player) && id.equals(e.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING))) {
                    e.remove();
                }
            }
        }
    }

    /** Removes this game's entities left over from an earlier server run. */
    @EventHandler
    public void onEntitiesLoadXmas(EntitiesLoadEvent e) {
        if (world == null || !e.getWorld().equals(world) || ownerKey == null) return;
        for (Entity ent : e.getEntities()) {
            String owner = ent.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
            if (owner == null || !owner.equals(id)) continue;
            if (!session.equals(ent.getPersistentDataContainer().get(sessionKey, PersistentDataType.STRING))) ent.remove();
        }
    }

    /**
     * Hides this player from the other players in this game and them from this player (solo runs
     * side by side, "hide-others"). Undone automatically when the player leaves. Only this plugin's
     * own hiding is touched (vanish plugins are unaffected); players outside the game are in other
     * worlds and keep their tab-list entries.
     */
    protected void isolate(Player p) {
        for (Player o : players()) {
            if (o.equals(p)) continue;
            o.hidePlayer(plugin, p);
            p.hidePlayer(plugin, o);
        }
    }

    /** Undoes {@link #isolate} (done automatically when the player leaves). */
    protected void showAll(Player p) {
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p)) continue;
            o.showPlayer(plugin, p);
            p.showPlayer(plugin, o);
        }
    }

    /** Fireworks + win jingle for a player (harmless fireworks). */
    protected void celebrate(Player p) {
        Fx.celebrate(p.getLocation(), 10, 4);
        Sfx.win(p);
    }

    /** Stats shortcut. */
    protected Stats stats() {
        return plugin.stats();
    }

    /** Best time in ms for this game's configured time field (or -1). */
    protected long bestTime(UUID u) {
        String field = Stats.isTimeField(topStat()) ? topStat() : Stats.BEST_MS;
        return plugin.stats().best(u, id, field);
    }

    /** Records a finish time for this game's configured time field; true when it is a personal best. */
    protected boolean recordBest(Player p, long ms) {
        String field = Stats.isTimeField(topStat()) ? topStat() : Stats.BEST_MS;
        return plugin.stats().recordBest(p, id, field, ms);
    }

    /** Records a finish time in a specific {@code best-ms*} field; true when it is a personal best. */
    protected boolean recordBest(Player p, String field, long ms) {
        return plugin.stats().recordBest(p, id, field, ms);
    }

    protected Logger log() {
        return plugin.getLogger();
    }

    /** Runs on the main thread (now if already on it). */
    protected void runMain(Runnable r) {
        if (Bukkit.isPrimaryThread()) r.run();
        else Bukkit.getScheduler().runTask(plugin, r);
    }

    // ---- config

    /** This game's config section (top-level key = id). Empty section if missing. */
    protected ConfigurationSection config() {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection(id);
        return s != null ? s : new MemoryConfiguration();
    }

    protected int cfgInt(String path, int def) {
        ConfigurationSection c = config();
        return c.contains(path) ? c.getInt(path) : def;
    }

    protected long cfgLong(String path, long def) {
        ConfigurationSection c = config();
        return c.contains(path) ? c.getLong(path) : def;
    }

    protected double cfgDouble(String path, double def) {
        ConfigurationSection c = config();
        return c.contains(path) ? c.getDouble(path) : def;
    }

    protected boolean cfgBool(String path, boolean def) {
        ConfigurationSection c = config();
        return c.contains(path) ? c.getBoolean(path) : def;
    }

    protected String cfgString(String path, String def) {
        ConfigurationSection c = config();
        return c.contains(path) ? c.getString(path, def) : def;
    }

    protected List<String> cfgStringList(String path) {
        return config().getStringList(path);
    }
}
