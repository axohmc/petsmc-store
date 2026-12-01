package net.petsmc.xmas.core;

import org.bukkit.plugin.java.JavaPlugin;

/** Wires the static core helpers to the plugin (called once from XmasGames.onEnable). */
public final class CoreInit {

    private CoreInit() {
    }

    public static void init(JavaPlugin plugin) {
        Sfx.init(plugin);
        Rewards.init(plugin);
        Items.init(plugin);
        Fx.init(plugin);
        Timers.init(plugin);
        WorldUtil.init(plugin.getLogger());
    }

    public static void wireStash(PlayerStash stash, GameManager games) {
        stash.setXmasWorldTest(games::isXmasWorld);
    }
}
