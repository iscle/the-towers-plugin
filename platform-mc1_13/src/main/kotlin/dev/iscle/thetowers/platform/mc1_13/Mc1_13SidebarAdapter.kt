package dev.iscle.thetowers.platform.mc1_13

import dev.iscle.thetowers.platform.SidebarAdapter
import org.bukkit.ChatColor
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

/** Each row is an invisible name, with the text in its team's prefix so it can change in place. */
class Mc1_13SidebarAdapter : SidebarAdapter {
    override fun setLine(scoreboard: Scoreboard, objective: Objective, score: Int, text: String) {
        val entry = "${ChatColor.values()[score]}${ChatColor.RESET}"
        val name = "tt_line_$score"
        val team = scoreboard.getTeam(name) ?: scoreboard.registerNewTeam(name)
        if (!team.hasEntry(entry)) team.addEntry(entry)
        team.prefix = text.take(MAX_PREFIX)
        objective.getScore(entry).score = score
    }

    override fun hideNameTagsFromOthers(team: Team) {
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.FOR_OTHER_TEAMS)
    }

    private companion object {
        const val MAX_PREFIX = 64
    }
}
