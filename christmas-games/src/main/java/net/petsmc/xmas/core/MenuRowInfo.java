package net.petsmc.xmas.core;

/**
 * Dynamic per-row text rendered onto a game's sunken slot card in the Clean 3B {@code /xmas} menu.
 *
 * @param payout    Right-aligned Candy Cane payout on Line 1 (e.g. {@code "500-1K"}, {@code "7,500"}, {@code "950"}),
 *                  or blank to omit the Candy Cane icon and payout.
 * @param leftSub   Left-aligned uppercase context on Line 2 (e.g. {@code "PVP · 6/16"}, {@code "SOLO · 5 MAPS"}).
 * @param dotColour Live status dot colour ({@code "green"}, {@code "gold"}, {@code "red"}, {@code "blue"}, {@code "grey"}),
 *                  or blank for no dot.
 * @param status    Right-aligned uppercase live status on Line 2 (e.g. {@code "STARTS 8S"}, {@code "WAITING"}, {@code "2 PLAYING"}).
 */
public record MenuRowInfo(String payout, String leftSub, String dotColour, String status) {

    public static MenuRowInfo comingSoon() {
        return new MenuRowInfo("", "", "grey", "COMING SOON");
    }

    /** Formats a single Candy Cane total for Line 1: commas below 100,000 ("7,500", "950"), compact above ("120K"). */
    public static String formatPayout(int amount) {
        if (amount <= 0) return "";
        return amount < 100_000 ? Msg.comma(amount) : Msg.num(amount);
    }

    /** Formats a min..max Candy Cane payout range for Line 1 (e.g. 500..1000 -> "500-1K"). */
    public static String formatRange(int min, int max) {
        if (min <= 0 && max <= 0) return "";
        if (min <= 0) return formatPayout(max);
        if (max <= min) return formatPayout(min);
        return Msg.num(min) + "-" + Msg.num(max);
    }
}
