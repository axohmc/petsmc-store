package net.petsmc.xmas.core;

import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Map-version tracking in plugins/XmasGames/maps.yml: which MAP_VERSION of each game is built,
 * in which world (uid) and the built bounds (used to clear the old map before a rebuild).
 * {@link BaseGame} does all of this for you; call these directly only for custom flows.
 */
public final class Maps {

    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    public Maps(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "maps.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    /** The built version for a game, or -1. */
    public int builtVersion(String gameId) {
        return data.getInt(gameId + ".version", -1);
    }

    /** True when the game's map must be (re)built: different version or never built. */
    public boolean needsBuild(String gameId, int version) {
        return builtVersion(gameId) != version;
    }

    /** Like {@link #needsBuild(String, int)}, and also true when the world itself was recreated. */
    public boolean needsBuild(String gameId, int version, World world) {
        if (needsBuild(gameId, version)) return true;
        String uid = data.getString(gameId + ".world-uid");
        return world != null && uid != null && !uid.equals(world.getUID().toString());
    }

    /** Records a finished build. */
    public void markBuilt(String gameId, int version, World world, BoundingBox bounds) {
        data.set(gameId + ".version", version);
        if (world != null) {
            data.set(gameId + ".world", world.getName());
            data.set(gameId + ".world-uid", world.getUID().toString());
        }
        if (bounds != null) {
            data.set(gameId + ".bounds", List.of(bounds.getMinX(), bounds.getMinY(), bounds.getMinZ(),
                    bounds.getMaxX(), bounds.getMaxY(), bounds.getMaxZ()));
        }
        data.set(gameId + ".built-at", System.currentTimeMillis());
        save();
    }

    /** Short form used by games that build by themselves. */
    public void markBuilt(String gameId, int version) {
        markBuilt(gameId, version, null, null);
    }

    /** Forgets the built version (a crash mid-build then rebuilds next start). Bounds are kept. */
    public void invalidate(String gameId) {
        data.set(gameId + ".version", -1);
        save();
    }

    /** Bounds of the last finished build, or null. */
    public BoundingBox bounds(String gameId) {
        List<Double> b = data.getDoubleList(gameId + ".bounds");
        if (b.size() != 6) return null;
        return new BoundingBox(b.get(0), b.get(1), b.get(2), b.get(3), b.get(4), b.get(5));
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save maps.yml: " + e);
        }
    }
}
