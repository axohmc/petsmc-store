package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

/**
 * Console-command rewards from config.yml: {@code rewards.enabled} (default false) and
 * {@code rewards.<game>.<win|play|complete>} lists with {@code %player%}.
 */
public final class Rewards {

    public static final String WIN = "win";
    public static final String PLAY = "play";
    public static final String COMPLETE = "complete";

    private static JavaPlugin plugin;

    private Rewards() {
    }

    static void init(JavaPlugin p) {
        plugin = p;
    }

    /** Runs the reward commands for a game and kind ("win" | "play" | "complete"), if enabled. */
    public static void give(String game, String kind, Player p) {
        if (plugin == null || p == null) return;
        if (!plugin.getConfig().getBoolean("rewards.enabled", false)) return;
        List<String> cmds = plugin.getConfig().getStringList("rewards." + game + "." + kind);
        for (String c : cmds) {
            String cmd = c.replace("%player%", p.getName()).replace("%uuid%", p.getUniqueId().toString());
            if (cmd.startsWith("/")) cmd = cmd.substring(1);
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            } catch (Exception e) {
                plugin.getLogger().warning("Reward command failed (" + cmd + "): " + e);
            }
        }
    }
}
