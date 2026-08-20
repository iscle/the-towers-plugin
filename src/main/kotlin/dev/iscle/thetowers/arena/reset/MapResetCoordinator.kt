package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.ResetStrategyType
import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.storage.MatchRepository
import dev.iscle.thetowers.util.Scheduler
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import java.util.logging.Logger

/**
 * Picks a [ResetStrategy] and forwards every change to it.
 *
 * Both strategies are fed on every match, not just the active one:
 *   - the journal is what makes a crash mid-match recoverable, and
 *   - the swap strategy needs the same information to know which region files
 *     went dirty.
 * Recording into both costs one hash-set insert more per changed block.
 */
@SingleIn(AppScope::class)
@Inject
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

    /** The strategy that would be used right now, given current conditions. */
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

    /**
     * Restores the map, falling back to the journal if a world swap cannot run.
     */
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

    /**
     * Whatever restored the map, the match is now closed: the journal is
     * dropped and the crash-recovery flag is cleared. Doing it here rather
     * than inside each strategy keeps that invariant in one place.
     */
    private fun finalising(matchId: Long, delegate: ResetStrategy.Callbacks) = object : ResetStrategy.Callbacks {
        override fun onProgress(percent: Int, detail: String) = delegate.onProgress(percent, detail)

        override fun onComplete(restoredUnits: Int, millis: Long) {
            closeMatch(matchId)
            delegate.onComplete(restoredUnits, millis)
        }

        override fun onFailure(reason: String) {
            // Deliberately keeps the journal and the "not rolled back" flag so
            // the next startup can still recover.
            delegate.onFailure(reason)
        }
    }

    private fun closeMatch(matchId: Long) {
        journal.endMatch()
        if (matchId < 0) return
        // endMatch() only clears the journal of the match it is holding, so a
        // recovered match's rows have to be dropped explicitly.
        journalRepository.clear(matchId)
        matchRepository.markRolledBack(matchId)
    }

    fun flush() = journal.flush()

    fun cancel() {
        swap.cancel()
        rollback.cancel()
    }

    /**
     * Cleans up after a server that died mid-match.
     *
     * A world swap gives a guaranteed-pristine map, so it is preferred; the
     * journal replay is the fallback when no template exists.
     *
     * Every database read happens on a worker thread; only the parts that
     * touch the world come back to the main thread.
     */
    /** Blocking; call off the main thread. */
    fun hasUnfinishedMatches(): Boolean = rollback.unrolledMatches().isNotEmpty()

    fun recoverCrashedMatches() {
        scheduler.async {
            val recovery = runCatching { rollback.loadRecoveryData() }
                .onFailure { logger.severe("Could not read the crash journal: ${it.message}") }
                .getOrNull() ?: return@async
            if (recovery.isEmpty()) return@async

            scheduler.sync {
                val matchIds = recovery.keys.toList()
                logger.warning("Found ${matchIds.size} match(es) that were never rolled back; recovering")
                if (activeStrategy() === swap && swap.preconditionFailure() == null) {
                    swap.onMatchStart(-1L)
                    val started = swap.restore(-1L, object : ResetStrategy.Callbacks {
                        override fun onComplete(restoredUnits: Int, millis: Long) {
                            matchIds.forEach(::closeMatch)
                            logger.info("Crash recovery restored $restoredUnits region file(s)")
                        }

                        override fun onFailure(reason: String) {
                            logger.severe("Crash recovery swap failed ($reason); replaying the journal instead")
                            applyJournalRecovery(recovery)
                        }
                    })
                    if (started) return@sync
                }
                applyJournalRecovery(recovery)
            }
        }
    }

    private fun applyJournalRecovery(recovery: Map<Long, List<BlockJournalRepository.Entry>>) {
        rollback.applyRecovery(recovery) { restored ->
            recovery.keys.forEach(::closeMatch)
            logger.info("Crash recovery restored $restored block(s)")
        }
    }
}
