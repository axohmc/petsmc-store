package net.petsmc.xmas.core;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Decides whether a player may break or place a block in a game's world. Default: never
 * (admins with /xmas bypass always can). Return a policy from {@link GameMode#buildPolicy()}.
 * Blocks broken through an allowed break never drop items.
 */
public interface BuildPolicy {

    /** @return true to allow this break (BlockBreakEvent is then left uncancelled) */
    default boolean canBreak(Player p, Block block) {
        return false;
    }

    /** @return true to allow this placement */
    default boolean canPlace(Player p, Block block) {
        return false;
    }

    /** Nothing can be broken or placed (default). */
    BuildPolicy NONE = new BuildPolicy() {
    };

    /** Build from two lambdas. */
    static BuildPolicy of(java.util.function.BiPredicate<Player, Block> canBreak,
                          java.util.function.BiPredicate<Player, Block> canPlace) {
        return new BuildPolicy() {
            @Override
            public boolean canBreak(Player p, Block block) {
                return canBreak.test(p, block);
            }

            @Override
            public boolean canPlace(Player p, Block block) {
                return canPlace.test(p, block);
            }
        };
    }
}
