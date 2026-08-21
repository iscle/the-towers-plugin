package dev.iscle.thetowers.arena.reset

import org.bukkit.block.Block
import org.bukkit.block.BlockState

/**
 * A way of putting the map back the way it was.
 *
 * Implementations are told about every block change as it happens (so they can
 * either journal it or just note which region file went dirty) and are then
 * asked to restore.
 */
interface ResetStrategy {

    val id: String

    /** What [Callbacks.onComplete]'s count is counting, for the finish message. */
    val unit: String

    val isRunning: Boolean

    /** Called when a match starts, before any change is recorded. */
    fun onMatchStart(matchId: Long)

    /** Called with the block *as it is now*, before it changes. */
    fun record(block: Block)

    /** Called with an explicitly captured pre-change state. */
    fun record(state: BlockState)

    /**
     * Restores the map.
     *
     * @return false if the strategy refused to start (already running, or a
     *         precondition such as a fallback world is missing).
     */
    fun restore(matchId: Long, callbacks: Callbacks): Boolean

    fun cancel()

    interface Callbacks {
        fun onProgress(percent: Int, detail: String) {}
        fun onComplete(restoredUnits: Int, millis: Long)
        fun onFailure(reason: String)
    }
}
