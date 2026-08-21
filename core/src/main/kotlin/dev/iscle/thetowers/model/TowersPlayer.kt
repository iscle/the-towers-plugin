package dev.iscle.thetowers.model

import java.util.UUID

/**
 * Per-session state for one online player.
 *
 * Deliberately a plain mutable holder: it is read on the movement hot path and
 * must never allocate.
 */
class TowersPlayer(
    val uuid: UUID,
    var name: String,
) {
    /** `null` while the player sits in the lobby or observes. */
    var team: GameTeam? = null

    var observer: Boolean = false

    /** Whether this player is standing on their team's ready plate. */
    var ready: Boolean = false

    /** Set while the player waits in the respawn room. */
    var respawning: Boolean = false

    var points: Int = 0
    var kills: Int = 0
    var deaths: Int = 0

    /** Millis timestamp of the last scored point, used to debounce the scorebox. */
    var lastScoreAt: Long = 0L

    /** Whether the sidebar needs to be rebuilt for this player. */
    var sidebarDirty: Boolean = true

    val playing: Boolean get() = team != null && !observer

    fun resetMatchState() {
        points = 0
        kills = 0
        deaths = 0
        lastScoreAt = 0L
        respawning = false
        sidebarDirty = true
    }

    fun resetToLobby() {
        team = null
        observer = false
        ready = false
        resetMatchState()
    }
}
