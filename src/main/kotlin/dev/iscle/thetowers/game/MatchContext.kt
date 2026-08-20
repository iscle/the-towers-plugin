package dev.iscle.thetowers.game

import dev.iscle.thetowers.model.GameState
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * Shared, mutable snapshot of the current match.
 *
 * Only [GameManager] writes to it; every other service reads it. Keeping it in
 * its own tiny holder is what stops the services from having to depend on
 * `GameManager` (and on each other) in a cycle.
 */
@SingleIn(AppScope::class)
@Inject
class MatchContext {
    var state: GameState = GameState.IDLE
        internal set

    /** Row id in the `matches` table, or -1 outside a match. */
    var matchId: Long = -1L
        internal set

    var startedAt: Long = 0L
        internal set

    val isLive: Boolean get() = state.isLive

    /**
     * Whether block changes must be journalled.
     *
     * Includes the celebration phase: the map hands everyone TNT after a win,
     * and that damage has to be rolled back too.
     */
    val isRecording: Boolean
        get() = state == GameState.RUNNING || state == GameState.ENDING
}
