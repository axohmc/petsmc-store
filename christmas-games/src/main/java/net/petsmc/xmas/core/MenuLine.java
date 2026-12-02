package net.petsmc.xmas.core;

/**
 * The short live line a game shows on the right of its bar in the drawn /xmas menu (sample B), e.g.
 * {@code 1/16 WAITING}, {@code STARTS IN 8S} or the trophy and {@code 1M 42S}. The words come from
 * messages.yml {@code menu.card.<key>} (drawn in the bar's 5 px capitals, so the config writes them in
 * capitals); {@code args} are placeholder pairs for that key. {@code trophy} puts the 5 px trophy glyph
 * before the words (a best time).
 */
public record MenuLine(String key, boolean trophy, String... args) {

    public static MenuLine of(String key, String... args) {
        return new MenuLine(key, false, args);
    }

    public static MenuLine best(String time) {
        return new MenuLine("best", true, "time", time);
    }

    /** A time for the bar: {@link Msg#time} in capitals ("1M 42S"), as the card font draws it. */
    public static String cardTime(long ms) {
        return Msg.time(ms).toUpperCase(java.util.Locale.ROOT);
    }
}
