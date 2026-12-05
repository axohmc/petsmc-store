package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Is a player on Bedrock (Geyser + Floodgate)? Geyser drops Java resource-pack fonts and house sounds,
 * so Bedrock players receive the plain /xmas chest, native text tooltips, and vanilla-safe UI sounds.
 * Checks PetsCore's {@code Platform.isBedrock(Player)} first (covers Velocity-side Floodgate, UUID, '.'
 * prefix, and Geyser client brand), falling back to Floodgate's API, UUID MSB 0, and '.' name prefix.
 */
final class Bedrock {

    private static boolean tried;
    private static Method coreIsBedrock;
    private static Object floodgateApi;
    private static Method isFloodgatePlayer;

    private Bedrock() {
    }

    static boolean is(Player p) {
        if (p == null) return false;
        if (!tried) {
            tried = true;
            try {
                Plugin core = Bukkit.getPluginManager().getPlugin("PetsCore");
                if (core != null) {
                    Class<?> plat = Class.forName("net.petsmc.core.platform.Platform", true,
                            core.getClass().getClassLoader());
                    coreIsBedrock = plat.getMethod("isBedrock", Player.class);
                }
            } catch (Throwable ignored) {
                coreIsBedrock = null;
            }
            try {
                Plugin fg = Bukkit.getPluginManager().getPlugin("floodgate");
                if (fg != null) {
                    Class<?> c = Class.forName("org.geysermc.floodgate.api.FloodgateApi", true,
                            fg.getClass().getClassLoader());
                    floodgateApi = c.getMethod("getInstance").invoke(null);
                    isFloodgatePlayer = c.getMethod("isFloodgatePlayer", UUID.class);
                }
            } catch (Throwable ignored) {
                floodgateApi = null;
                isFloodgatePlayer = null;
            }
        }
        if (coreIsBedrock != null) {
            try {
                if (Boolean.TRUE.equals(coreIsBedrock.invoke(null, p))) return true;
            } catch (Throwable ignored) {
                coreIsBedrock = null;
            }
        }
        if (isFloodgatePlayer != null) {
            try {
                if (Boolean.TRUE.equals(isFloodgatePlayer.invoke(floodgateApi, p.getUniqueId()))) return true;
            } catch (Throwable ignored) {
                // fall through
            }
        }
        if (p.getUniqueId().getMostSignificantBits() == 0L) return true;
        String name = p.getName();
        return name != null && name.startsWith(".");
    }
}
