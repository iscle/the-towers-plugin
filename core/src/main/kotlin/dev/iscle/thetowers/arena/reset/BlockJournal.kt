package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.BlockSnapshot
import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.util.Positions
import org.bukkit.block.Block
import org.bukkit.block.BlockState

/** The original state of every block changed during a match. */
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

    fun record(block: Block) {
        val packed = Positions.pack(block)
        if (entries.containsKey(packed)) return
        store(packed, blocks.snapshot(block))
    }

    /** For BlockPlaceEvent, which fires after the block has already changed. */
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

    /** Blocks with tile entities go last. */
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
