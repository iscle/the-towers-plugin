package dev.iscle.thetowers.platform

import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

interface SidebarAdapter {
    fun setLine(scoreboard: Scoreboard, objective: Objective, score: Int, text: String)

    fun clearLine(scoreboard: Scoreboard, objective: Objective, score: Int)

    fun hideNameTagsFromOthers(team: Team)

    val maxPrefixLength: Int
}
