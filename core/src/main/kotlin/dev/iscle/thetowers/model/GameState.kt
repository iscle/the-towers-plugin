package dev.iscle.thetowers.model

enum class GameState {
    /** The world isn't loaded, or the last reset failed. */
    IDLE,

    LOBBY,

    COUNTDOWN,

    RUNNING,

    ENDING,

    RESETTING;

    val acceptsJoins: Boolean get() = this == LOBBY || this == COUNTDOWN || this == RUNNING
    val isLive: Boolean get() = this == RUNNING
}
