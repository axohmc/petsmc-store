package net.petsmc.xmas.core;

import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * plugins/XmasGames/stats.yml: per player uuid and game, {@code plays}, {@code wins} and
 * {@code best-ms} (lower is better), plus a {@code name} cache. Saved every minute and on disable.
 */
public final class Stats {

    public static final String PLAYS = "plays";
    public static final String WINS = "wins";
    public static final String BEST_MS = "best-ms";

    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration data;
    private boolean dirty;

    public Stats(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    /** One leaderboard row. */
    public record Entry(UUID uuid, String name, long value) {
    }

    private void touchName(OfflinePlayer p) {
        String n = p.getName();
        if (n != null && !n.equals(data.getString(p.getUniqueId() + ".name"))) {
            data.set(p.getUniqueId() + ".name", n);
            dirty = true;
        }
    }

    private String path(UUID u, String game, String field) {
        return u + "." + game + "." + field;
    }

    /** True when {@code field} is a timed stat (e.g. "best-ms", "best-ms-v5", "best-ms.pines"): lower is better. */
    public static boolean isTimeField(String field) {
        return field != null && field.startsWith(BEST_MS);
    }

    /** A stat value (0 if none; best-ms* fields are -1 if none). */
    public long get(UUID u, String game, String field) {
        return data.getLong(path(u, game, field), isTimeField(field) ? -1L : 0L);
    }

    /** Adds {@code amount} to a counter stat. */
    public void add(Player p, String game, String field, long amount) {
        touchName(p);
        String k = path(p.getUniqueId(), game, field);
        data.set(k, data.getLong(k, 0) + amount);
        dirty = true;
    }

    /** Sets a stat to {@code value}. */
    public void set(Player p, String game, String field, long value) {
        touchName(p);
        data.set(path(p.getUniqueId(), game, field), value);
        dirty = true;
    }

    /** Removes a stat or a whole group of stats (e.g. "canes-claims"). */
    public void clear(UUID u, String game, String field) {
        String k = path(u, game, field);
        if (!data.contains(k)) return;
        data.set(k, null);
        dirty = true;
    }

    public void addPlay(Player p, String game) {
        add(p, game, PLAYS, 1);
    }

    public void addWin(Player p, String game) {
        add(p, game, WINS, 1);
    }

    /** Best time in ms for the default {@link #BEST_MS} field, or -1. */
    public long best(UUID u, String game) {
        return get(u, game, BEST_MS);
    }

    /** Best time in ms for a specific {@code best-ms*} field, or -1. */
    public long best(UUID u, String game, String field) {
        return get(u, game, field);
    }

    /** Records a finish time in the default {@link #BEST_MS} field; true when it is a new personal best. */
    public boolean recordBest(Player p, String game, long ms) {
        return recordBest(p, game, BEST_MS, ms);
    }

    /** Records a finish time in a specific {@code best-ms*} field; true when it is a new personal best. */
    public boolean recordBest(Player p, String game, String field, long ms) {
        touchName(p);
        long old = get(p.getUniqueId(), game, field);
        if (old < 0 || ms < old) {
            data.set(path(p.getUniqueId(), game, field), ms);
            dirty = true;
            return true;
        }
        return false;
    }

    /** Top n for a game and field (any best-ms* field ascending, counters descending). */
    public List<Entry> top(String game, String field, int n) {
        List<Entry> out = new ArrayList<>();
        boolean asc = isTimeField(field);
        for (String key : data.getKeys(false)) {
            ConfigurationSection s = data.getConfigurationSection(key);
            if (s == null || !s.contains(game + "." + field)) continue;
            long v = s.getLong(game + "." + field);
            if (asc && v < 0) continue;
            if (!asc && v <= 0) continue;
            UUID u;
            try {
                u = UUID.fromString(key);
            } catch (IllegalArgumentException e) {
                continue;
            }
            out.add(new Entry(u, s.getString("name", key.substring(0, 8)), v));
        }
        Comparator<Entry> c = Comparator.comparingLong(Entry::value);
        out.sort(asc ? c : c.reversed());
        return out.size() > n ? new ArrayList<>(out.subList(0, n)) : out;
    }

    /** Finds a uuid by cached name (case-insensitive), or null. */
    public UUID findByName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String key : data.getKeys(false)) {
            String cached = data.getString(key + ".name");
            if (cached != null && cached.toLowerCase(Locale.ROOT).equals(n)) {
                try {
                    return UUID.fromString(key);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return null;
    }

    /** Cached name for a uuid, or null. */
    public String nameOf(UUID u) {
        return data.getString(u + ".name");
    }

    /** Writes stats.yml if anything changed. */
    public void save() {
        if (!dirty) return;
        try {
            data.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save stats.yml: " + e);
        }
    }
}
