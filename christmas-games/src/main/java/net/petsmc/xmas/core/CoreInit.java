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
        stash.setBusyTest(p -> games.isInGame(p) || games.isVisiting(p));
        // another plugin's game (join.busy-marks) or a world outside join.worlds: its own restore would
        // overwrite owed items given there, so they wait
        stash.setElsewhereTest(p -> games.joinRefusal(p) != null);
        // another plugin's game holds them now (join.busy-marks): a stash restore waits until they are out of it
        stash.setHeldByOtherTest(games::heldByOther);
    }
}
