package dev.iscle.thetowers.storage

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn


/**
 * Crash-safety mirror of the in-memory block journal.
 *
 * Writes are batched and pushed on the database thread; the in-memory journal
 * stays authoritative for a normal reset. This table only matters when the
 * server dies mid-match.
 */
@SingleIn(AppScope::class)
@Inject
class BlockJournalRepository(private val database: Database) {

    data class Entry(val packed: Long, val blockData: String)

    fun appendBatch(matchId: Long, entries: List<Entry>) {
        if (entries.isEmpty()) return
        val copy = entries.toList()
        database.submitTransaction { conn ->
            conn.prepareStatement(
                "INSERT OR IGNORE INTO block_journal (match_id, packed, block_data) VALUES (?, ?, ?)",
            ).use { st ->
                for (e in copy) {
                    st.setLong(1, matchId)
                    st.setLong(2, e.packed)
                    st.setString(3, e.blockData)
                    st.addBatch()
                }
                st.executeBatch()
            }
        }
    }

    fun load(matchId: Long): List<Entry> = database.withConnection { conn ->
        conn.prepareStatement("SELECT packed, block_data FROM block_journal WHERE match_id = ?").use { st ->
            st.setLong(1, matchId)
            st.executeQuery().use { rs ->
                buildList { while (rs.next()) add(Entry(rs.getLong(1), rs.getString(2))) }
            }
        }
    }

    fun clear(matchId: Long) = database.submit { conn ->
        conn.prepareStatement("DELETE FROM block_journal WHERE match_id = ?").use { st ->
            st.setLong(1, matchId)
            st.executeUpdate()
        }
    }
}
