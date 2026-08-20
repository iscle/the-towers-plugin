package dev.iscle.thetowers.model

/** Lifecycle of a single match. */
enum class GameState {
    /** The plugin is up but the world/regions are not usable yet. */
    IDLE,

    /** Players may join teams, mark ready and wander the lobby. */
    LOBBY,

    /** Both teams are ready; the start countdown is ticking. */
    COUNTDOWN,

    /** The match is live. */
    RUNNING,

    /** A team won; the celebration phase is running. */
    ENDING,

    /** The map is being rolled back to its pristine state. */
    RESETTING;

    val acceptsJoins: Boolean get() = this == LOBBY || this == COUNTDOWN || this == RUNNING
    val isLive: Boolean get() = this == RUNNING
}
