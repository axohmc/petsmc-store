package net.petsmc.xmas;

import net.petsmc.xmas.build.BuildQueue;
import net.petsmc.xmas.core.GameManager;
import net.petsmc.xmas.core.GameWorldListener;
import net.petsmc.xmas.core.Maps;
import net.petsmc.xmas.core.Menu;
import net.petsmc.xmas.core.Msg;
import net.petsmc.xmas.core.PlayerStash;
import net.petsmc.xmas.core.Resources;
import net.petsmc.xmas.core.Rewards;
import net.petsmc.xmas.core.Stats;
import net.petsmc.xmas.core.XmasCommand;
import net.petsmc.xmas.core.XmasPlaceholders;
import net.petsmc.xmas.core.CoreInit;
import net.petsmc.xmas.core.VoidGenerator;
import net.petsmc.xmas.npc.SantaNpc;
import org.bukkit.Bukkit;
import org.bukkit.block.Biome;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Christmas Games: TNT Run, Spleef, Chimney Drop and Santa's Sneak, each in its own void world
 * with a map built by code. Loads config/messages, registers the games from GameRegistry,
 * the /xmas command and the listeners.
 */
public final class XmasGames extends JavaPlugin {

    private static XmasGames instance;

    private GameManager games;
    private PlayerStash stash;
    private Stats stats;
    private Maps maps;
    private GameWorldListener worldListener;
    private Menu menu;
    private SantaNpc npc;
    private Object placeholders;

    /** The running plugin instance. */
    public static XmasGames get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        Resources.sync(this, "config.yml");
        Resources.sync(this, "messages.yml");
        saveDefaultConfig();
        reloadConfig();
        Msg.load(this);
        CoreInit.init(this);
        stash = new PlayerStash(this);
        stats = new Stats(this);
        maps = new Maps(this);
        games = new GameManager(this);
        games.refreshWorldNames();
        CoreInit.wireStash(stash, games);
        BuildQueue.init(this, games::isXmasWorld,
                getConfig().getInt("build.blocks-per-tick", 60_000),
                getConfig().getInt("build.max-ms-per-tick", 10),
                getConfig().getBoolean("build.log-progress", true));
        worldListener = new GameWorldListener(this);
        menu = new Menu(this);
        Bukkit.getPluginManager().registerEvents(games, this);
        Bukkit.getPluginManager().registerEvents(worldListener, this);
        Bukkit.getPluginManager().registerEvents(menu, this);
        npc = new SantaNpc(this);
        Bukkit.getPluginManager().registerEvents(npc, this);
        XmasCommand cmd = new XmasCommand(this);
        PluginCommand pc = getCommand("xmas");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        } else {
            getLogger().severe("Command xmas missing from plugin.yml");
        }
        games.loadRegistry();
        games.enableAll();
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                placeholders = XmasPlaceholders.registerExpansion(this);
                getLogger().info("Registered PlaceholderAPI expansion (%xmasgames_*%).");
            } catch (Throwable t) {
                getLogger().warning("Could not register PlaceholderAPI expansion: " + t);
            }
        }
        menu.start();
        npc.start();
        stash.restoreOnline();
        Bukkit.getScheduler().runTaskLater(this, () -> Bukkit.getOnlinePlayers().forEach(Rewards::payOwed), 40L);
        Bukkit.getScheduler().runTaskTimer(this, stats::save, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(this, worldListener::sweep, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(this, stash::giveOwedOnline, 50L, 40L);
        Bukkit.getScheduler().runTaskTimer(this, stash::restoreWaiting, 5L, 5L); // stashes another plugin's game held
        getLogger().info("Christmas Games enabled with " + games.modes().size() + " game(s).");
    }

    /**
     * A void generator for the game worlds when something else loads them by name (bukkit.yml
     * {@code worlds.<name>.generator: XmasGames}, or a world manager set to this generator), so they never
     * get normal terrain round the maps.
     */
    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return new VoidGenerator(Biome.SNOWY_PLAINS);
    }

    /**
     * For other plugins (reflection, the way PetsPit asks its peers): false while this plugin holds the
     * player's things (in a game, on a visit, or a restore pending), so they don't stash them again.
     */
    public boolean allowsExternalInventory(Player p) {
        return p == null || games == null || stash == null
                || !(games.isInGame(p) || games.isVisiting(p) || stash.has(p));
    }

    @Override
    public void onDisable() {
        if (placeholders != null) {
            try {
                XmasPlaceholders.unregisterExpansion(placeholders);
            } catch (Throwable ignored) {
            }
            placeholders = null;
        }
        if (npc != null) npc.stop();
        if (menu != null) menu.stop();
        if (games != null) games.disableAll();
        if (stash != null) stash.shutdown(); // owed items only held in memory (a disk error): one more try
        BuildQueue.shutdown();
        if (stats != null) stats.save();
        Bukkit.getScheduler().cancelTasks(this);
        instance = null;
    }

    /** /xmas reload: config, messages, throttling and every game's reload(). */
    public void reloadAll() {
        reloadConfig();
        Msg.load(this);
        games.refreshWorldNames();
        stash.reload();
        worldListener.reload();
        BuildQueue.configure(getConfig().getInt("build.blocks-per-tick", 60_000),
                getConfig().getInt("build.max-ms-per-tick", 10),
                getConfig().getBoolean("build.log-progress", true));
        games.reloadAll();
        npc.reload();
    }

    public GameManager games() {
        return games;
    }

    public PlayerStash stash() {
        return stash;
    }

    public Stats stats() {
        return stats;
    }

    public Maps maps() {
        return maps;
    }

    public GameWorldListener worldListener() {
        return worldListener;
    }

    public Menu menu() {
        return menu;
    }

    /** The Santa NPC (/xmas npc). */
    public SantaNpc npc() {
        return npc;
    }
}
