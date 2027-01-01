package dev.iscle.thetowers.model

import java.util.UUID

class TowersPlayer(
    val uuid: UUID,
    var name: String,
) {
    var team: GameTeam? = null

    var observer: Boolean = false

    var ready: Boolean = false

    var respawning: Boolean = false

    var points: Int = 0
    var kills: Int = 0
    var deaths: Int = 0

    var lastScoreAt: Long = 0L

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
