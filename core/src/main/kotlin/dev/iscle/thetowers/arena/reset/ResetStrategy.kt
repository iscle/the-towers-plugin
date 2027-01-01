package dev.iscle.thetowers.arena.reset

import org.bukkit.block.Block
import org.bukkit.block.BlockState

interface ResetStrategy {
    val id: String

    /** What is counted after a reset, as a key under `reset.units` in the messages. */
    val unit: String

    val isRunning: Boolean

    fun onMatchStart(matchId: Long)

    /** Must be called before the block changes. */
    fun record(block: Block)

    /** For changes that have already happened. */
    fun record(state: BlockState)

    /** Returns false if the reset could not start. */
    fun restore(matchId: Long, callbacks: Callbacks): Boolean

    fun cancel()

    interface Callbacks {
        /** [step] is a key under `reset.steps` in the messages. */
        fun onProgress(percent: Int, step: String) {}
        fun onComplete(restoredUnits: Int, millis: Long)
        fun onFailure(reason: String)
    }
}
