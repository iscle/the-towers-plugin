package dev.iscle.thetowers.platform.legacy

import dev.iscle.thetowers.platform.SidebarAdapter
import org.bukkit.ChatColor
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

/**
 * Sidebar lines on 1.7.10 - 1.12.
 *
 * A sidebar row is a fake player name, and before 1.13 that name is capped at
 * 16 characters. The standard workaround, used here, is to make the entry a
 * unique invisible key built from colour codes and hang the visible text off
 * the team prefix and suffix, giving 16 + 16 characters of real text per row.
 */
class LegacySidebarAdapter : SidebarAdapter {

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

    /** No name-tag visibility control exists in the 1.7.10 API. */
    override fun hideNameTagsFromOthers(team: Team) = Unit

    /**
     * A per-row entry that renders as nothing.
     *
     * Colour codes are invisible but still count towards uniqueness, which is
     * exactly what a scoreboard entry needs.
     */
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

/**
 * Splits a sidebar line across a 16-character team prefix and suffix.
 *
 * Extracted so it can be unit tested: it is the fiddliest piece of
 * legacy-only code in the plugin, and getting it wrong shows up as garbled
 * text on exactly the servers that are hardest to test on.
 */
internal fun splitSidebarLine(text: String, max: Int = 16): Pair<String, String> {
    if (text.length <= max) return text to ""
    var cut = max
    // Never cut between a section sign and the code it introduces.
    if (text[cut - 1] == ChatColor.COLOR_CHAR) cut--
    val prefix = text.substring(0, cut)
    // Formatting does not carry across the prefix/suffix boundary by itself.
    val carried = ChatColor.getLastColors(prefix)
    return prefix to (carried + text.substring(cut)).take(max)
}
