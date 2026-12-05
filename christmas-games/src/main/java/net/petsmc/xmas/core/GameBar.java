package net.petsmc.xmas.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A PetsMC boss bar for a game's HUD, shown to a set of players.
 * <p>Always uses {@link BossBar.Color#PINK} and {@link BossBar.Overlay#PROGRESS} so PetsMC's custom
 * Gem Shop pink boss bar skin renders consistently with {@code PetsLevels}, and skips redundant
 * title/progress writes to avoid flicker.
 */
public final class GameBar {

    /** PetsMC house boss-bar colour (Gem Shop pink skin, consistent with PetsLevels). */
    public static final BossBar.Color HOUSE_COLOUR = BossBar.Color.PINK;

    private final BossBar bar;
    private final Set<UUID> viewers = new HashSet<>();
    private Component lastName;
    private float lastProgress = -1f;

    public GameBar(Component name) {
        this(name, HOUSE_COLOUR);
    }

    public GameBar(Component name, BossBar.Color colour) {
        Component safe = name == null ? Component.empty() : name;
        bar = BossBar.bossBar(safe, 1f, HOUSE_COLOUR, BossBar.Overlay.PROGRESS);
        lastName = safe;
        lastProgress = 1f;
    }

    /** Text + progress (0..1), updating Adventure only when changed. */
    public void set(Component name, float progress) {
        name(name);
        progress(progress);
    }

    public void name(Component name) {
        Component safe = name == null ? Component.empty() : name;
        if (!Objects.equals(lastName, safe)) {
            lastName = safe;
            bar.name(safe);
        }
    }

    public void progress(float progress) {
        float clamped = Math.max(0f, Math.min(1f, progress));
        if (Float.compare(lastProgress, clamped) != 0) {
            lastProgress = clamped;
            bar.progress(clamped);
        }
    }

    /** Enforces the PetsMC house pink colour so all minigame bars match PetsLevels. */
    public void colour(BossBar.Color c) {
        if (bar.color() != HOUSE_COLOUR) bar.color(HOUSE_COLOUR);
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
