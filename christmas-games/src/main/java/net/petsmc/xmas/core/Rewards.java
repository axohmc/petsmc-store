package net.petsmc.xmas.core;

import net.petsmc.xmas.XmasGames;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Rewards from config.yml:
 * <ul>
 *   <li><b>Candy Canes ({@code rewards.candy-canes.*})</b>: live event currency awarded via
 *       {@code pickups give %player% %amount% candy_canes} immediately on Dropper level clears,
 *       PvP kills, PvP match wins, and Ice Skating laps/finishes.</li>
 *   <li><b>Command rewards ({@code rewards.enabled} + {@code rewards.<game>.<win|play|complete>})</b>:
 *       deferred until the player's own inventory and XP are restored (safe for item/XP commands).</li>
 * </ul>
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

    private static boolean candyEnabled() {
        return plugin != null && plugin.getConfig().getBoolean("rewards.candy-canes.enabled", true);
    }

    /** True when live Candy Canes payouts are enabled in config.yml. */
    public static boolean candyCanesEnabled() {
        return candyEnabled();
    }

    private static String candyCommand() {
        return plugin == null ? "pickups give %player% %amount% candy_canes"
                : plugin.getConfig().getString("rewards.candy-canes.command", "pickups give %player% %amount% candy_canes");
    }

    /**
     * Awards Candy Canes immediately (via PetsPickups counter, unaffected by stash restore) and
     * shows a celebratory chat line + chime. Returns the actual amount awarded (0 if none).
     */
    public static int giveCandyCanes(Player p, int amount, String reason) {
        if (p == null || !p.isOnline() || amount <= 0 || !candyEnabled()) return 0;
        String tpl = candyCommand();
        if (tpl == null || tpl.isBlank()) return 0;
        String cmd = tpl.replace("%player%", p.getName())
                .replace("%uuid%", p.getUniqueId().toString())
                .replace("%amount%", String.valueOf(amount));
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        try {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        } catch (Exception e) {
            plugin.getLogger().warning("Candy Canes command failed (" + cmd + "): " + e);
            return 0;
        }
        if (reason != null && !reason.isBlank() && Msg.has("rewards.candy-canes")) {
            Msg.send(p, "rewards.candy-canes", "amount", Msg.num(amount), "reason", reason);
        } else if (Msg.has("rewards.candy-canes-simple")) {
            Msg.send(p, "rewards.candy-canes-simple", "amount", Msg.num(amount));
        }
        Sfx.reward(p);
        return amount;
    }

    // ---------------------------------------------------------------- daily halving (solo games)

    private static final String DAY = "canes-day";
    private static final String CLAIMS = "canes-claims";

    private static boolean dailyEnabled() {
        return plugin != null && plugin.getConfig().getBoolean("rewards.candy-canes.daily.enabled", true);
    }

    private static ZoneId dailyZone() {
        String z = plugin == null ? "UTC" : plugin.getConfig().getString("rewards.candy-canes.daily.timezone", "UTC");
        try {
            return ZoneId.of(z == null || z.isBlank() ? "UTC" : z.trim());
        } catch (Exception e) {
            return ZoneOffset.UTC;
        }
    }

    private static LocalTime dailyResetTime() {
        String t = plugin == null ? "00:00" : plugin.getConfig().getString("rewards.candy-canes.daily.reset-time", "00:00");
        try {
            return LocalTime.parse(t == null ? "00:00" : t.trim());
        } catch (Exception e) {
            return LocalTime.MIDNIGHT;
        }
    }

    /** The Candy Cane day number now: it changes at the reset time in the reset time zone. */
    static long dayNumber(ZonedDateTime now, LocalTime reset) {
        return now.minusSeconds(reset.toSecondOfDay()).toLocalDate().toEpochDay();
    }

    /** Milliseconds until the next daily reset. */
    public static long msUntilDailyReset() {
        ZonedDateTime now = ZonedDateTime.now(dailyZone());
        LocalTime reset = dailyResetTime();
        ZonedDateTime next = now.toLocalDate().atTime(reset).atZone(now.getZone());
        if (!next.isAfter(now)) next = now.toLocalDate().plusDays(1).atTime(reset).atZone(now.getZone());
        return Math.max(0, Duration.between(now, next).toMillis());
    }

    /** {@code base} after {@code claims} earlier claims today: full, then half, then half of that... */
    static int halved(int base, long claims, double factor) {
        if (base <= 0) return 0;
        if (claims <= 0) return base;
        return (int) Math.floor(base * Math.pow(factor, claims));
    }

    /**
     * Solo-game Candy Canes with the daily halving: the first time today a player claims {@code slot}
     * of {@code game} (e.g. "level-3", "lap-1", "finish") pays {@code base}, each further claim half
     * the one before, until the daily reset ({@code rewards.candy-canes.daily.*}).
     * Returns the actual Candy Canes awarded (0 if daily cap reached or disabled).
     */
    public static int giveDailyCandyCanes(Player p, String game, String slot, int base, String reason) {
        if (p == null || base <= 0) return 0;
        XmasGames x = XmasGames.get();
        if (!dailyEnabled() || x == null || !candyEnabled()) {
            return giveCandyCanes(p, base, reason);
        }
        UUID u = p.getUniqueId();
        long day = dayNumber(ZonedDateTime.now(dailyZone()), dailyResetTime());
        if (x.stats().get(u, game, DAY) != day) {
            x.stats().clear(u, game, CLAIMS);
            x.stats().set(p, game, DAY, day);
        }
        String field = CLAIMS + "." + slot;
        long claims = x.stats().get(u, game, field);
        x.stats().add(p, game, field, 1);
        double factor = Math.max(0.0, Math.min(1.0, plugin.getConfig().getDouble("rewards.candy-canes.daily.factor", 0.5)));
        int amount = halved(base, claims, factor);
        String base0 = reason == null ? "" : reason;
        String reset = Msg.time(msUntilDailyReset());
        if (amount > 0) {
            String shown = base0;
            if (claims > 0 && Msg.has("rewards.candy-canes-daily")) {
                shown = base0 + Msg.raw("rewards.candy-canes-daily")
                        .replace("<nth>", ordinal(claims + 1))
                        .replace("<reset>", reset);
            }
            return giveCandyCanes(p, amount, shown);
        } else if (Msg.has("rewards.candy-canes-none")) {
            Msg.send(p, "rewards.candy-canes-none", "reason", base0, "reset", reset);
        }
        return 0;
    }

    private static String ordinal(long n) {
        long h = n % 100, t = n % 10;
        String s = (h >= 11 && h <= 13) ? "th" : t == 1 ? "st" : t == 2 ? "nd" : t == 3 ? "rd" : "th";
        return n + s;
    }

    /** Candy Canes for beating Dropper level {@code levelNum} (1-based): 500, 1000, 1500, 2000, 2500... */
    public static int dropperLevelCandyCanes(int levelNum) {
        int step = plugin == null ? 500 : Math.max(0, plugin.getConfig().getInt("rewards.candy-canes.dropper-level-step", 500));
        return Math.max(0, levelNum) * step;
    }

    /** Candy Canes for winning a PvP arena match (scales 500..1000 with player count 2..6+). */
    public static int arenaWinCandyCanes(int roundSize) {
        int min = plugin == null ? 500 : Math.max(0, plugin.getConfig().getInt("rewards.candy-canes.arena-win-min", 500));
        int max = plugin == null ? 1000 : Math.max(min, plugin.getConfig().getInt("rewards.candy-canes.arena-win-max", 1000));
        int extraPlayers = Math.max(0, Math.min(4, roundSize - 2));
        return min + ((max - min) * extraPlayers) / 4;
    }

    /** Candy Canes for eliminating an opponent in a PvP arena (scales 50 -> 75 -> 100 with streak). */
    public static int arenaKillCandyCanes(int killCount) {
        int min = plugin == null ? 50 : Math.max(0, plugin.getConfig().getInt("rewards.candy-canes.arena-kill-min", 50));
        int max = plugin == null ? 100 : Math.max(min, plugin.getConfig().getInt("rewards.candy-canes.arena-kill-max", 100));
        int tier = Math.max(0, Math.min(2, killCount - 1));
        return min + ((max - min) * tier) / 2;
    }

    /** Candy Canes for finishing a lap in Ice Skating. */
    public static int skateLapCandyCanes() {
        return plugin == null ? 150 : Math.max(0, plugin.getConfig().getInt("rewards.candy-canes.skate-lap", 150));
    }

    /** Candy Canes for completing the full Ice Skating circuit. */
    public static int skateFinishCandyCanes() {
        return plugin == null ? 500 : Math.max(0, plugin.getConfig().getInt("rewards.candy-canes.skate-finish", 500));
    }

    /** Bonus Candy Canes for setting a new personal best in Ice Skating. */
    public static int skatePbCandyCanes() {
        return plugin == null ? 150 : Math.max(0, plugin.getConfig().getInt("rewards.candy-canes.skate-pb-bonus", 150));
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
