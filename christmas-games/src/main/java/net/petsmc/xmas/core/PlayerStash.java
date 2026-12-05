package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * Crash-safe player state stash: plugins/XmasGames/stash/&lt;uuid&gt;.yml.
 * <p>{@link #save} writes inventory (Base64 {@code serializeAsBytes}), armour, offhand, xp, level,
 * health, food, saturation, game mode, location, potion effects, flight, speeds, fire ticks and
 * fall distance to disk <b>before</b> anything is cleared. The ender chest is never touched.
 * Effects that never run out are not saved (config {@code stash.keep-infinite-effects}): plugins give
 * those (pets, fullbright) and give them back themselves; saving them would keep a pet's effect after
 * the pet is put away.
 * <p><b>Items that arrive during a game are kept.</b> Anything in the player's inventory without the
 * game-item mark ({@link Items#isGameItem}) when they leave (a store delivery, a crate key) is given back
 * on top of their own things; at a round start or a knock-out such items are written into the stash file
 * ({@code incoming}) before the inventory is cleared (owed, when that file can't be read or written). What does
 * not fit is owed ({@code stash/owed/<uuid>.yml}) and given once there is room and the player is out of every game,
 * ours and other plugins' ({@code join.busy-marks}, {@code join.worlds}); a give is journalled in that file
 * ({@code giving} + a token in the player's data) so a failed rewrite or a crash never gives the same items twice.
 * Owed items are never dropped: when no file can be written they are held in memory until they can be given.
 * Other plugins' buttons ({@code stash.foreign-buttons}) are never carried: their plugin gives them back.
 * <p>{@link #prepare} puts a token on the player (their own saved data) that matches the file: only when
 * the player's data carries it is their live inventory "from the game" (a crash recovery from data saved
 * before the game must not count the old inventory as new items).
 * <p>A stash file that still exists when the player joins (crash, or quit mid-game) is restored
 * the next tick. On quit mid-game, everything except the location is restored immediately so the
 * player's own data saves with it; the file then only keeps the return location. After any other
 * restore the player's data is saved before the file is deleted (on a plugin disable too). While another
 * plugin's game holds the player ({@code join.busy-marks}: a Snow Spleef queue can pull staff out of one of our
 * games) nothing is restored: the file is marked {@code elsewhere} and restored once they are out of it, and after a
 * restart only once that plugin's own join give back is done. Without a stash file a joining player loses any game
 * item they still carry. A file that can't be read is never
 * applied: it is moved to {@code stash/failed/} and the log says so; the player keeps what they have minus the
 * game's items, in survival, without flight and with normal speeds, at the main spawn.
 */
public final class PlayerStash {

    private final JavaPlugin plugin;
    private final File dir, owedDir, failedDir;
    private final NamespacedKey tokenKey, owedTokenKey;
    private Predicate<World> xmasWorld = w -> false;
    private Predicate<Player> busy = p -> false;
    private Predicate<Player> elsewhere = p -> false;
    private Predicate<Player> heldByOther = p -> false;
    /**
     * Players whose stash waits ({@link #waitForOthers}): another plugin's game held them when it should have come
     * back. Value: the first server tick it may be restored (after a join: once that plugin's own give back is done).
     */
    private final Map<UUID, Integer> waiting = new HashMap<>();
    /** Ticks a stash that waited for another plugin's game waits after a join (PetsSpleef gives its own back at +2). */
    private static final int JOIN_WAIT_TICKS = 40;
    private final Set<String> foreign = new HashSet<>();
    private boolean keepInfinite;
    /** Online players with owed items (given every few seconds once there is room). */
    private final Set<UUID> owedOnline = new HashSet<>();
    /**
     * Owed items no file could hold (the owed file could not be written): kept here, never dropped, and every
     * 2 s written to the file again or, failing that, given straight into the inventory once there is room.
     */
    private final Map<UUID, List<ItemStack>> held = new HashMap<>();
    /** Temporary return-location override while switching directly between two Christmas games. */
    private final Map<UUID, Location> returnOverrides = new HashMap<>();

    public PlayerStash(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "stash");
        this.owedDir = new File(dir, "owed");
        this.failedDir = new File(dir, "failed");
        this.tokenKey = new NamespacedKey(plugin, "stash_token");
        this.owedTokenKey = new NamespacedKey(plugin, "owed_token");
        if (!dir.exists() && !dir.mkdirs()) plugin.getLogger().warning("Could not create " + dir);
        reload();
    }

    /** Re-reads {@code stash.foreign-buttons} and {@code stash.keep-infinite-effects}. */
    public void reload() {
        foreign.clear();
        for (String k : plugin.getConfig().getStringList("stash.foreign-buttons")) {
            if (k != null && k.contains(":")) foreign.add(k.trim().toLowerCase(Locale.ROOT));
        }
        keepInfinite = plugin.getConfig().getBoolean("stash.keep-infinite-effects", false);
    }

    void setXmasWorldTest(Predicate<World> test) {
        this.xmasWorld = test;
    }

    /** Players who are in a game or on a visit: owed items wait until they are out. */
    void setBusyTest(Predicate<Player> test) {
        this.busy = test;
    }

    /**
     * Players another plugin's game holds ({@code join.busy-marks}: Snow Spleef, the Pit, a parkour run, a
     * level) or who stand in a world they can't join from ({@code join.worlds}): owed items wait, because that
     * plugin's own restore would overwrite the inventory they were put in.
     */
    void setElsewhereTest(Predicate<Player> test) {
        this.elsewhere = test;
    }

    /**
     * Players another plugin's game holds now ({@code join.busy-marks}; a Snow Spleef queue can pull staff out of one
     * of our games): their stash is not given back while it does, because that game's round clear or its own give
     * back would wipe what we put in the inventory. It waits ({@link #restoreWaiting}).
     */
    void setHeldByOtherTest(Predicate<Player> test) {
        this.heldByOther = test;
    }

    /** True when owed items may go into this player's inventory now (out of every game, ours and others'). */
    private boolean mayGive(Player p) {
        return p.isOnline() && !p.isDead() && !busy.test(p) && !has(p) && !xmasWorld.test(p.getWorld())
                && !elsewhere.test(p);
    }

    private File file(UUID u) {
        return new File(dir, u + ".yml");
    }

    private File owedFile(UUID u) {
        return new File(owedDir, u + ".yml");
    }

    /** True when a stash file exists for this player (they are in a game, or a restore is pending). */
    public boolean has(Player p) {
        return file(p.getUniqueId()).exists();
    }

    /**
     * Reads the player's currently stashed return location (never an xmas world for normal games),
     * or null when no valid return location is saved.
     */
    public Location savedReturnLocation(Player p) {
        File f = file(p.getUniqueId());
        if (!f.exists()) return null;
        YamlConfiguration y = read(f);
        if (y == null) return null;
        return resolveBack(p, y);
    }

    /**
     * Resolves where {@code p} should be teleported on exit (their saved non-xmas return spot, or
     * centered {@link #fallback()}).
     */
    public Location resolveReturnLocation(Player p) {
        Location back = savedReturnLocation(p);
        return back != null ? back : fallback();
    }

    /** Preserves an existing pre-game return location across a direct game-to-game switch. */
    public void setReturnOverride(Player p, Location loc) {
        if (loc == null || loc.getWorld() == null) returnOverrides.remove(p.getUniqueId());
        else returnOverrides.put(p.getUniqueId(), loc.clone());
    }

    public void clearReturnOverride(Player p) {
        returnOverrides.remove(p.getUniqueId());
    }

    private Location resolveBack(Player p, YamlConfiguration y) {
        Location back = readLocation(y);
        if (back == null || back.getWorld() == null) return null;
        boolean visit = y.getBoolean("visit", false);
        // Never send anyone back INTO a game world from a normal game (even admins with xmas.bypass):
        // only an admin spectator /xmas visit may return to an xmas world they were inspecting.
        if (xmasWorld.test(back.getWorld()) && (!visit || !p.hasPermission("xmas.bypass"))) {
            return null;
        }
        return back;
    }

    // ---------------------------------------------------------------- save / prepare

    /**
     * Saves the player's state to disk. Returns false (and changes nothing) if a stash already
     * exists or the file cannot be written.
     */
    public boolean save(Player p) {
        return save(p, false);
    }

    /**
     * Saves the player's state; {@code visit} = an admin visit (their inventory is never cleared, so the
     * restore leaves it as it is).
     */
    public boolean save(Player p, boolean visit) {
        return save(p, visit, UUID.randomUUID().toString());
    }

    private boolean save(Player p, boolean visit, String token) {
        File f = file(p.getUniqueId());
        if (f.exists()) return false;
        p.closeInventory(); // puts the cursor item back into the inventory
        YamlConfiguration y = new YamlConfiguration();
        y.set("v", 1);
        y.set("name", p.getName());
        y.set("partial", false);
        y.set("saved-at", System.currentTimeMillis());
        y.set("token", token);
        if (visit) y.set("visit", true);
        Location override = returnOverrides.remove(p.getUniqueId());
        Location backSpot = override != null ? override : returnSpot(p);
        if (!visit && backSpot != null && backSpot.getWorld() != null && xmasWorld.test(backSpot.getWorld())) {
            backSpot = null;
        }
        writeLocation(y, backSpot);
        y.set("gamemode", p.getGameMode().name());
        y.set("health", p.getHealth());
        y.set("food", p.getFoodLevel());
        y.set("saturation", (double) p.getSaturation());
        y.set("exhaustion", (double) p.getExhaustion());
        y.set("exp", (double) p.getExp());
        y.set("level", p.getLevel());
        y.set("total-exp", p.getTotalExperience());
        y.set("fire", p.getFireTicks());
        y.set("fall", (double) p.getFallDistance());
        y.set("allow-flight", p.getAllowFlight());
        y.set("flying", p.isFlying());
        y.set("walk-speed", (double) p.getWalkSpeed());
        y.set("fly-speed", (double) p.getFlySpeed());
        y.set("held-slot", p.getInventory().getHeldItemSlot());
        List<Map<String, Object>> effects = new ArrayList<>();
        for (PotionEffect e : p.getActivePotionEffects()) {
            if (e.isInfinite() && !keepInfinite) continue; // a plugin's (pets, fullbright): it gives it back itself
            effects.add(Map.of("type", e.getType().key().asString(), "duration", e.getDuration(),
                    "amp", e.getAmplifier(), "ambient", e.isAmbient(), "particles", e.hasParticles(),
                    "icon", e.hasIcon()));
        }
        y.set("effects", effects);
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType().isAir() || it.getAmount() <= 0) continue;
            y.set("inv." + i, encode(it));
        }
        y.set("end", true); // last key: a file cut short has none and is never applied
        try {
            write(y, f);
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not write stash for " + p.getName() + ": " + e);
            return false;
        }
    }

    /** Save, then clear and teleport using the mode's game mode. False = nothing changed. */
    public boolean prepare(Player p, GameMode mode, Location at) {
        return prepare(p, at, mode == null ? org.bukkit.GameMode.ADVENTURE : mode.playerGameMode());
    }

    /**
     * Saves, then clears inventory and effects, full health and food, sets the game mode and
     * teleports to {@code at} (null = stay). False when the stash could not be saved, or the teleport
     * was refused (then everything was put back at once): either way nothing changed.
     */
    public boolean prepare(Player p, Location at, org.bukkit.GameMode gm) {
        String token = UUID.randomUUID().toString();
        if (!save(p, false, token)) return false;
        p.getPersistentDataContainer().set(tokenKey, PersistentDataType.STRING, token);
        clear(p, gm);
        if (at != null && !moveTo(p, at)) {
            plugin.getLogger().warning("Could not move " + p.getName() + " to " + at.getWorld().getName()
                    + " (the teleport was refused): join undone");
            restore(p, false);
            return false;
        }
        return true;
    }

    /** Resets a player to a clean game state (used between rounds too). */
    public static void clear(Player p, org.bukkit.GameMode gm) {
        p.closeInventory();
        p.getInventory().clear();
        p.setItemOnCursor(null);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setGameMode(gm);
        p.setHealth(maxHealth(p));
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setExhaustion(0f);
        p.setExp(0f);
        p.setLevel(0);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        p.setFlying(false);
        p.setAllowFlight(gm == org.bukkit.GameMode.CREATIVE || gm == org.bukkit.GameMode.SPECTATOR);
        p.setWalkSpeed(0.2f);
        p.setFlySpeed(0.1f);
        p.getInventory().setHeldItemSlot(0);
    }

    /**
     * Before a player's game inventory is cleared mid-game (round start, knock-out): items that arrived
     * during the game are written into the stash file first, so the restore gives them back. When the stash
     * file can't be read or written they are owed instead ({@code stash/owed/}, given once the player is out),
     * so the caller's clear never takes them.
     */
    public void keepIncoming(Player p) {
        File f = file(p.getUniqueId());
        if (!f.exists()) return;
        p.closeInventory();
        List<ItemStack> in = takeIncoming(p, false);
        if (in.isEmpty()) return;
        YamlConfiguration y = read(f);
        boolean inFile = false;
        if (y == null || y.getBoolean("partial", false)) {
            plugin.getLogger().severe("Stash of " + p.getName() + " can't be read: " + in.size()
                    + " new item(s) are owed instead");
        } else {
            List<String> list = new ArrayList<>(y.getStringList("incoming"));
            for (ItemStack it : in) list.add(encode(it));
            y.set("end", null);
            y.set("incoming", list);
            y.set("end", true);
            try {
                write(y, f);
                inFile = true;
            } catch (IOException e) {
                plugin.getLogger().severe("Could not keep " + in.size() + " new item(s) of " + p.getName()
                        + " in their stash: " + e + ". They are owed instead");
            }
        }
        if (!inFile) owe(p, in); // the owed file, or held in memory: never left for the caller to clear
        takeIncoming(p, true);
        saveData(p); // their saved data must not hold the items the file now holds
    }

    // ---------------------------------------------------------------- restore

    /**
     * Puts everything back (plus items that arrived during the game), teleports to the saved location
     * (if {@code teleport}), saves the player's data and deletes the file. Returns false if there was no
     * stash (safe to call twice). While another plugin's game holds the player ({@code join.busy-marks}) nothing
     * is applied: the file stays and is restored once they are out of it ({@link #restoreWaiting}), preserving
     * whether they should be teleported back (never teleporting after a {@link LeaveReason#WORLD_CHANGE}).
     */
    public boolean restore(Player p, boolean teleport) {
        File f = file(p.getUniqueId());
        if (!f.exists()) return false;
        YamlConfiguration y = read(f);
        if (y == null) {
            setAside(f, p.getName(), "it can't be read", false);
            dropToken(p);
            leaveGameState(p);
            if (teleport) moveTo(p, fallback());
            if (p.isOnline()) saveData(p); // also in onDisable (isEnabled() is false there): never wait for the server's save
            return true;
        }
        if (mustWait(p, y)) {
            waitForOthers(p, f, y, teleport);
            return true;
        }
        waiting.remove(p.getUniqueId());
        boolean partial = y.getBoolean("partial", false);
        boolean visit = y.getBoolean("visit", false);
        Location back = resolveBack(p, y);

        // When teleporting out of a game world, capture any non-game items and clear game items/effects
        // BEFORE teleporting, then move the player to the destination world FIRST, and restore their saved
        // inventory/gamemode/flight/effects AFTER arrival so destination state never flickers inside xmas_*.
        List<ItemStack> preCapturedIncoming = null;
        boolean movedOut = false;
        if (teleport) {
            if (!partial && !visit) {
                p.closeInventory();
                String token = y.getString("token");
                boolean fromGame = token != null && token.equals(p.getPersistentDataContainer().get(tokenKey, PersistentDataType.STRING));
                preCapturedIncoming = fromGame ? takeIncoming(p, false) : new ArrayList<>();
                p.getInventory().clear();
                p.setItemOnCursor(null);
            }
            if (!partial) {
                for (PotionEffect pe : p.getActivePotionEffects()) {
                    if (!pe.isInfinite() || keepInfinite) p.removePotionEffect(pe.getType());
                }
                p.setFallDistance(0f);
                p.setFireTicks(0);
            }
            Location target = back != null ? back : fallback();
            movedOut = moveTo(p, target);
            if (!movedOut && back != null) movedOut = moveTo(p, fallback());
        }

        boolean allRead = partial || applyState(p, y, preCapturedIncoming, movedOut);
        if (!allRead) setAside(f, p.getName(), "an item in it could not be read", true);
        if (movedOut && p.isOnline()) HotbarHook.allowBackpack(p);

        // the player's own data must hold their things before the file goes (a crash right after a game). Also on a
        // plugin disable (isEnabled() is already false in onDisable): a server stop saves players only after every
        // plugin has disabled, and a process killed in between (a hung stop, a host crash) must not lose anything
        if (p.isOnline()) saveData(p);
        if (!f.delete()) plugin.getLogger().warning("Could not delete stash " + f);
        return true;
    }

    /**
     * True when a full stash must not be applied now: another plugin's game holds the player, or they joined moments
     * ago and an earlier game of another plugin held them (its own give back after the join goes first, ours over it).
     * A visit (inventory never touched) and a location-only file never wait.
     */
    private boolean mustWait(Player p, YamlConfiguration y) {
        if (y.getBoolean("partial", false) || y.getBoolean("visit", false)) return false;
        Integer from = waiting.get(p.getUniqueId());
        return heldByOther.test(p) || (from != null && Bukkit.getCurrentTick() < from);
    }

    /**
     * Keeps the stash file for later: it is marked {@code elsewhere} (so after a restart the join restore waits for
     * the other plugin's own give back) and records {@code teleport-back} so a {@link LeaveReason#WORLD_CHANGE}
     * restore never yanks the player back to their pre-game location once the other game finishes.
     */
    private void waitForOthers(Player p, File f, YamlConfiguration y, boolean teleport) {
        UUID u = p.getUniqueId();
        boolean hadElsewhere = y.getBoolean("elsewhere", false);
        boolean hadTeleportFlag = y.contains("teleport-back");
        boolean wantTeleport = hadTeleportFlag ? (y.getBoolean("teleport-back", true) && teleport) : teleport;
        if (!hadElsewhere || !hadTeleportFlag || y.getBoolean("teleport-back", true) != wantTeleport) {
            y.set("end", null);
            y.set("elsewhere", true);
            y.set("teleport-back", wantTeleport);
            y.set("end", true); // still the last key
            try {
                write(y, f);
            } catch (IOException e) {
                plugin.getLogger().warning("Could not mark the stash of " + p.getName() + " as waiting: " + e
                        + " (it is still restored once they are out of the other game)");
            }
        }
        if (!waiting.containsKey(u)) {
            waiting.put(u, Bukkit.getCurrentTick());
            plugin.getLogger().info(p.getName() + " is in another plugin's game: their things stay in " + f.getName()
                    + " and come back once they are out of it");
        }
    }

    /**
     * Every few ticks: stashes that waited for another plugin's game ({@link #waitForOthers}) are restored once the
     * player is out of it (no {@code join.busy-marks} mark), honouring {@code teleport-back} from the stash file.
     */
    public void restoreWaiting() {
        if (waiting.isEmpty()) return;
        int now = Bukkit.getCurrentTick();
        for (Map.Entry<UUID, Integer> e : new ArrayList<>(waiting.entrySet())) {
            UUID u = e.getKey();
            Player p = Bukkit.getPlayer(u);
            File f = file(u);
            if (p == null || !f.exists()) {
                waiting.remove(u); // gone (their next join restores it) or already restored
                continue;
            }
            if (now < e.getValue() || p.isDead() || busy.test(p) || heldByOther.test(p)) continue;
            waiting.remove(u);
            YamlConfiguration y = read(f);
            boolean tp = y == null || y.getBoolean("teleport-back", true);
            plugin.getLogger().info("Restoring the stashed state of " + p.getName() + " (out of the other game now)");
            restore(p, tp);
            if (has(p)) continue; // waits again, or could not be deleted (logged)
            if (xmasWorld.test(p.getWorld())) moveTo(p, fallback());
            Rewards.payOwed(p);
        }
    }

    /** Restore everything except the location (quit mid-game); the file keeps only the location. */
    public void restoreOnQuit(Player p) {
        File f = file(p.getUniqueId());
        if (!f.exists()) return;
        YamlConfiguration y = read(f);
        if (y == null) {
            setAside(f, p.getName(), "it can't be read", false);
            dropToken(p);
            leaveGameState(p); // their data saves right after the quit: never with the game's mode or items
            return;
        }
        if (y.getBoolean("partial", false)) return;
        if (mustWait(p, y)) {
            // another plugin's game holds them (its own quit handling gives its things back): the whole file stays and
            // is restored on their next join, after that plugin's give back
            waitForOthers(p, f, y, y.getBoolean("teleport-back", true));
            waiting.remove(p.getUniqueId());
            return;
        }
        if (!applyState(p, y, null, false)) setAside(f, p.getName(), "an item in it could not be read", true);
        YamlConfiguration rest = new YamlConfiguration();
        rest.set("v", 1);
        rest.set("name", p.getName());
        rest.set("partial", true);
        writeLocation(rest, readLocation(y));
        try {
            write(rest, f);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not shrink stash for " + p.getName() + ": " + e);
        }
    }

    /**
     * Called the tick after a player joins: restores a pending stash (full or location-only), moves
     * them out of any xmas world and gives owed items. A stash that waited for another plugin's game
     * ({@code elsewhere}) is restored {@value #JOIN_WAIT_TICKS} ticks later instead, after that plugin's own
     * give back on the join (which would otherwise overwrite it). Without a stash file, any game item they
     * carry (a restore that never reached their saved data) is removed: kits never exist outside a game.
     */
    public void handleJoin(Player p) {
        if (!p.isOnline()) return;
        File f = file(p.getUniqueId());
        if (f.exists()) {
            YamlConfiguration y = read(f);
            if (y != null && y.getBoolean("elsewhere", false) && !y.getBoolean("partial", false)) {
                waiting.put(p.getUniqueId(), Bukkit.getCurrentTick() + JOIN_WAIT_TICKS);
                plugin.getLogger().info("Restoring stashed state for " + p.getName() + " in " + JOIN_WAIT_TICKS
                        + " ticks (another plugin's game held them: its own give back goes first)");
            } else {
                boolean tp = y == null || y.getBoolean("teleport-back", true) || xmasWorld.test(p.getWorld());
                plugin.getLogger().info("Restoring stashed state for " + p.getName());
                restore(p, tp);
            }
        } else {
            dropToken(p); // a stale one (never matters, but keeps their data clean)
            int n = stripGameItems(p);
            if (n > 0) plugin.getLogger().warning("Removed " + n + " game item stack(s) from " + p.getName()
                    + " (no stash file: left over from a game)");
        }
        if (xmasWorld.test(p.getWorld())) moveTo(p, fallback());
        if (owedFile(p.getUniqueId()).exists() || held.containsKey(p.getUniqueId())) {
            owedOnline.add(p.getUniqueId());
            giveOwed(p, true);
        }
    }

    /** Restores every online player with a stash file (plugin reload). */
    public void restoreOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) handleJoin(p);
    }

    /**
     * Applies a full stash file. Items in the player's inventory without the game-item mark are kept when
     * their data carries this file's token; the file's {@code incoming} items are always added. Returns
     * false when an item of the file could not be read (logged; the rest is applied).
     */
    private boolean applyState(Player p, YamlConfiguration y, List<ItemStack> preCapturedIncoming, boolean preserveInfiniteEffects) {
        boolean allRead = true;
        p.closeInventory();
        String token = y.getString("token");
        boolean fromGame = token != null && token.equals(p.getPersistentDataContainer().get(tokenKey, PersistentDataType.STRING));
        boolean visit = y.getBoolean("visit", false);
        try {
            p.setGameMode(org.bukkit.GameMode.valueOf(y.getString("gamemode", "SURVIVAL")));
        } catch (IllegalArgumentException e) {
            p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        }
        // inventory: a visit never touched it
        if (!visit) {
            List<ItemStack> incoming = preCapturedIncoming != null
                    ? new ArrayList<>(preCapturedIncoming)
                    : (fromGame ? takeIncoming(p, false) : new ArrayList<>());
            for (String b : y.getStringList("incoming")) {
                ItemStack it = decode(b, p, "a new item");
                if (it != null) incoming.add(it);
                else allRead = false;
            }
            PlayerInventory inv = p.getInventory();
            ItemStack[] contents = new ItemStack[inv.getContents().length];
            ConfigurationSection s = y.getConfigurationSection("inv");
            if (s != null) {
                for (String k : s.getKeys(false)) {
                    int slot;
                    try {
                        slot = Integer.parseInt(k);
                    } catch (NumberFormatException e) {
                        continue;
                    }
                    if (slot < 0 || slot >= contents.length) continue;
                    ItemStack it = decode(s.getString(k, ""), p, "item " + k);
                    if (it != null) contents[slot] = it;
                    else allRead = false;
                }
            }
            inv.setContents(contents);
            p.setItemOnCursor(null);
            inv.setHeldItemSlot(Math.max(0, Math.min(8, y.getInt("held-slot", 0))));
            if (!incoming.isEmpty()) {
                Collection<ItemStack> left = inv.addItem(incoming.toArray(new ItemStack[0])).values();
                if (!left.isEmpty()) owe(p, new ArrayList<>(left));
            }
        }
        dropToken(p);
        // effects: after a cross-world teleport, keep infinite plugin effects (pets, fullbright) that
        // already re-applied on PlayerChangedWorldEvent so they never flicker off for a tick.
        for (PotionEffect e : p.getActivePotionEffects()) {
            if (preserveInfiniteEffects && e.isInfinite() && !keepInfinite) continue;
            p.removePotionEffect(e.getType());
        }
        for (Map<?, ?> m : y.getMapList("effects")) {
            try {
                NamespacedKey key = NamespacedKey.fromString(String.valueOf(m.get("type")));
                PotionEffectType type = key == null ? null
                        : RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).get(key);
                if (type == null) continue;
                p.addPotionEffect(new PotionEffect(type, num(m.get("duration")), num(m.get("amp")),
                        bool(m.get("ambient")), bool(m.get("particles")), bool(m.get("icon"))));
            } catch (Exception e) {
                plugin.getLogger().warning("Could not restore an effect for " + p.getName() + ": " + e);
            }
        }
        // stats
        p.setHealth(Math.max(0.5, Math.min(maxHealth(p), y.getDouble("health", 20))));
        p.setFoodLevel(y.getInt("food", 20));
        p.setSaturation((float) y.getDouble("saturation", 5));
        p.setExhaustion((float) y.getDouble("exhaustion", 0));
        p.setLevel(y.getInt("level", 0));
        p.setExp((float) Math.max(0, Math.min(0.9999, y.getDouble("exp", 0))));
        p.setTotalExperience(y.getInt("total-exp", 0));
        p.setFireTicks(y.getInt("fire", 0));
        p.setFallDistance((float) y.getDouble("fall", 0));
        p.setWalkSpeed((float) y.getDouble("walk-speed", 0.2));
        p.setFlySpeed((float) y.getDouble("fly-speed", 0.1));
        boolean allow = y.getBoolean("allow-flight", false) || p.getGameMode() == org.bukkit.GameMode.CREATIVE
                || p.getGameMode() == org.bukkit.GameMode.SPECTATOR;
        p.setAllowFlight(allow);
        p.setFlying(allow && y.getBoolean("flying", false));
        return allRead;
    }

    // ---------------------------------------------------------------- items that arrived during a game

    /** Items in the inventory (armour, offhand and cursor too) that are neither game items nor other plugins' buttons. */
    private List<ItemStack> takeIncoming(Player p, boolean remove) {
        List<ItemStack> out = new ArrayList<>();
        PlayerInventory inv = p.getInventory();
        ItemStack[] c = inv.getContents();
        for (int i = 0; i < c.length; i++) {
            if (!carried(c[i])) continue;
            out.add(c[i].clone());
            if (remove) inv.setItem(i, null);
        }
        ItemStack cursor = p.getItemOnCursor();
        if (carried(cursor)) {
            out.add(cursor.clone());
            if (remove) p.setItemOnCursor(null);
        }
        return out;
    }

    private boolean carried(ItemStack it) {
        if (it == null || it.getType().isAir() || it.getAmount() <= 0 || Items.isGameItem(it)) return false;
        if (foreign.isEmpty() || !it.hasItemMeta()) return true;
        for (NamespacedKey k : it.getItemMeta().getPersistentDataContainer().getKeys()) {
            if (foreign.contains(k.toString().toLowerCase(Locale.ROOT))) return false;
        }
        return true;
    }

    /**
     * Keeps items that did not fit (stash/owed/&lt;uuid&gt;.yml) and tells the player. Never drops anything: when
     * the file can't be written (the player may stand in a game world, where nobody can pick items up) the
     * items are held in memory and given once the player is out ({@link #giveOwed}).
     */
    private void owe(Player p, List<ItemStack> items) {
        if (items.isEmpty()) return;
        UUID u = p.getUniqueId();
        int waiting;
        try {
            waiting = appendOwed(u, p.getName(), items);
            plugin.getLogger().info(p.getName() + ": " + items.size()
                    + " item(s) that arrived during a game did not fit, owed in " + owedFile(u).getName());
        } catch (IOException e) {
            List<ItemStack> mem = held.computeIfAbsent(u, k -> new ArrayList<>());
            for (ItemStack it : items) mem.add(it.clone());
            waiting = mem.size();
            plugin.getLogger().severe("Could not write " + items.size() + " item(s) owed to " + p.getName() + ": " + e
                    + ". Holding them until they can be given (Base64 serializeAsBytes for staff: " + encodeAll(items) + ")");
        }
        owedOnline.add(u);
        Msg.send(p, "general.items-waiting", "count", String.valueOf(waiting));
    }

    /** Adds items to a player's owed file; returns how many entries it now holds. Throws when it can't be written. */
    private int appendOwed(UUID u, String name, List<ItemStack> items) throws IOException {
        File f = owedFile(u);
        YamlConfiguration y = f.exists() ? read(f) : new YamlConfiguration();
        if (y == null) {
            // never write over a file that may hold someone's things: set it aside first
            if (!setAside(f, name, "the owed-items file can't be read", false)) throw new IOException("can't set " + f + " aside");
            y = new YamlConfiguration();
        }
        List<String> list = new ArrayList<>(y.getStringList("items"));
        for (ItemStack it : items) list.add(encode(it));
        y.set("v", 1);
        y.set("name", name);
        y.set("items", list);
        if (!owedDir.exists() && !owedDir.mkdirs()) throw new IOException("cannot create " + owedDir);
        write(y, f);
        return list.size();
    }

    /**
     * Gives owed items while there is room. The player must be out of every game: ours ({@code busy}, a stash
     * file, a game world) and other plugins' ({@code join.busy-marks}, or a world outside {@code join.worlds}),
     * else this waits and the 2 s timer tries again. {@code tell}: also say how many still wait.
     */
    public void giveOwed(Player p, boolean tell) {
        UUID u = p.getUniqueId();
        File f = owedFile(u);
        if (!f.exists() && !held.containsKey(u)) {
            owedOnline.remove(u);
            return;
        }
        if (!mayGive(p)) return;
        int given = 0, left = 0;
        List<ItemStack> mem = held.remove(u);
        if (mem != null && !mem.isEmpty()) {
            try {
                appendOwed(u, p.getName(), mem); // the disk works again: they wait in the file like the rest
                plugin.getLogger().info("Wrote " + mem.size() + " held owed item(s) of " + p.getName() + " to " + f.getName());
            } catch (IOException e) {
                given += giveHeld(p, mem); // straight in; what does not fit stays held
                if (!mem.isEmpty()) held.put(u, mem);
                left += mem.size();
            }
        }
        Gave g = f.exists() ? giveFromFile(p, f) : null;
        if (g != null) {
            given += g.given();
            left += g.left();
        }
        if (!held.containsKey(u) && (g == null || !f.exists())) owedOnline.remove(u);
        if (given > 0) Msg.send(p, "general.items-back", "count", String.valueOf(given));
        if (tell && left > 0) Msg.send(p, "general.items-waiting", "count", String.valueOf(left));
    }

    private record Gave(int given, int left) {
    }

    /**
     * Gives what fits from the owed file without ever giving the same items twice or losing them:
     * <ol>
     * <li>the items are added to the inventory (nothing is saved yet; the slots are copied first);</li>
     * <li>the file is rewritten with what did not fit ({@code items}) plus what was just given ({@code giving})
     *     and a new token. If that write fails the inventory is put back as it was: nothing was given;</li>
     * <li>the token goes into the player's own data and the data is saved;</li>
     * <li>only then is {@code giving} removed (or the file deleted when nothing is left).</li>
     * </ol>
     * A {@code giving} still in the file later (the last rewrite failed, or a crash) is settled first: when the
     * player's data carries its token the data holds those items (they are not given again; the data is saved
     * before the entry goes), otherwise the data was never saved with them and they are given again.
     * Returns null when the file can't be read (it is set aside, not retried).
     */
    private Gave giveFromFile(Player p, File f) {
        YamlConfiguration y = read(f);
        if (y == null) {
            setAside(f, p.getName(), "the owed-items file can't be read", false);
            return null;
        }
        List<String> items = new ArrayList<>(y.getStringList("items"));
        boolean dirty = false;
        if (y.contains("giving") || y.contains("giving-token")) {
            String t = y.getString("giving-token");
            if (t != null && t.equals(p.getPersistentDataContainer().get(owedTokenKey, PersistentDataType.STRING))) {
                if (!saveData(p)) return new Gave(0, items.size()); // their data must hold them before the entry goes
            } else {
                List<String> again = y.getStringList("giving");
                items.addAll(again); // their data was never saved with them (a crash): give them again
                if (!again.isEmpty()) plugin.getLogger().info(p.getName() + ": " + again.size()
                        + " owed item(s) of a give cut short by a restart are given again");
            }
            y.set("giving", null);
            y.set("giving-token", null);
            dirty = true;
        }
        List<ItemStack> give = new ArrayList<>();
        boolean bad = false;
        for (String b : items) {
            ItemStack it = decode(b, p, "an owed item");
            if (it == null) bad = true; // the file is copied for staff below, and the item is not retried
            else give.add(it);
        }
        if (bad) {
            setAside(f, p.getName(), "an owed item could not be read", true);
            dirty = true;
        }
        PlayerInventory inv = p.getInventory();
        ItemStack[] before = inv.getStorageContents();
        for (int i = 0; i < before.length; i++) if (before[i] != null) before[i] = before[i].clone();
        List<String> left = new ArrayList<>(), gave = new ArrayList<>();
        try {
            int[] amounts = new int[give.size()];
            for (int i = 0; i < amounts.length; i++) amounts[i] = give.get(i).getAmount();
            Map<Integer, ItemStack> rest = give.isEmpty() ? Map.of() : inv.addItem(give.toArray(new ItemStack[0]));
            for (int i = 0; i < amounts.length; i++) {
                ItemStack r = rest.get(i);
                int restAmount = r == null ? 0 : r.getAmount();
                if (restAmount > 0) left.add(encode(r)); // what did not fit (all of it, or the rest of a stack)
                if (restAmount < amounts[i]) {
                    ItemStack in = give.get(i).clone();
                    in.setAmount(amounts[i] - restAmount);
                    gave.add(encode(in));
                }
            }
        } catch (RuntimeException e) {
            inv.setStorageContents(before);
            plugin.getLogger().severe("Could not give " + p.getName() + " their owed items: " + e + ". Nothing given, trying again");
            return new Gave(0, items.size());
        }
        if (gave.isEmpty()) { // nothing fitted: only a settled give or an unreadable item changes the file
            if (dirty) {
                y.set("items", left);
                if (finishOwed(y, f, left)) p.getPersistentDataContainer().remove(owedTokenKey);
            }
            return new Gave(0, left.size());
        }
        String token = UUID.randomUUID().toString();
        y.set("items", left);
        y.set("giving", gave);
        y.set("giving-token", token);
        try {
            write(y, f);
        } catch (IOException e) {
            inv.setStorageContents(before); // nothing was given: the file on disk still holds everything
            plugin.getLogger().severe("Could not update " + f + ": " + e + ". Nothing given, trying again in 2 s");
            return new Gave(0, items.size());
        }
        p.getPersistentDataContainer().set(owedTokenKey, PersistentDataType.STRING, token);
        if (!saveData(p)) return new Gave(gave.size(), left.size()); // "giving" stays until their data is saved
        y.set("giving", null);
        y.set("giving-token", null);
        if (finishOwed(y, f, left)) p.getPersistentDataContainer().remove(owedTokenKey);
        return new Gave(gave.size(), left.size());
    }

    /** Writes what is still owed, or deletes the file when nothing is. False (logged) when that failed. */
    private boolean finishOwed(YamlConfiguration y, File f, List<String> left) {
        if (left.isEmpty()) {
            if (f.delete() || !f.exists()) return true;
            plugin.getLogger().warning("Could not delete " + f + " (its finished give is settled on the next try)");
            return false;
        }
        try {
            write(y, f);
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not update " + f + ": " + e + " (its finished give is settled on the next try)");
            return false;
        }
    }

    /** Gives held items (no file could keep them) straight into the inventory; what does not fit stays in {@code mem}. */
    private int giveHeld(Player p, List<ItemStack> mem) {
        int given = 0;
        List<ItemStack> rest = new ArrayList<>();
        for (ItemStack it : mem) {
            int amount = it.getAmount();
            int restAmount = 0;
            for (ItemStack r : p.getInventory().addItem(it.clone()).values()) {
                restAmount += r.getAmount();
                rest.add(r);
            }
            if (restAmount < amount) given++;
        }
        mem.clear();
        mem.addAll(rest);
        if (given > 0) saveData(p);
        return given;
    }

    /** Every few seconds: owed items for online players who have room now. */
    public void giveOwedOnline() {
        if (owedOnline.isEmpty()) return;
        for (UUID u : new ArrayList<>(owedOnline)) {
            Player p = Bukkit.getPlayer(u);
            if (p == null) owedOnline.remove(u);
            else giveOwed(p, false);
        }
    }

    /**
     * Plugin disable: owed items only held in memory get one more try at the file, then (if the player is
     * online and out of every game) at their inventory; whatever is still left is logged in full for staff.
     */
    public void shutdown() {
        for (Map.Entry<UUID, List<ItemStack>> e : new ArrayList<>(held.entrySet())) {
            UUID u = e.getKey();
            List<ItemStack> items = e.getValue();
            if (items.isEmpty()) continue;
            Player p = Bukkit.getPlayer(u);
            String name = p != null ? p.getName() : String.valueOf(Bukkit.getOfflinePlayer(u).getName());
            try {
                appendOwed(u, name, items);
                continue;
            } catch (IOException ex) {
                plugin.getLogger().severe("Could not write the held owed items of " + name + ": " + ex);
            }
            if (p != null && mayGive(p)) giveHeld(p, items);
            if (!items.isEmpty()) {
                plugin.getLogger().severe(items.size() + " owed item(s) of " + name + " (" + u + ") could not be kept"
                        + " anywhere. Give them back by hand (Base64 serializeAsBytes): " + encodeAll(items));
            }
        }
        held.clear();
        waiting.clear(); // their files stay (marked elsewhere): restored on the next join or enable
        returnOverrides.clear();
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Teleports a player for the stash (a join, the trip home): clears passengers on the player
     * first (a held pet makes Paper refuse a cross-world teleport), then lets Paper's ServerPlayer.teleport
     * detach any ridden vehicle cleanly (no Boat.getDismountLocationForPassenger side-jump), falling back
     * to explicit leaveVehicle() only if teleport returned false while mounted.
     * True when they are now in the target world.
     */
    public static boolean moveTo(Player p, Location to) {
        if (to == null || to.getWorld() == null) return false;
        if (!p.getPassengers().isEmpty()) p.eject();
        boolean ok = p.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
        if (!ok && p.isInsideVehicle()) {
            p.leaveVehicle();
            ok = p.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
        }
        return ok && to.getWorld().equals(p.getWorld());
    }

    /** True when the 3x3 chunk neighborhood around {@code to} is already loaded in memory. */
    public static boolean chunksLoaded(Location to) {
        if (to == null || to.getWorld() == null) return true;
        World w = to.getWorld();
        int cx = to.getBlockX() >> 4, cz = to.getBlockZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!w.isChunkLoaded(cx + dx, cz + dz)) return false;
            }
        }
        return true;
    }

    /**
     * Asynchronously preloads the 3x3 chunk neighborhood around {@code to} (capped at 2s) so the
     * client streams destination terrain immediately on cross-world exit instead of flashing void/stale view.
     */
    public static CompletableFuture<Void> preloadChunks(Location to) {
        if (to == null || to.getWorld() == null || chunksLoaded(to)) {
            return CompletableFuture.completedFuture(null);
        }
        World w = to.getWorld();
        int cx = to.getBlockX() >> 4, cz = to.getBlockZ() >> 4;
        List<CompletableFuture<?>> loads = new ArrayList<>(9);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!w.isChunkLoaded(cx + dx, cz + dz)) {
                    loads.add(w.getChunkAtAsync(cx + dx, cz + dz, true, true));
                }
            }
        }
        if (loads.isEmpty()) return CompletableFuture.completedFuture(null);
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new))
                .orTimeout(2, TimeUnit.SECONDS)
                .exceptionally(ignored -> null);
    }

    /**
     * Where the player goes back to: where they stand, or, when they ride, glide or fall, the ground below
     * (null over the void or lava = the main spawn), so nobody is put back in mid-air.
     */
    private static Location returnSpot(Player p) {
        Location l = p.getLocation();
        if (!p.isInsideVehicle() && !p.isGliding() && (p.isFlying() || p.getFallDistance() <= 2f)) return l;
        World w = l.getWorld();
        if (w == null) return l;
        for (int y = Math.min(l.getBlockY(), w.getMaxHeight() - 1); y >= w.getMinHeight(); y--) {
            Block b = w.getBlockAt(l.getBlockX(), y, l.getBlockZ());
            if (b.getType() == Material.LAVA) return null;
            if (b.getType() == Material.WATER) return new Location(w, l.getX(), y + 1, l.getZ(), l.getYaw(), l.getPitch());
            if (!b.isPassable()) {
                double top = b.getBoundingBox().getMaxY();
                return new Location(w, l.getX(), top > y ? top : y + 1, l.getZ(), l.getYaw(), l.getPitch());
            }
        }
        return null;
    }

    private void dropToken(Player p) {
        p.getPersistentDataContainer().remove(tokenKey);
    }

    /** Saves the player's own data now; false (logged) when that failed. */
    private boolean saveData(Player p) {
        try {
            p.saveData();
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not save " + p.getName() + "'s data: " + t);
            return false;
        }
    }

    /**
     * A stash file that can't be applied: the player keeps what they have, minus the game's own items (kits, the
     * Leave bed) and the game's state, so nobody walks out of a game in adventure or spectator mode, flying,
     * with game speeds or with a kit.
     */
    private static void leaveGameState(Player p) {
        stripGameItems(p);
        p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setWalkSpeed(0.2f);
        p.setFlySpeed(0.1f);
    }

    /** Removes this plugin's game items (kits, the Leave bed) from the inventory, cursor and 2x2 grid; returns how many stacks. */
    private static int stripGameItems(Player p) {
        int n = 0;
        if (Items.isGameItem(p.getItemOnCursor())) {
            p.setItemOnCursor(null);
            n++;
        }
        PlayerInventory inv = p.getInventory();
        ItemStack[] c = inv.getContents(); // storage, armour and offhand
        for (int i = 0; i < c.length; i++) {
            if (!Items.isGameItem(c[i])) continue;
            inv.setItem(i, null);
            n++;
        }
        Inventory top = p.getOpenInventory().getTopInventory();
        if (top.getType() == InventoryType.CRAFTING) { // the 2x2 grid goes back into the inventory on close
            for (int i = 0; i < top.getSize(); i++) {
                if (!Items.isGameItem(top.getItem(i))) continue;
                top.setItem(i, null);
                n++;
            }
        }
        return n;
    }

    /**
     * The file, or null when it can't be read, is not a stash file of this plugin, or was cut short (a
     * full stash with a token is written with "end" as its last key).
     */
    private static YamlConfiguration read(File f) {
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(f);
        } catch (Exception e) {
            return null;
        }
        if (y.getInt("v", 0) != 1) return null;
        if (y.contains("token") && !y.getBoolean("partial", false) && !y.getBoolean("end", false)) return null;
        return y;
    }

    /**
     * Moves (or, with {@code copy}, copies) a stash file to stash/failed/ for staff, and says so in the log.
     * False when it could not be set aside (logged; the file stays where it is).
     */
    private boolean setAside(File f, String who, String why, boolean copy) {
        File to = new File(failedDir, f.getName().replace(".yml", "") + "-" + System.currentTimeMillis() + ".yml");
        try {
            if (!failedDir.exists() && !failedDir.mkdirs()) throw new IOException("cannot create " + failedDir);
            if (copy) Files.copy(f.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
            else Files.move(f.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().severe("Stash of " + who + ": " + why + ". " + (copy ? "Copied" : "Moved")
                    + " to " + to + " for staff (their things are in that file); nothing was overwritten with it.");
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Stash of " + who + ": " + why + ", and it could not be set aside: " + e);
            return false;
        }
    }

    private static String encode(ItemStack it) {
        return Base64.getEncoder().encodeToString(it.serializeAsBytes());
    }

    /** Items as Base64 for a log line (staff can give them back by hand when no file could keep them). */
    private static String encodeAll(List<ItemStack> items) {
        List<String> out = new ArrayList<>();
        for (ItemStack it : items) {
            try {
                out.add(it.getType().key().asString() + " x" + it.getAmount() + " " + encode(it));
            } catch (RuntimeException e) {
                out.add(it + " (" + e + ")");
            }
        }
        return String.join(", ", out);
    }

    private ItemStack decode(String b64, Player p, String what) {
        try {
            return ItemStack.deserializeBytes(Base64.getDecoder().decode(b64));
        } catch (Exception e) {
            plugin.getLogger().severe("Could not restore " + what + " for " + p.getName() + ": " + e);
            return null;
        }
    }

    private static double maxHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20.0 : a.getValue();
    }

    private static int num(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }

    private static boolean bool(Object o) {
        return o instanceof Boolean b && b;
    }

    private static void writeLocation(YamlConfiguration y, Location l) {
        if (l == null || l.getWorld() == null) return;
        y.set("loc.world", l.getWorld().getName());
        y.set("loc.x", l.getX());
        y.set("loc.y", l.getY());
        y.set("loc.z", l.getZ());
        y.set("loc.yaw", (double) l.getYaw());
        y.set("loc.pitch", (double) l.getPitch());
    }

    private static Location readLocation(YamlConfiguration y) {
        String wn = y.getString("loc.world");
        World w = wn == null ? null : Bukkit.getWorld(wn);
        if (w == null) return null;
        return new Location(w, y.getDouble("loc.x"), y.getDouble("loc.y"), y.getDouble("loc.z"),
                (float) y.getDouble("loc.yaw"), (float) y.getDouble("loc.pitch"));
    }

    /** Where players go when their saved location is gone: the main world's spawn, centered on its block (like PetsLevels). */
    public static Location fallback() {
        Location at = Bukkit.getWorlds().get(0).getSpawnLocation().clone();
        at.setX(Math.floor(at.getX()) + 0.5);
        at.setZ(Math.floor(at.getZ()) + 0.5);
        return at;
    }

    /** Writes to a temp file, flushes it to the disk, then moves it over the real one (never half a file). */
    private static void write(YamlConfiguration y, File f) throws IOException {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        ByteBuffer data = ByteBuffer.wrap(y.saveToString().getBytes(StandardCharsets.UTF_8));
        try (FileChannel ch = FileChannel.open(tmp.toPath(), StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            while (data.hasRemaining()) ch.write(data);
            ch.force(true);
        }
        try {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
