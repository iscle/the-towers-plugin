package dev.iscle.thetowers.storage

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn


/**
 * The pristine contents of every supply chest in the arena.
 *
 * Captured once (`/towers baseline`, or automatically on first enable) and
 * replayed after every match so looted chests come back exactly as the map
 * author left them.
 */
@SingleIn(AppScope::class)
@Inject
class ContainerBaselineRepository(private val database: Database) {

    data class Entry(val packed: Long, val contents: ByteArray) {
        override fun equals(other: Any?): Boolean =
            this === other || (other is Entry && packed == other.packed && contents.contentEquals(other.contents))

        override fun hashCode(): Int = 31 * packed.hashCode() + contents.contentHashCode()
    }

    fun replaceAll(entries: List<Entry>) {
        val copy = entries.toList()
        database.submitTransaction { conn ->
            conn.createStatement().use { it.executeUpdate("DELETE FROM container_baseline") }
            conn.prepareStatement("INSERT INTO container_baseline (packed, contents) VALUES (?, ?)").use { st ->
                for (e in copy) {
                    st.setLong(1, e.packed)
                    st.setBytes(2, e.contents)
                    st.addBatch()
                }
                st.executeBatch()
            }
        }
    }

    fun loadAll(): List<Entry> = database.withConnection { conn ->
        conn.prepareStatement("SELECT packed, contents FROM container_baseline").use { st ->
            st.executeQuery().use { rs ->
                buildList { while (rs.next()) add(Entry(rs.getLong(1), rs.getBytes(2))) }
            }
        }
    }

    fun count(): Int = database.withConnection { conn ->
        conn.createStatement().use { st ->
            st.executeQuery("SELECT COUNT(*) FROM container_baseline").use { rs ->
                if (rs.next()) rs.getInt(1) else 0
            }
        }
    }
}
