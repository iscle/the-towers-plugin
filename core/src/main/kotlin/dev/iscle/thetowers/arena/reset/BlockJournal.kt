package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.BlockSnapshot
import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.util.Positions
import org.bukkit.block.Block
import org.bukkit.block.BlockState

/**
 * Records the **pre-change** state of every block a match touches.
 *
 * Only the first change to a given position is stored, which makes the journal
 * bounded by "blocks touched" rather than "changes made" - a player who places
 * and breaks the same block a thousand times costs one entry.
 *
 * What a "block state" actually is differs completely between Minecraft 1.7
 * and 1.13, so the journal never looks inside a [BlockSnapshot]; it asks the
 * platform's [BlockAdapter] to capture, compare and serialise them.
 */
class BlockJournal(
    private val blocks: BlockAdapter,
    private val repository: BlockJournalRepository,
    private val crashSafe: Boolean,
) {
    class Entry(val packed: Long, val snapshot: BlockSnapshot)

    private val entries = HashMap<Long, Entry>(8192)
    private var pending = ArrayList<BlockJournalRepository.Entry>(FLUSH_THRESHOLD)

    private var matchId: Long = -1L

    val size: Int get() = entries.size

    fun beginMatch(matchId: Long) {
        this.matchId = matchId
        entries.clear()
        pending.clear()
    }

    /**
     * Captures [block] unless it was already recorded.
     *
     * Must be called from the main thread *before* the block changes.
     */
    fun record(block: Block) {
        val packed = Positions.pack(block)
        if (entries.containsKey(packed)) return
        store(packed, blocks.snapshot(block))
    }

    /**
     * Records an explicitly captured pre-change state.
     *
     * `BlockPlaceEvent` fires *after* CraftBukkit has already written the new
     * block, so reading the world there would capture the wrong data; the
     * event's `blockReplacedState` is the only correct source.
     */
    fun record(state: BlockState) {
        val packed = Positions.pack(state.x, state.y, state.z)
        if (entries.containsKey(packed)) return
        store(packed, blocks.snapshotOf(state))
    }

    private fun store(packed: Long, snapshot: BlockSnapshot) {
        entries[packed] = Entry(packed, snapshot)
        if (crashSafe && matchId >= 0) {
            pending.add(BlockJournalRepository.Entry(packed, blocks.serialize(snapshot)))
            if (pending.size >= FLUSH_THRESHOLD) flush()
        }
    }

    /**
     * Snapshot for the reset task, ordered so that full blocks are restored
     * before anything that needs support (torches, signs, slabs, rails...).
     */
    fun drainOrdered(): List<Entry> {
        val list = ArrayList<Entry>(entries.size)
        val deferred = ArrayList<Entry>(entries.size / 4 + 1)
        for (entry in entries.values) {
            if (entry.snapshot.hasTileEntity) deferred.add(entry) else list.add(entry)
        }
        list.addAll(deferred)
        return list
    }

    fun flush() {
        if (pending.isEmpty()) return
        repository.appendBatch(matchId, pending)
        pending = ArrayList(FLUSH_THRESHOLD)
    }

    fun clear() {
        entries.clear()
        pending.clear()
    }

    fun endMatch() {
        flush()
        if (crashSafe && matchId >= 0) repository.clear(matchId)
        matchId = -1L
        clear()
    }

    private companion object {
        const val FLUSH_THRESHOLD = 512
    }
}
