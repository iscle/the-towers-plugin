package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.util.Positions
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.block.Container
import org.bukkit.block.TileState
import org.bukkit.block.data.BlockData

/**
 * Records the **pre-change** state of every block a match touches.
 *
 * Only the first change to a given position is stored, which makes the journal
 * bounded by "blocks touched" rather than "changes made" - a player who places
 * and breaks the same block a thousand times costs one entry.
 *
 * The in-memory map is authoritative for a normal reset. Entries are mirrored
 * to SQLite in batches so a crash mid-match can still be rolled back on the
 * next startup.
 */
class BlockJournal(
    private val repository: BlockJournalRepository,
    private val crashSafe: Boolean,
) {
    /**
     * @param data  block data as it was before the change
     * @param state captured tile-entity state, only for containers/signs/etc.
     */
    class Entry(val packed: Long, val data: BlockData, val state: BlockState?)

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
        val state = block.state
        val entry = Entry(
            packed = packed,
            data = block.blockData,
            state = if (state is TileState || state is Container) state else null,
        )
        entries[packed] = entry
        if (crashSafe && matchId >= 0) {
            pending.add(BlockJournalRepository.Entry(packed, entry.data.asString))
            if (pending.size >= FLUSH_THRESHOLD) flush()
        }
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
        val data = state.blockData
        entries[packed] = Entry(
            packed = packed,
            data = data,
            state = if (state is TileState || state is Container) state else null,
        )
        if (crashSafe && matchId >= 0) {
            pending.add(BlockJournalRepository.Entry(packed, data.asString))
            if (pending.size >= FLUSH_THRESHOLD) flush()
        }
    }

    /** Records a block and its immediate neighbours (for explosions/physics). */
    fun recordWithNeighbours(block: Block) {
        record(block)
        record(block.getRelative(1, 0, 0))
        record(block.getRelative(-1, 0, 0))
        record(block.getRelative(0, 1, 0))
        record(block.getRelative(0, -1, 0))
        record(block.getRelative(0, 0, 1))
        record(block.getRelative(0, 0, -1))
    }

    /**
     * Snapshot for the reset task, ordered so that full blocks are restored
     * before anything that needs support (torches, signs, slabs, rails...).
     */
    fun drainOrdered(): List<Entry> {
        val list = ArrayList<Entry>(entries.size)
        val deferred = ArrayList<Entry>(entries.size / 4 + 1)
        for (entry in entries.values) {
            val material = entry.data.material
            if (material.isSolid && material.isOccluding) list.add(entry) else deferred.add(entry)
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
