package dev.iscle.thetowers.storage

class ContainerBaselineRepository(private val database: Database) {
    class Entry(val packed: Long, val contents: ByteArray)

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
}
