package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Is a player on Bedrock (Geyser + Floodgate)? Geyser drops resource-pack fonts, so a Bedrock player must get the plain
 * /xmas chest: a drawn title would show raw private-use characters. Asks Floodgate's API by reflection (no compile
 * dependency); without Floodgate, a Floodgate-style UUID (most significant bits 0) still counts as Bedrock.
 */
final class Bedrock {

    private static boolean tried;
    private static Object api;
    private static Method isFloodgatePlayer;

    private Bedrock() {
    }

    static boolean is(Player p) {
        if (!tried) {
            tried = true;
            try {
                Plugin fg = Bukkit.getPluginManager().getPlugin("floodgate");
                if (fg != null) {
                    Class<?> c = Class.forName("org.geysermc.floodgate.api.FloodgateApi", true,
                            fg.getClass().getClassLoader());
                    api = c.getMethod("getInstance").invoke(null);
                    isFloodgatePlayer = c.getMethod("isFloodgatePlayer", UUID.class);
                }
            } catch (Throwable ignored) {
                api = null;
                isFloodgatePlayer = null;
            }
        }
        if (isFloodgatePlayer != null) {
            try {
                if (Boolean.TRUE.equals(isFloodgatePlayer.invoke(api, p.getUniqueId()))) return true;
            } catch (Throwable ignored) {
                // fall through to the UUID check
            }
        }
        return p.getUniqueId().getMostSignificantBits() == 0L;
    }
}
