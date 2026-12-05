package net.petsmc.xmas.core;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.petsmc.xmas.XmasGames;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Optional PlaceholderAPI expansion ({@code %xmasgames_*%}) powering the PetsMC TAB minigames sidebar
 * (consistent with PetsLevels and PetsPit sidebars). Loaded only when PlaceholderAPI is installed.
 */
public final class XmasPlaceholders extends PlaceholderExpansion {

    private final XmasGames plugin;

    private XmasPlaceholders(XmasGames plugin) {
        this.plugin = plugin;
    }

    /** Registers the expansion and returns it (caller stores as Object to avoid hard classloading when PAPI is absent). */
    public static Object registerExpansion(XmasGames plugin) {
        XmasPlaceholders exp = new XmasPlaceholders(plugin);
        exp.register();
        return exp;
    }

    /** Unregisters a previously registered expansion safely. */
    public static void unregisterExpansion(Object handle) {
        if (handle instanceof XmasPlaceholders exp) {
            exp.unregister();
        }
    }

    @Override
    public @NotNull String getIdentifier() {
        return "xmasgames";
    }

    @Override
    public @NotNull String getAuthor() {
        return "PetsMC";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onPlaceholderRequest(Player p, @NotNull String params) {
        if (p == null || plugin.games() == null) return "";
        GameMode mode = plugin.games().modeOf(p);
        boolean inGame = mode != null;
        if ("in_game".equalsIgnoreCase(params)) {
            return inGame ? "true" : "false";
        }
        if (!inGame) return "";
        String plainName = Msg.plain(GameManager.gameName(mode.id()));
        SidebarInfo info = mode.sidebarInfo(p);
        if (info == null) info = SidebarInfo.EMPTY;
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "game" -> plainName;
            case "game_upper" -> plainName.toUpperCase(Locale.ROOT);
            case "game_id" -> mode.id();
            case "status" -> info.status();
            case "detail_label" -> info.detailLabel();
            case "detail_value" -> info.detailValue();
            case "stat_label" -> info.statLabel();
            case "stat_value" -> info.statValue();
            case "time" -> info.time();
            default -> "";
        };
    }
}
