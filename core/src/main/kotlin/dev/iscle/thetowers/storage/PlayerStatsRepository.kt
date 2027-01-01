package dev.iscle.thetowers.storage

import dev.iscle.thetowers.model.MatchResult
import java.sql.Connection
import java.sql.ResultSet
import java.util.UUID

class PlayerStatsRepository(private val database: Database) {
    data class Stats(
        val name: String,
        val matches: Int,
        val wins: Int,
        val points: Int,
        val kills: Int,
        val deaths: Int,
    ) {
        val kdr: Double get() = if (deaths == 0) kills.toDouble() else kills.toDouble() / deaths
    }

    fun touch(uuid: UUID, name: String) = database.submitTransaction { conn ->
        conn.touch(uuid, name)
    }

    fun applyMatch(result: MatchResult) = database.submitTransaction { conn ->
        conn.prepareStatement(
            """
            UPDATE player_stats SET matches = matches + 1, wins = wins + ?,
                points = points + ?, kills = kills + ?, deaths = deaths + ?
            WHERE uuid = ?
            """.trimIndent(),
        ).use { st ->
            for (p in result.participants) {
                conn.touch(p.uuid, p.name)
                st.setInt(1, if (result.winner == p.team) 1 else 0)
                st.setInt(2, p.points)
                st.setInt(3, p.kills)
                st.setInt(4, p.deaths)
                st.setString(5, p.uuid.toString())
                st.executeUpdate()
            }
        }
    }

    // Not an upsert, because the SQLite bundled with 1.7.10 servers doesn't have them.
    private fun Connection.touch(uuid: UUID, name: String) {
        prepareStatement("INSERT OR IGNORE INTO player_stats (uuid, name) VALUES (?, ?)").use { st ->
            st.setString(1, uuid.toString())
            st.setString(2, name)
            st.executeUpdate()
        }
        prepareStatement("UPDATE player_stats SET name = ?, last_seen = ? WHERE uuid = ?").use { st ->
            st.setString(1, name)
            st.setLong(2, System.currentTimeMillis())
            st.setString(3, uuid.toString())
            st.executeUpdate()
        }
    }

    fun find(uuid: UUID): Stats? = database.withConnection { conn ->
        conn.prepareStatement(
            "SELECT name, matches, wins, points, kills, deaths FROM player_stats WHERE uuid = ?",
        ).use { st ->
            st.setString(1, uuid.toString())
            st.executeQuery().use { rs ->
                if (rs.next()) rs.toStats() else null
            }
        }
    }

    fun topByPoints(limit: Int): List<Stats> = database.withConnection { conn ->
        conn.prepareStatement(
            """
            SELECT name, matches, wins, points, kills, deaths FROM player_stats
            ORDER BY points DESC, wins DESC LIMIT ?
            """.trimIndent(),
        ).use { st ->
            st.setInt(1, limit)
            st.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.toStats()) }
            }
        }
    }

    private fun ResultSet.toStats() =
        Stats(getString(1), getInt(2), getInt(3), getInt(4), getInt(5), getInt(6))
}
