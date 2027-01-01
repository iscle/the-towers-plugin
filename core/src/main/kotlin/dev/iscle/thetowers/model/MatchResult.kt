package dev.iscle.thetowers.model

import java.util.UUID

data class MatchResult(
    val startedAt: Long,
    val endedAt: Long,
    val winner: GameTeam?,
    val redPoints: Int,
    val bluePoints: Int,
    val participants: List<Participant>,
) {
    data class Participant(
        val uuid: UUID,
        val name: String,
        val team: GameTeam,
        val points: Int,
        val kills: Int,
        val deaths: Int,
    )

    val durationMillis: Long get() = endedAt - startedAt
}
