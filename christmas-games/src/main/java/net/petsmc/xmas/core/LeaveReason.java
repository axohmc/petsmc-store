package net.petsmc.xmas.core;

/** Why a player is leaving a game. Decides how their stash is restored. */
public enum LeaveReason {
    /** /xmas leave. */
    COMMAND,
    /** The "Leave Game" hotbar item. */
    ITEM,
    /** Quit or kicked: inventory/stats restored now, return location used on next join. */
    QUIT,
    /** Died somehow (should not happen: damage is off); restored after respawn. */
    DEATH,
    /** Teleported to another world by something else: restored, but not teleported back. */
    WORLD_CHANGE,
    /** Switching directly to another Christmas game: restored in place without bouncing through back. */
    SWITCH,
    /** The round / run is over (win, lose, finish). */
    FINISHED,
    /** An admin used /xmas stop. */
    STOPPED,
    /** An admin used /xmas rebuild. */
    REBUILD,
    /** Plugin disable / server stop. */
    DISABLE;

    /** True when the player should be teleported back to where they were before the game. */
    public boolean teleportBack() {
        return this != QUIT && this != WORLD_CHANGE && this != SWITCH;
    }

    /** True when the player chose to leave (counts as elimination in arena games). */
    public boolean voluntary() {
        return this == COMMAND || this == ITEM || this == QUIT || this == WORLD_CHANGE || this == SWITCH || this == DEATH;
    }
}
