package net.petsmc.xmas.core;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Optional zero-dependency bridge to PetsPickups' live Candy Canes counter via PlaceholderAPI
 * ({@code %petspickups_count_candy_canes%}, backed by PetsPickups' thread-safe in-memory map).
 * Returns {@code -1} when PlaceholderAPI or PetsPickups is not installed so standalone servers omit the footer cleanly.
 */
public final class PickupsHook {

    private static final String PLACEHOLDER = "%petspickups_count_candy_canes%";

    private PickupsHook() {
    }

    /** Returns the player's current Candy Canes count, or {@code -1} if unavailable. */
    public static long candyCanes(Player p) {
        if (p == null || Bukkit.getPluginManager() == null) return -1L;
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return -1L;
        try {
            return PapiBridge.read(p);
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    /** Formats a Candy Canes balance with commas (e.g. {@code "3,200 Candy Canes"}, {@code "1 Candy Cane"}). */
    public static String formatBalance(long count) {
        long safe = Math.max(0L, count);
        return Msg.comma(safe) + (safe == 1L ? " Candy Cane" : " Candy Canes");
    }

    /** Compact fallback when a huge balance would otherwise approach the Close button (e.g. {@code "12.3M Candy Canes"}). */
    public static String formatCompactBalance(long count) {
        long safe = Math.max(0L, count);
        return Msg.num(safe) + (safe == 1L ? " Candy Cane" : " Candy Canes");
    }

    /** Separate class so PlaceholderAPI is never classloaded unless the plugin is enabled. */
    private static final class PapiBridge {
        private static long read(Player p) {
            String raw = PlaceholderAPI.setPlaceholders(p, PLACEHOLDER);
            if (raw == null || raw.isBlank() || raw.contains("%")) return -1L;
            try {
                return Math.max(0L, Long.parseLong(raw.trim()));
            } catch (NumberFormatException ignored) {
                return -1L;
            }
        }
    }
}
