package dev.iscle.thetowers.platform.mc1_13

import dev.iscle.thetowers.platform.SidebarAdapter
import org.bukkit.ChatColor
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

class Mc1_13SidebarAdapter : SidebarAdapter {
    override val maxPrefixLength: Int get() = 64

    private val entries = HashMap<Int, String>()

    override fun setLine(scoreboard: Scoreboard, objective: Objective, score: Int, text: String) {
        val previous = entries[score]
        val entry = unique(text, score)
        if (previous != null && previous != entry) scoreboard.resetScores(previous)
        entries[score] = entry
        objective.getScore(entry).score = score
    }

    override fun clearLine(scoreboard: Scoreboard, objective: Objective, score: Int) {
        entries.remove(score)?.let(scoreboard::resetScores)
    }

    override fun hideNameTagsFromOthers(team: Team) {
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.FOR_OTHER_TEAMS)
    }

    /** Adds invisible codes, since two rows can't have the same text. */
    private fun unique(text: String, score: Int): String =
        text + "${ChatColor.RESET}".repeat(score % 8 + 1)
}
