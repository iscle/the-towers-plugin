package dev.iscle.thetowers.game

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.GameTeam
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/** Authoritative match score. */
@SingleIn(AppScope::class)
@Inject
class ScoreService(private val config: TowersConfig) {

    private val points = HashMap<GameTeam, Int>(2)

    init {
        reset()
    }

    fun reset() {
        GameTeam.entries.forEach { points[it] = 0 }
    }

    fun points(team: GameTeam): Int = points[team] ?: 0

    /** Adds a point and returns the new total. */
    fun award(team: GameTeam): Int {
        val total = points(team) + 1
        points[team] = total
        return total
    }

    fun hasWon(team: GameTeam): Boolean = points(team) >= config.match.targetPoints

    /** Team currently ahead, or `null` if tied. */
    fun leader(): GameTeam? {
        val red = points(GameTeam.RED)
        val blue = points(GameTeam.BLUE)
        return when {
            red > blue -> GameTeam.RED
            blue > red -> GameTeam.BLUE
            else -> null
        }
    }
}
