package net.petsmc.xmas.core;

import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDamageEvent;

/**
 * Decides whether a damage event inside a game's world may happen. Everything is cancelled by
 * {@link GameWorldListener} unless the owning game's policy returns true. Return a policy from
 * {@link GameMode#damagePolicy()}.
 */
@FunctionalInterface
public interface DamagePolicy {

    /** @return true to let this damage through (the event is then left as it is) */
    boolean allow(Entity victim, EntityDamageEvent event);

    /** No damage at all (default). */
    DamagePolicy NONE = (v, e) -> false;

    /** All damage allowed (for games that manage health themselves). */
    DamagePolicy ALL = (v, e) -> true;
}
