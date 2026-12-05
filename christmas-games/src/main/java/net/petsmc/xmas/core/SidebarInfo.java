package net.petsmc.xmas.core;

/**
 * Snapshot of a player's live minigame state for the PetsMC TAB sidebar ({@link XmasPlaceholders}).
 * All values are plain text or TAB legacy hex color codes ({@code &#RRGGBB} / {@code &f} / {@code &7}).
 */
public record SidebarInfo(
        String status,
        String detailLabel,
        String detailValue,
        String statLabel,
        String statValue,
        String time
) {
    public static final SidebarInfo EMPTY = new SidebarInfo("Ready", "Players", "&f0", "Wins", "0", "Ready");
}
