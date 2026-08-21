package dev.iscle.thetowers.platform

import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

/**
 * Scoreboard details that differ between eras.
 *
 * The big one is line length: before 1.13 a sidebar entry is a fake player
 * name capped at 16 characters, so a longer line has to be split across a
 * team prefix, the entry itself and a suffix. From 1.13 the entry can simply
 * hold the whole string.
 */
interface SidebarAdapter {

    /** Writes one sidebar line at [score], however this version allows. */
    fun setLine(scoreboard: Scoreboard, objective: Objective, score: Int, text: String)

    /** Removes any line previously written at [score]. */
    fun clearLine(scoreboard: Scoreboard, objective: Objective, score: Int)

    /** Name-tag visibility has no equivalent before 1.8; a no-op there. */
    fun hideNameTagsFromOthers(team: Team)

    /** Maximum characters a team prefix accepts on this version. */
    val maxPrefixLength: Int
}
