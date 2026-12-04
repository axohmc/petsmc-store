package net.petsmc.xmas.core;

import java.util.List;

/**
 * The game classes, loaded by reflection (public no-arg constructor, must implement
 * {@link GameMode}). A missing class logs a warning and is skipped, so each game can be
 * developed alone. Order = menu order.
 */
public final class GameRegistry {

    private GameRegistry() {
    }

    public static final List<String> CLASSES = List.of(
            "net.petsmc.xmas.games.tntrun.TntRunGame",
            "net.petsmc.xmas.games.spleef.SpleefGame",
            "net.petsmc.xmas.games.dropper.ChimneyDropGame",
            "net.petsmc.xmas.games.sneak.SantaSneakGame");
}
