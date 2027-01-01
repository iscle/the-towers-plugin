package dev.iscle.thetowers.storage

import dev.iscle.thetowers.model.MatchResult

class MatchRepository(private val database: Database) {
    fun openMatch(matchId: Long, startedAt: Long) = database.submit { conn ->
        conn.prepareStatement("INSERT OR REPLACE INTO matches (id, started_at) VALUES (?, ?)").use { st ->
            st.setLong(1, matchId)
            st.setLong(2, startedAt)
            st.executeUpdate()
        }
    }

    fun closeMatch(matchId: Long, result: MatchResult) = database.submitTransaction { conn ->
        conn.prepareStatement(
            "UPDATE matches SET ended_at = ?, winner = ?, red_points = ?, blue_points = ? WHERE id = ?",
        ).use { st ->
            st.setLong(1, result.endedAt)
            st.setString(2, result.winner?.id)
            st.setInt(3, result.redPoints)
            st.setInt(4, result.bluePoints)
            st.setLong(5, matchId)
            st.executeUpdate()
        }
        conn.prepareStatement(
            """
            INSERT INTO match_participants (match_id, uuid, name, team, points, kills, deaths)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(match_id, uuid) DO UPDATE SET
                points = excluded.points, kills = excluded.kills, deaths = excluded.deaths
            """.trimIndent(),
        ).use { st ->
            for (p in result.participants) {
                st.setLong(1, matchId)
                st.setString(2, p.uuid.toString())
                st.setString(3, p.name)
                st.setString(4, p.team.id)
                st.setInt(5, p.points)
                st.setInt(6, p.kills)
                st.setInt(7, p.deaths)
                st.addBatch()
            }
            st.executeBatch()
        }
    }

    fun markRolledBack(matchId: Long) = database.submit { conn ->
        conn.prepareStatement("UPDATE matches SET rolled_back = 1 WHERE id = ?").use { st ->
            st.setLong(1, matchId)
            st.executeUpdate()
        }
    }

    fun findUnrolledMatches(): List<Long> = database.withConnection { conn ->
        conn.prepareStatement("SELECT id FROM matches WHERE rolled_back = 0").use { st ->
            st.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getLong(1)) }
            }
        }
    }
}
