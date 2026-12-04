package net.petsmc.xmas.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Random;

/**
 * Visual effects. Fireworks spawned here are tagged "safe": {@link GameWorldListener} cancels
 * any damage they would do, in every world.
 */
public final class Fx {

    private static Plugin plugin;
    private static NamespacedKey safeKey;

    /** Christmas firework colours: red, green, gold, ice, white. */
    public static final List<Color> COLOURS = List.of(
            Color.fromRGB(0xE23C3C), Color.fromRGB(0x3FBF5F), Color.fromRGB(0xF2C14E),
            Color.fromRGB(0x9ED8F5), Color.WHITE);

    private Fx() {
    }

    static void init(Plugin p) {
        plugin = p;
        safeKey = new NamespacedKey(p, "safe_firework");
    }

    /** True for fireworks spawned by this plugin (harmless). */
    public static boolean isSafe(Entity e) {
        return e instanceof Firework && safeKey != null
                && e.getPersistentDataContainer().has(safeKey, PersistentDataType.BYTE);
    }

    /** One harmless firework at a location (power 0-2; 0 bursts almost at once). */
    public static Firework firework(Location at, FireworkEffect effect, int power) {
        if (at == null || at.getWorld() == null) return null;
        return at.getWorld().spawn(at, Firework.class, fw -> {
            fw.getPersistentDataContainer().set(safeKey, PersistentDataType.BYTE, (byte) 1);
            FireworkMeta m = fw.getFireworkMeta();
            m.clearEffects();
            m.addEffect(effect);
            m.setPower(Math.max(0, Math.min(3, power)));
            fw.setFireworkMeta(m);
        });
    }

    /** A random festive firework effect. */
    public static FireworkEffect randomEffect(Random r) {
        FireworkEffect.Type[] types = {FireworkEffect.Type.BALL, FireworkEffect.Type.BALL_LARGE,
                FireworkEffect.Type.STAR, FireworkEffect.Type.BURST};
        Color a = COLOURS.get(r.nextInt(COLOURS.size())), b = COLOURS.get(r.nextInt(COLOURS.size()));
        return FireworkEffect.builder().with(types[r.nextInt(types.length)]).withColor(a, b)
                .withFade(Color.WHITE).trail(r.nextBoolean()).flicker(r.nextBoolean()).build();
    }

    /**
     * A celebration: {@code bursts} harmless fireworks around {@code center} over about
     * {@code bursts * 6} ticks, within {@code spread} blocks.
     */
    public static void celebrate(Location center, int bursts, double spread) {
        if (plugin == null || center == null) return;
        Random r = new Random();
        for (int i = 0; i < bursts; i++) {
            long delay = i * 6L;
            Location l = center.clone().add((r.nextDouble() - 0.5) * 2 * spread, 1 + r.nextDouble() * 2,
                    (r.nextDouble() - 0.5) * 2 * spread);
            Bukkit.getScheduler().runTaskLater(plugin, () -> firework(l, randomEffect(r), 1), delay);
        }
    }
}
