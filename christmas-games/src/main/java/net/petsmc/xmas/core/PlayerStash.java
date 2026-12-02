package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Crash-safe player state stash: plugins/XmasGames/stash/&lt;uuid&gt;.yml.
 * <p>{@link #save} writes inventory (Base64 {@code serializeAsBytes}), armour, offhand, xp, level,
 * health, food, saturation, game mode, location, potion effects, flight, speeds, fire ticks and
 * fall distance to disk <b>before</b> anything is cleared. The ender chest is never touched.
 * <p>A stash file that still exists when the player joins (crash, or quit mid-game) is restored
 * the next tick. On quit mid-game, everything except the location is restored immediately so the
 * player's own data saves with it; the file then only keeps the return location.
 */
public final class PlayerStash {

    private final JavaPlugin plugin;
    private final File dir;
    private Predicate<World> xmasWorld = w -> false;

    public PlayerStash(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "stash");
        if (!dir.exists() && !dir.mkdirs()) plugin.getLogger().warning("Could not create " + dir);
    }

    void setXmasWorldTest(Predicate<World> test) {
        this.xmasWorld = test;
    }

    private File file(UUID u) {
        return new File(dir, u + ".yml");
    }

    /** True when a stash file exists for this player (they are in a game, or a restore is pending). */
    public boolean has(Player p) {
        return file(p.getUniqueId()).exists();
    }

    // ---------------------------------------------------------------- save / prepare

    /**
     * Saves the player's state to disk. Returns false (and changes nothing) if a stash already
     * exists or the file cannot be written.
     */
    public boolean save(Player p) {
        File f = file(p.getUniqueId());
        if (f.exists()) return false;
        p.closeInventory(); // puts the cursor item back into the inventory
        YamlConfiguration y = new YamlConfiguration();
        y.set("v", 1);
        y.set("name", p.getName());
        y.set("partial", false);
        y.set("saved-at", System.currentTimeMillis());
        writeLocation(y, p.getLocation());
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
            effects.add(Map.of("type", e.getType().key().asString(), "duration", e.getDuration(),
                    "amp", e.getAmplifier(), "ambient", e.isAmbient(), "particles", e.hasParticles(),
                    "icon", e.hasIcon()));
        }
        y.set("effects", effects);
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType().isAir() || it.getAmount() <= 0) continue;
            y.set("inv." + i, Base64.getEncoder().encodeToString(it.serializeAsBytes()));
        }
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
     * teleports to {@code at} (null = stay). False when the stash could not be saved (nothing changed).
     */
    public boolean prepare(Player p, Location at, org.bukkit.GameMode gm) {
        if (!save(p)) return false;
        clear(p, gm);
        if (at != null) p.teleport(at);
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

    // ---------------------------------------------------------------- restore

    /**
     * Puts everything back, teleports to the saved location (if {@code teleport}) and deletes the
     * file. Returns false if there was no stash (safe to call twice).
     */
    public boolean restore(Player p, boolean teleport) {
        File f = file(p.getUniqueId());
        if (!f.exists()) return false;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        if (!y.getBoolean("partial", false)) applyState(p, y);
        Location back = readLocation(y);
        if (!f.delete()) plugin.getLogger().warning("Could not delete stash " + f);
        // never send anyone back INTO a game world (they would be refused there, or stranded): only
        // bypassed admins who were standing in one go back to it
        if (back != null && xmasWorld.test(back.getWorld()) && !p.hasPermission("xmas.bypass")) back = null;
        if (teleport) p.teleport(back != null ? back : fallback());
        return true;
    }

    /** Restore everything except the location (quit mid-game); the file keeps only the location. */
    public void restoreOnQuit(Player p) {
        File f = file(p.getUniqueId());
        if (!f.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        if (y.getBoolean("partial", false)) return;
        applyState(p, y);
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
     * Called the tick after a player joins: restores a pending stash (full or location-only) and
     * moves them out of any xmas world.
     */
    public void handleJoin(Player p) {
        if (!p.isOnline()) return;
        if (file(p.getUniqueId()).exists()) {
            plugin.getLogger().info("Restoring stashed state for " + p.getName());
            restore(p, true);
        }
        if (xmasWorld.test(p.getWorld())) p.teleport(fallback());
    }

    /** Restores every online player with a stash file (plugin reload). */
    public void restoreOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) handleJoin(p);
    }

    private void applyState(Player p, YamlConfiguration y) {
        p.closeInventory();
        try {
            p.setGameMode(org.bukkit.GameMode.valueOf(y.getString("gamemode", "SURVIVAL")));
        } catch (IllegalArgumentException e) {
            p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        }
        // inventory
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = new ItemStack[inv.getContents().length];
        ConfigurationSection s = y.getConfigurationSection("inv");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                try {
                    int slot = Integer.parseInt(k);
                    if (slot < 0 || slot >= contents.length) continue;
                    contents[slot] = ItemStack.deserializeBytes(Base64.getDecoder().decode(s.getString(k, "")));
                } catch (Exception e) {
                    plugin.getLogger().severe("Could not restore item " + k + " for " + p.getName() + ": " + e);
                }
            }
        }
        inv.setContents(contents);
        p.setItemOnCursor(null);
        inv.setHeldItemSlot(Math.max(0, Math.min(8, y.getInt("held-slot", 0))));
        // effects
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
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
    }

    // ---------------------------------------------------------------- helpers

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

    /** Where players go when their saved location is gone: the main world's spawn. */
    public static Location fallback() {
        return Bukkit.getWorlds().get(0).getSpawnLocation();
    }

    private static void write(YamlConfiguration y, File f) throws IOException {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        y.save(tmp);
        try {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
