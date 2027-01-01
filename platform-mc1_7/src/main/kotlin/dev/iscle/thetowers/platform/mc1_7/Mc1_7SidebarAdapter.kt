package dev.iscle.thetowers.platform.mc1_7

import dev.iscle.thetowers.platform.SidebarAdapter
import org.bukkit.ChatColor
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

/** Sidebar rows are limited to 16 characters, so the text goes in a team's prefix and suffix. */
class Mc1_7SidebarAdapter : SidebarAdapter {
    override val maxPrefixLength: Int get() = 16

    override fun setLine(scoreboard: Scoreboard, objective: Objective, score: Int, text: String) {
        val entry = entryKey(score)
        val team = scoreboard.getTeam(teamName(score)) ?: scoreboard.registerNewTeam(teamName(score))
        if (!team.hasEntry(entry)) team.addEntry(entry)

        val (prefix, suffix) = splitSidebarLine(text, MAX)
        team.prefix = prefix
        team.suffix = suffix
        objective.getScore(entry).score = score
    }

    override fun clearLine(scoreboard: Scoreboard, objective: Objective, score: Int) {
        val entry = entryKey(score)
        scoreboard.resetScores(entry)
        scoreboard.getTeam(teamName(score))?.unregister()
    }

    override fun hideNameTagsFromOthers(team: Team) = Unit

    /** An invisible name that is unique to the row. */
    private fun entryKey(score: Int): String {
        val codes = ChatColor.values()
        val first = codes[score % codes.size]
        val second = codes[(score / codes.size) % codes.size]
        return "$first$second${ChatColor.RESET}"
    }

    private fun teamName(score: Int): String = "tt_line_$score"

    private companion object {
        const val MAX = 16
    }
}

internal fun splitSidebarLine(text: String, max: Int = 16): Pair<String, String> {
    if (text.length <= max) return text to ""
    var cut = max
    // Don't cut a colour code in half.
    if (text[cut - 1] == ChatColor.COLOR_CHAR) cut--
    val prefix = text.substring(0, cut)
    val carried = ChatColor.getLastColors(prefix)
    return prefix to (carried + text.substring(cut)).take(max)
}
