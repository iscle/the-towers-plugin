package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.storage.MatchRepository
import dev.iscle.thetowers.util.Positions
import dev.iscle.thetowers.util.Scheduler
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.scheduler.BukkitTask
import java.util.logging.Logger

/**
 * Restores the map by replaying the [BlockJournal] in reverse.
 *
 * The cost is proportional to what players actually changed rather than to the
 * size of the map, and the server never pauses - work is spread across ticks
 * with a configurable budget.
 *
 * The trade-off is completeness. Bukkit has no catch-all "a block changed"
 * event, so this is only as exact as the set of events [BuildListener] hooks.
 * Use [WorldSwapStrategy] when an exact restore matters more than uptime.
 */
@SingleIn(AppScope::class)
@Inject
class JournalRollbackStrategy(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val journal: BlockJournal,
    private val containers: ContainerSnapshotService,
    private val journalRepository: BlockJournalRepository,
    private val matchRepository: MatchRepository,
    private val scheduler: Scheduler,
    private val logger: Logger,
) : ResetStrategy {

    override val id: String get() = "ROLLBACK"

    override val unit: String get() = "blocks"

    private var task: BukkitTask? = null

    override var isRunning: Boolean = false
        private set

    override fun onMatchStart(matchId: Long) = journal.beginMatch(matchId)

    override fun record(block: Block) = journal.record(block)

    override fun record(state: BlockState) = journal.record(state)

    override fun restore(matchId: Long, callbacks: ResetStrategy.Callbacks): Boolean {
        scheduler.requireSync()
        if (isRunning) return false
        val world = arena.world ?: run {
            callbacks.onFailure("the arena world is not loaded")
            return false
        }

        isRunning = true
        val startedAt = System.nanoTime()
        val entries = journal.drainOrdered()
        val total = entries.size
        var index = 0
        var sinceProgress = 0

        if (config.reset.clearEntities) ArenaCleanup.clearEntities(world, arena)

        task = scheduler.syncTimer(1L, 1L) {
            val budget = config.reset.blocksPerTick
            var done = 0
            while (index < total && done < budget) {
                restoreEntry(world, entries[index])
                index++
                done++
            }
            sinceProgress += done
            if (sinceProgress >= budget * 20) {
                sinceProgress = 0
                val percent = if (total == 0) 100 else index * 100 / total
                callbacks.onProgress(percent, "Restoring blocks")
            }
            if (index >= total) finish(matchId, total, startedAt, callbacks)
        }
        return true
    }

    /** Restores one journal entry without triggering physics or block updates. */
    private fun restoreEntry(world: World, entry: BlockJournal.Entry) {
        val block = world.getBlockAt(
            Positions.unpackX(entry.packed),
            Positions.unpackY(entry.packed),
            Positions.unpackZ(entry.packed),
        )
        val state = entry.state
        if (state != null) {
            // Restores block type *and* tile-entity payload in one shot.
            state.update(true, false)
        } else if (block.blockData != entry.data) {
            block.setBlockData(entry.data, false)
        }
    }

    private fun finish(@Suppress("UNUSED_PARAMETER") matchId: Long, total: Int, startedAt: Long, callbacks: ResetStrategy.Callbacks) {
        task?.cancel()
        task = null

        if (config.reset.restoreContainers && containers.isLoaded) {
            logger.fine("Restored ${containers.restoreAll()} container(s)")
        }

        isRunning = false
        val millis = (System.nanoTime() - startedAt) / 1_000_000
        logger.info("Journal rollback restored $total block(s) in ${millis}ms")
        callbacks.onComplete(total, millis)
    }

    override fun cancel() {
        task?.cancel()
        task = null
        isRunning = false
    }
    /** Match ids whose journal was never replayed. Blocking; call off-main. */
    fun unrolledMatches(): List<Long> = matchRepository.findUnrolledMatches()

    /**
     * Reads the journals of matches that were never rolled back, i.e. the
     * server crashed or was killed mid-match.
     *
     * Blocking; must be called off the main thread. Pair it with
     * [applyRecovery], which does the world-touching half.
     */
    fun loadRecoveryData(): Map<Long, List<BlockJournalRepository.Entry>> {
        val open = matchRepository.findUnrolledMatches()
        if (open.isEmpty()) return emptyMap()
        return open.associateWith { journalRepository.load(it) }
    }

    /**
     * Applies a previously loaded recovery set. Main thread only.
     *
     * Paced across ticks with the same budget a normal rollback uses: a crash
     * during a long match can leave hundreds of thousands of journal rows, and
     * replaying them in one tick would trip the server watchdog and leave the
     * map unrecovered on every subsequent boot.
     */
    fun applyRecovery(recovery: Map<Long, List<BlockJournalRepository.Entry>>, onDone: (Int) -> Unit) {
        scheduler.requireSync()
        val world = arena.world ?: run {
            onDone(0)
            return
        }
        val entries = recovery.values.flatten()
        var index = 0
        var restored = 0

        scheduler.syncTimer(1L, 1L) {
            val budget = config.reset.blocksPerTick
            var done = 0
            while (index < entries.size && done < budget) {
                val entry = entries[index]
                index++
                done++
                val data = runCatching { Bukkit.createBlockData(entry.blockData) }.getOrNull() ?: continue
                val block = world.getBlockAt(
                    Positions.unpackX(entry.packed),
                    Positions.unpackY(entry.packed),
                    Positions.unpackZ(entry.packed),
                )
                if (block.blockData != data) {
                    block.setBlockData(data, false)
                    restored++
                }
            }
            if (index >= entries.size) {
                recoveryTask?.cancel()
                recoveryTask = null
                recovery.keys.forEach(journalRepository::clear)
                if (config.reset.restoreContainers && containers.isLoaded) containers.restoreAll()
                onDone(restored)
            }
        }.also { recoveryTask = it }
    }

    private var recoveryTask: BukkitTask? = null
}
