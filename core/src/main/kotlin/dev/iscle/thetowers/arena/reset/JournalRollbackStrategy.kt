package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.storage.MatchRepository
import dev.iscle.thetowers.util.Positions
import dev.iscle.thetowers.util.Scheduler
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.scheduler.BukkitTask
import java.util.logging.Logger

/** Restores the map block by block from the [BlockJournal]. */
class JournalRollbackStrategy(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val blocks: BlockAdapter,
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

    private fun restoreEntry(world: World, entry: BlockJournal.Entry) {
        val x = Positions.unpackX(entry.packed)
        val y = Positions.unpackY(entry.packed)
        val z = Positions.unpackZ(entry.packed)
        if (blocks.matches(world.getBlockAt(x, y, z), entry.snapshot)) return
        blocks.restore(world, x, y, z, entry.snapshot)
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
    fun unrolledMatches(): List<Long> = matchRepository.findUnrolledMatches()

    /** Blocking, call off the main thread. */
    fun loadRecoveryData(): Map<Long, List<BlockJournalRepository.Entry>> {
        val open = matchRepository.findUnrolledMatches()
        if (open.isEmpty()) return emptyMap()
        return open.associateWith { journalRepository.load(it) }
    }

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
                val snapshot = blocks.deserialize(entry.blockData) ?: continue
                val x = Positions.unpackX(entry.packed)
                val y = Positions.unpackY(entry.packed)
                val z = Positions.unpackZ(entry.packed)
                if (blocks.matches(world.getBlockAt(x, y, z), snapshot)) continue
                blocks.restore(world, x, y, z, snapshot)
                restored++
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
