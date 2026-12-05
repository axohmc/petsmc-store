package net.petsmc.xmas.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Optional zero-dependency bridge to PetsCore's shared {@code ActionBar} coordinator (T-0103).
 * Sends minigame HUD action bars at {@code Priority.EXCLUSIVE} under channel {@code xmasgames:hud}
 * so ambient/feedback bars (quests, tutorial, mining, PetHud) never overwrite or strobe over them.
 * Falls back cleanly to {@link Player#sendActionBar(Component)} when PetsCore is absent.
 */
public final class CoreActionBar {

    public static final String CHANNEL = "xmasgames:hud";
    public static final long DEFAULT_HOLD_MS = 2_500L;

    private static volatile boolean initialized;
    private static volatile boolean available;
    private static Method trySendMethod;
    private static Method tryClearMethod;
    private static Object exclusivePriority;

    private CoreActionBar() {
    }

    private static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Plugin core = Bukkit.getPluginManager().getPlugin("PetsCore");
            if (core == null) return;
            ClassLoader cl = core.getClass().getClassLoader();
            Class<?> api = Class.forName("net.petsmc.core.api.ActionBar", true, cl);
            Class<?> prio = Class.forName("net.petsmc.core.api.ActionBar$Priority", true, cl);
            exclusivePriority = Enum.valueOf(prio.asSubclass(Enum.class), "EXCLUSIVE");
            trySendMethod = api.getMethod("trySend", Player.class, String.class, prio, Component.class, long.class);
            tryClearMethod = api.getMethod("tryClear", Player.class, String.class);
            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
    }

    /** Sends an exclusive minigame action bar line, holding against lower-priority bars for {@code holdMs}. */
    public static void send(Player player, Component text, long holdMs) {
        if (player == null || text == null) return;
        init();
        if (available) {
            try {
                trySendMethod.invoke(null, player, CHANNEL, exclusivePriority, text, Math.max(500L, holdMs));
                return;
            } catch (Throwable ignored) {
                available = false;
            }
        }
        player.sendActionBar(text);
    }

    /** Sends an exclusive minigame action bar line with the default hold window. */
    public static void send(Player player, Component text) {
        send(player, text, DEFAULT_HOLD_MS);
    }

    /** Clears only the minigame action-bar channel so other PetsMC ambient bars resume cleanly. */
    public static void clear(Player player) {
        if (player == null) return;
        init();
        if (available) {
            try {
                tryClearMethod.invoke(null, player, CHANNEL);
                return;
            } catch (Throwable ignored) {
                available = false;
            }
        }
        player.sendActionBar(Component.empty());
    }
}
