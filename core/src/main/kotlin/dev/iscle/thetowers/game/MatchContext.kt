package dev.iscle.thetowers.game

import dev.iscle.thetowers.model.GameState

/** State of the current match, only changed by [GameManager]. */
class MatchContext {
    var state: GameState = GameState.IDLE
        internal set

    var matchId: Long = -1L
        internal set

    var startedAt: Long = 0L
        internal set

    val isLive: Boolean get() = state.isLive

    /** Includes the celebration, since players get TNT. */
    val isRecording: Boolean
        get() = state == GameState.RUNNING || state == GameState.ENDING
}
