package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Optional zero-dependency bridge to PetsMC's {@code GemTip.restyle(ItemStack)} so Java players
 * (including staff in Creative mode, where packet-level {@code PetsTooltips} stands down) always see
 * the exact PetsMC Gem Shop tooltip card on minigame hotbar buttons and menu items.
 * Bedrock players are always skipped so they receive clean native text tooltips.
 */
public final class TipHook {

    private static volatile boolean initialized;
    private static volatile Method restyleMethod;

    private TipHook() {
    }

    private static void init() {
        if (initialized) return;
        initialized = true;
        String[][] candidates = {
                {"PetsTooltips", "net.petsmc.tooltips.GemTip"},
                {"PetsHotbar", "net.petsmc.hotbar.GemTip"}
        };
        for (String[] pair : candidates) {
            try {
                Plugin pl = Bukkit.getPluginManager().getPlugin(pair[0]);
                if (pl == null) continue;
                Class<?> c = Class.forName(pair[1], true, pl.getClass().getClassLoader());
                Method m = c.getMethod("restyle", ItemStack.class);
                restyleMethod = m;
                return;
            } catch (Throwable ignored) {
                // try next candidate
            }
        }
    }

    /** Restyles {@code item} in place for Java viewers; returns {@code item}. Safe no-op on Bedrock or standalone servers. */
    public static ItemStack restyle(ItemStack item, Player viewer) {
        if (item == null || viewer == null || Bedrock.is(viewer)) return item;
        init();
        Method m = restyleMethod;
        if (m != null) {
            try {
                m.invoke(null, item);
            } catch (Throwable ignored) {
                restyleMethod = null;
            }
        }
        return item;
    }
}
