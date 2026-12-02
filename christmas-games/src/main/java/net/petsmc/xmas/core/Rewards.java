package net.petsmc.xmas.core;

import net.petsmc.xmas.XmasGames;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

/**
 * Console-command rewards from config.yml: {@code rewards.enabled} (default false) and
 * {@code rewards.<game>.<win|play|complete>} lists with {@code %player%}.
 * <p>A reward earned while the player is still in a game (or has a stash waiting) is <b>owed</b>,
 * not run: the stash restore would wipe items or XP it gave. Owed rewards are kept in stats.yml
 * ({@code <uuid>.<game>.reward-owed-<kind>}) and paid by {@link #payOwed} a tick after the
 * player's things are back (BaseGame.leave), or shortly after their next join (quit / server stop).
 */
public final class Rewards {

    public static final String WIN = "win";
    public static final String PLAY = "play";
    public static final String COMPLETE = "complete";

    private static final List<String> KINDS = List.of(WIN, PLAY, COMPLETE);
    private static final String OWED = "reward-owed-";
    /** Chimney Drop's own owed counter from before the core owed rewards (paid as "complete"). */
    private static final String LEGACY_OWED = "reward-owed";
    /** At most this many of one reward are paid at once (a stuck counter can't flood the console). */
    private static final int MAX_PAY = 5;

    private static JavaPlugin plugin;

    private Rewards() {
    }

    static void init(JavaPlugin p) {
        plugin = p;
    }

    private static boolean enabled() {
        return plugin != null && plugin.getConfig().getBoolean("rewards.enabled", false);
    }

    /**
     * Gives the reward commands for a game and kind ("win" | "play" | "complete"), if enabled: now
     * when the player is out of every game, else owed until their own things are back.
     */
    public static void give(String game, String kind, Player p) {
        if (p == null || !enabled()) return;
        if (plugin.getConfig().getStringList("rewards." + game + "." + kind).isEmpty()) return;
        XmasGames x = XmasGames.get();
        if (x != null && (!p.isOnline() || x.games().isInGame(p) || x.stash().has(p))) {
            x.stats().add(p, game, OWED + kind, 1);
            return;
        }
        run(game, kind, p);
    }

    /** Pays every reward owed to this player, if they are online and out of every game. */
    public static void payOwed(Player p) {
        XmasGames x = XmasGames.get();
        if (x == null || p == null || !p.isOnline() || x.games().isInGame(p) || x.stash().has(p)) return;
        for (GameMode m : x.games().modes()) {
            for (String kind : KINDS) pay(x, p, m.id(), OWED + kind, kind);
            pay(x, p, m.id(), LEGACY_OWED, COMPLETE);
        }
    }

    private static void pay(XmasGames x, Player p, String game, String field, String kind) {
        long n = x.stats().get(p.getUniqueId(), game, field);
        if (n <= 0) return;
        x.stats().add(p, game, field, -n);
        if (!enabled()) return; // switched off since: the owed rewards lapse
        for (long i = 0; i < Math.min(n, MAX_PAY); i++) run(game, kind, p);
    }

    private static void run(String game, String kind, Player p) {
        for (String c : plugin.getConfig().getStringList("rewards." + game + "." + kind)) {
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
