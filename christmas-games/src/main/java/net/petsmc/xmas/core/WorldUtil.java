package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;

import java.util.HashSet;
import java.util.Set;
import java.util.logging.Logger;

/** Creates and configures the void game worlds. */
public final class WorldUtil {

    private static final Set<String> SNOWING = new HashSet<>();
    private static Logger log = Logger.getLogger("XmasGames");

    private WorldUtil() {
    }

    static void init(Logger l) {
        log = l;
    }

    /**
     * Loads or creates a void world: empty generator, {@code biome} everywhere, no structures,
     * game rules for a game world, fixed {@code time}, a long storm when {@code snowing}
     * (snowfall in cold biomes), spawn at (0.5, 100, 0.5). Main thread only.
     */
    public static World voidWorld(String name, Biome biome, long time, boolean snowing) {
        World w = Bukkit.getWorld(name);
        if (w == null) {
            WorldCreator c = new WorldCreator(name)
                    .environment(World.Environment.NORMAL)
                    .generator(new VoidGenerator(biome))
                    .biomeProvider(new VoidGenerator.FixedBiome(biome))
                    .generateStructures(false);
            w = c.createWorld();
            if (w == null) throw new IllegalStateException("Could not create world " + name);
            log.info("Loaded game world " + name);
        } else if (w.getGenerator() == null || !w.getGenerator().getClass().getName().equals(VoidGenerator.class.getName())) {
            // a world manager (Multiverse auto-import) loaded it first: new chunks round the map get normal terrain
            log.warning("Game world " + name + " was already loaded without the XmasGames void generator (a world"
                    + " manager such as Multiverse?). Let only XmasGames load it: in Multiverse, 'mv modify " + name
                    + " set auto-load false' (or remove it there), then restart.");
        }
        applyRules(w, time, snowing);
        w.setSpawnLocation(0, 100, 0);
        return w;
    }

    /** Game rules, time and weather for a game world. */
    public static void applyRules(World w, long time, boolean snowing) {
        rule(w, GameRules.ADVANCE_TIME, false);
        rule(w, GameRules.ADVANCE_WEATHER, false);
        rule(w, GameRules.SPAWN_MOBS, false);
        rule(w, GameRules.SPAWN_MONSTERS, false);
        rule(w, GameRules.SPAWN_PATROLS, false);
        rule(w, GameRules.SPAWN_PHANTOMS, false);
        rule(w, GameRules.SPAWN_WANDERING_TRADERS, false);
        rule(w, GameRules.SPAWN_WARDENS, false);
        rule(w, GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        rule(w, GameRules.TNT_EXPLODES, false);
        rule(w, GameRules.MOB_GRIEFING, false);
        rule(w, GameRules.KEEP_INVENTORY, true);
        rule(w, GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        rule(w, GameRules.SHOW_DEATH_MESSAGES, false);
        rule(w, GameRules.IMMEDIATE_RESPAWN, true);
        rule(w, GameRules.RANDOM_TICK_SPEED, 0);
        rule(w, GameRules.BLOCK_DROPS, false);
        rule(w, GameRules.ENTITY_DROPS, false);
        rule(w, GameRules.MOB_DROPS, false);
        rule(w, GameRules.SPREAD_VINES, false);
        rule(w, GameRules.RAIDS, false);
        rule(w, GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        rule(w, GameRules.SPECTATORS_GENERATE_CHUNKS, true); // spectators/visitors must get chunks sent
        rule(w, GameRules.LOCATOR_BAR, false);
        rule(w, GameRules.NATURAL_HEALTH_REGENERATION, true);
        w.setTime(time);
        if (snowing) {
            SNOWING.add(w.getName());
            w.setStorm(true);
            w.setThundering(false);
            w.setWeatherDuration(Integer.MAX_VALUE / 2);
        } else {
            SNOWING.remove(w.getName());
            w.setStorm(false);
            w.setThundering(false);
            w.setClearWeatherDuration(Integer.MAX_VALUE / 2);
        }
    }

    private static <T> void rule(World w, GameRule<T> rule, T value) {
        try {
            w.setGameRule(rule, value);
        } catch (Throwable t) {
            log.fine("Game rule " + rule + " not set: " + t);
        }
    }

    /** True when this plugin keeps snow falling in the world. */
    public static boolean isSnowing(World w) {
        return w != null && SNOWING.contains(w.getName());
    }

    /** The main world's spawn (where players go when nothing better is known). */
    public static Location mainSpawn() {
        return PlayerStash.fallback();
    }
}
