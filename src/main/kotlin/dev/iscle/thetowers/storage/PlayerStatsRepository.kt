package dev.iscle.thetowers.storage

import dev.iscle.thetowers.model.MatchResult
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.util.UUID

/** Lifetime, cross-match player statistics. */
@SingleIn(AppScope::class)
@Inject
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

    fun touch(uuid: UUID, name: String) = database.submit { conn ->
        conn.prepareStatement(
            """
            INSERT INTO player_stats (uuid, name, last_seen) VALUES (?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, last_seen = excluded.last_seen
            """.trimIndent(),
        ).use { st ->
            st.setString(1, uuid.toString())
            st.setString(2, name)
            st.setLong(3, System.currentTimeMillis())
            st.executeUpdate()
        }
    }

    fun applyMatch(result: MatchResult) = database.submitTransaction { conn ->
        conn.prepareStatement(
            """
            INSERT INTO player_stats (uuid, name, matches, wins, points, kills, deaths, last_seen)
            VALUES (?, ?, 1, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                name    = excluded.name,
                matches = player_stats.matches + 1,
                wins    = player_stats.wins + excluded.wins,
                points  = player_stats.points + excluded.points,
                kills   = player_stats.kills + excluded.kills,
                deaths  = player_stats.deaths + excluded.deaths,
                last_seen = excluded.last_seen
            """.trimIndent(),
        ).use { st ->
            val now = System.currentTimeMillis()
            for (p in result.participants) {
                st.setString(1, p.uuid.toString())
                st.setString(2, p.name)
                st.setInt(3, if (result.winner == p.team) 1 else 0)
                st.setInt(4, p.points)
                st.setInt(5, p.kills)
                st.setInt(6, p.deaths)
                st.setLong(7, now)
                st.addBatch()
            }
            st.executeBatch()
        }
    }

    fun find(uuid: UUID): Stats? = database.withConnection { conn ->
        conn.prepareStatement(
            "SELECT name, matches, wins, points, kills, deaths FROM player_stats WHERE uuid = ?",
        ).use { st ->
            st.setString(1, uuid.toString())
            st.executeQuery().use { rs ->
                if (!rs.next()) null
                else Stats(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6))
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
                buildList {
                    while (rs.next()) {
                        add(Stats(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6)))
                    }
                }
            }
        }
    }
}
