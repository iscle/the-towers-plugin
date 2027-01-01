package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.ResetStrategyType
import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.storage.MatchRepository
import dev.iscle.thetowers.util.Scheduler
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import java.util.logging.Logger

/** Chooses how to reset the map. Both strategies record every match so either can be used. */
class MapResetCoordinator(
    private val config: TowersConfig,
    private val swap: WorldSwapStrategy,
    private val rollback: JournalRollbackStrategy,
    private val journal: BlockJournal,
    private val journalRepository: BlockJournalRepository,
    private val matchRepository: MatchRepository,
    private val scheduler: Scheduler,
    private val logger: Logger,
) {
    val isRunning: Boolean get() = swap.isRunning || rollback.isRunning

    /** True while players are parked outside the arena world. */
    val isSwappingWorld: Boolean get() = swap.isRunning

    fun activeStrategy(): ResetStrategy = when (config.reset.strategy) {
        ResetStrategyType.WORLD_SWAP -> swap
        ResetStrategyType.ROLLBACK -> rollback
        ResetStrategyType.AUTO -> if (swap.preconditionFailure() == null) swap else rollback
    }

    fun onMatchStart(matchId: Long) {
        swap.onMatchStart(matchId)
        rollback.onMatchStart(matchId)
    }

    fun record(block: Block) {
        swap.record(block)
        rollback.record(block)
    }

    fun record(state: BlockState) {
        swap.record(state)
        rollback.record(state)
    }

    fun restore(matchId: Long, callbacks: ResetStrategy.Callbacks): Boolean {
        if (isRunning) return false
        var chosen = activeStrategy()
        if (chosen === swap) {
            val failure = swap.preconditionFailure()
            if (failure != null) {
                logger.warning("World swap unavailable ($failure); falling back to a journal rollback")
                chosen = rollback
            }
        }
        return chosen.restore(matchId, finalising(matchId, callbacks))
    }

    private fun finalising(matchId: Long, delegate: ResetStrategy.Callbacks) = object : ResetStrategy.Callbacks {
        override fun onProgress(percent: Int, detail: String) = delegate.onProgress(percent, detail)

        override fun onComplete(restoredUnits: Int, millis: Long) {
            closeMatch(matchId)
            delegate.onComplete(restoredUnits, millis)
        }

        override fun onFailure(reason: String) = delegate.onFailure(reason)
    }

    private fun closeMatch(matchId: Long) {
        journal.endMatch()
        if (matchId < 0) return
        journalRepository.clear(matchId)
        matchRepository.markRolledBack(matchId)
    }

    fun flush() = journal.flush()

    fun cancel() {
        swap.cancel()
        rollback.cancel()
    }

    fun hasUnfinishedMatches(): Boolean = matchRepository.findUnrolledMatches().isNotEmpty()

    fun recoverCrashedMatches(onRestored: () -> Unit) {
        scheduler.async {
            val recovery = runCatching { rollback.loadRecoveryData() }
                .onFailure { logger.severe("Could not read the crash journal: ${it.message}") }
                .getOrNull() ?: return@async
            if (recovery.isEmpty()) return@async

            scheduler.sync {
                val matchIds = recovery.keys.toList()
                logger.warning("Found ${matchIds.size} match(es) that were never rolled back; recovering")
                if (activeStrategy() === swap && swap.preconditionFailure() == null) {
                    recovery.values.flatten().forEach { swap.markChanged(it.packed) }
                    val started = swap.restore(-1L, object : ResetStrategy.Callbacks {
                        override fun onComplete(restoredUnits: Int, millis: Long) {
                            matchIds.forEach(::closeMatch)
                            logger.info("Crash recovery restored $restoredUnits region file(s)")
                            onRestored()
                        }

                        override fun onFailure(reason: String) {
                            logger.severe("Crash recovery swap failed ($reason); replaying the journal instead")
                            applyJournalRecovery(recovery, onRestored)
                        }
                    })
                    if (started) return@sync
                }
                applyJournalRecovery(recovery, onRestored)
            }
        }
    }

    private fun applyJournalRecovery(
        recovery: Map<Long, List<BlockJournalRepository.Entry>>,
        onRestored: () -> Unit,
    ) {
        rollback.applyRecovery(recovery) { restored ->
            recovery.keys.forEach(::closeMatch)
            logger.info("Crash recovery restored $restored block(s)")
            onRestored()
        }
    }
}
