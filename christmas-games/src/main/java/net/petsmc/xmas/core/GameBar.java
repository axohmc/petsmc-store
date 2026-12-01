package net.petsmc.xmas.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A boss bar for a game's main timer, shown to a set of players. Thin wrapper over the
 * Adventure BossBar that remembers who sees it, so {@link #hideAll()} cleans up reliably.
 */
public final class GameBar {

    private final BossBar bar;
    private final Set<UUID> viewers = new HashSet<>();

    public GameBar(Component name, BossBar.Color colour) {
        bar = BossBar.bossBar(name, 1f, colour, BossBar.Overlay.PROGRESS);
    }

    /** Text + progress (0..1). */
    public void set(Component name, float progress) {
        bar.name(name);
        bar.progress(Math.max(0f, Math.min(1f, progress)));
    }

    public void name(Component name) {
        bar.name(name);
    }

    public void progress(float progress) {
        bar.progress(Math.max(0f, Math.min(1f, progress)));
    }

    public void colour(BossBar.Color c) {
        bar.color(c);
    }

    public void show(Player p) {
        if (viewers.add(p.getUniqueId())) p.showBossBar(bar);
    }

    public void hide(Player p) {
        viewers.remove(p.getUniqueId());
        p.hideBossBar(bar);
    }

    public void hideAll() {
        for (UUID u : viewers) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.hideBossBar(bar);
        }
        viewers.clear();
    }

    public BossBar adventure() {
        return bar;
    }
}
