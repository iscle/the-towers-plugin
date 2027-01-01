package dev.iscle.thetowers.model

import java.util.UUID

class TowersPlayer(
    val uuid: UUID,
    var name: String,
) {
    var team: GameTeam? = null
    var observer = false
    var ready = false
    var respawning = false

    var points = 0
    var kills = 0
    var deaths = 0
    var lastScoreAt = 0L

    var sidebarDirty = true

    val playing: Boolean get() = team != null && !observer

    fun resetMatchState() {
        points = 0
        kills = 0
        deaths = 0
        lastScoreAt = 0L
        respawning = false
        sidebarDirty = true
    }
}
