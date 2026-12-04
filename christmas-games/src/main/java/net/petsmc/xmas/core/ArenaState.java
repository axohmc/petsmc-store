package net.petsmc.xmas.core;

/** ArenaGame state machine: WAITING → COUNTDOWN → RUNNING → ENDING → RESETTING → WAITING. */
public enum ArenaState {
    /** Lobby open, not enough players yet. */
    WAITING,
    /** Lobby countdown running (boss bar). */
    COUNTDOWN,
    /** Round in progress (first the short in-arena countdown, then GO). */
    RUNNING,
    /** Winner celebration (6 s), then everyone is restored. */
    ENDING,
    /** resetArena() is rebuilding the floors. */
    RESETTING;

    /** True while a round is being played or celebrated (joiners wait in the lobby queue). */
    public boolean inRound() {
        return this == RUNNING || this == ENDING;
    }
}
