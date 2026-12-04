package net.petsmc.xmas.core;

import net.petsmc.xmas.XmasGames;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Optional zero-dependency bridge to PetsHotbar so the Backpack item in hotbar slot 9 appears
 * immediately in game lobbies and solo games, and hides cleanly during active multiplayer matches.
 */
public final class HotbarHook {

    /** PetsHotbar's non-persistent player metadata key for temporarily hiding the Backpack. */
    public static final String HIDE_BACKPACK = "petshotbar.hide-backpack";
    private static final NamespacedKey BACKPACK_KEY = new NamespacedKey("petshotbar", "backpack");

    private HotbarHook() {
    }

    /** True if this item is the PetsHotbar Backpack button. */
    public static boolean isBackpackItem(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(BACKPACK_KEY);
    }

    /** Allows the Backpack item for this player and asks PetsHotbar to refresh slot 9 right away. */
    public static void allowBackpack(Player p) {
        if (p == null) return;
        XmasGames x = XmasGames.get();
        if (x != null) p.removeMetadata(HIDE_BACKPACK, x);
        recheck(p);
    }

    /** Temporarily hides the Backpack item during an active multiplayer match. */
    @SuppressWarnings("deprecation")
    public static void hideBackpack(Player p) {
        if (p == null) return;
        XmasGames x = XmasGames.get();
        if (x != null) p.setMetadata(HIDE_BACKPACK, new FixedMetadataValue(x, true));
        // Also clear any live Backpack copy sitting in the player's inventory right now
        for (int i = 0; i < p.getInventory().getSize(); i++) {
            if (isBackpackItem(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
        }
        recheck(p);
    }

    /** Calls PetsHotbar.recheck(player) via reflection (safe no-op if PetsHotbar is absent). */
    public static void recheck(Player p) {
        if (p == null || !p.isOnline()) return;
        Plugin hb = Bukkit.getPluginManager().getPlugin("PetsHotbar");
        if (hb == null || !hb.isEnabled()) return;
        try {
            Method m = hb.getClass().getMethod("recheck", Player.class);
            m.invoke(null, p);
        } catch (Throwable ignored) {
            // Older or absent PetsHotbar: its periodic check will still refresh slot 9
        }
    }
}
