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
import net.petsmc.xmas.core.CoreInit;
import net.petsmc.xmas.npc.SantaNpc;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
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
        menu.start();
        npc.start();
        stash.restoreOnline();
        Bukkit.getScheduler().runTaskLater(this, () -> Bukkit.getOnlinePlayers().forEach(Rewards::payOwed), 40L);
        Bukkit.getScheduler().runTaskTimer(this, stats::save, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(this, worldListener::sweep, 40L, 40L);
        getLogger().info("Christmas Games enabled with " + games.modes().size() + " game(s).");
    }

    @Override
    public void onDisable() {
        if (npc != null) npc.stop();
        if (menu != null) menu.stop();
        if (games != null) games.disableAll();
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
