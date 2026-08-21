package dev.iscle.thetowers.ui

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.ScoreService
import dev.iscle.thetowers.model.GameState
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.model.TowersPlayer
import dev.iscle.thetowers.platform.SidebarAdapter
import org.bukkit.Bukkit
import org.bukkit.ChatColor
import org.bukkit.entity.Player
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Scoreboard
import java.util.UUID

/**
 * Per-player sidebar and coloured name tags.
 *
 * Each player gets their own [Scoreboard] so the "you" section can differ, but
 * lines are only rewritten when a value actually changed - the original map
 * pushed a full scoreboard update every single tick.
 *
 * How a line is physically written differs by version (before 1.13 an entry
 * is capped at 16 characters), so that part goes through [SidebarAdapter].
 */
class SidebarService(
    private val config: TowersConfig,
    private val registry: PlayerRegistry,
    private val scores: ScoreService,
    private val messages: Messages,
    private val adapter: SidebarAdapter,
) {
    private val boards = HashMap<UUID, Scoreboard>()
    private var lastSignature: String = ""
    private var lastLineCount: Int = 0

    fun attach(player: Player) {
        val board = Bukkit.getScoreboardManager()?.newScoreboard ?: return
        val objective = board.registerNewObjective(OBJECTIVE, "dummy")
        objective.displayName = messages.raw("sidebar.title").take(32)
        objective.displaySlot = DisplaySlot.SIDEBAR
        registerTeams(board)
        boards[player.uniqueId] = board

        // A fresh board knows nothing about who is on which team, so everyone
        // already online would show up with no colour until they next moved
        // teams. Seed it now.
        for (online in Bukkit.getOnlinePlayers()) {
            val session = registry.find(online) ?: continue
            board.getTeam(session.teamName())?.addEntry(online.name)
        }
        player.scoreboard = board
        render(player)
    }

    fun detach(player: Player) {
        boards.remove(player.uniqueId)
        val main = Bukkit.getScoreboardManager()?.mainScoreboard ?: return
        if (player.isOnline) player.scoreboard = main
    }

    fun detachAll() {
        val main = Bukkit.getScoreboardManager()?.mainScoreboard
        for (uuid in boards.keys.toList()) {
            val player = Bukkit.getPlayer(uuid) ?: continue
            if (main != null) player.scoreboard = main
        }
        boards.clear()
    }

    /** Rebuilds every sidebar, but only if something visible changed. */
    fun refresh(state: GameState) {
        val signature = signature(state)
        val changed = signature != lastSignature
        lastSignature = signature
        for (uuid in boards.keys) {
            val player = Bukkit.getPlayer(uuid) ?: continue
            val session = registry.find(uuid)
            if (changed || session?.sidebarDirty == true) {
                render(player)
                session?.sidebarDirty = false
            }
        }
    }

    fun updateNameTag(player: Player) {
        val session = registry.find(player) ?: return
        val teamName = session.teamName()
        for (board in boards.values) {
            board.teams.forEach { if (it.name.startsWith(ROSTER_PREFIX)) it.removeEntry(player.name) }
            board.getTeam(teamName)?.addEntry(player.name)
        }
    }

    // ------------------------------------------------------------------ internals

    private fun TowersPlayer.teamName(): String = when {
        observer -> OBSERVER_TEAM
        team != null -> ROSTER_PREFIX + team!!.id
        else -> NEUTRAL_TEAM
    }

    private fun registerTeams(board: Scoreboard) {
        for (team in GameTeam.entries) {
            board.registerNewTeam(ROSTER_PREFIX + team.id).apply {
                prefix = "${team.chatColor}"
                setAllowFriendlyFire(config.match.friendlyFire)
                setCanSeeFriendlyInvisibles(true)
            }
        }
        board.registerNewTeam(OBSERVER_TEAM).apply {
            prefix = "${ChatColor.GREEN}"
            adapter.hideNameTagsFromOthers(this)
        }
        board.registerNewTeam(NEUTRAL_TEAM).apply {
            prefix = "${ChatColor.GRAY}"
        }
    }

    private fun render(player: Player) {
        val board = boards[player.uniqueId] ?: return
        val objective = board.getObjective(OBJECTIVE) ?: return
        val session = registry.find(player)

        val divider = messages.raw("sidebar.divider")
        val lines = buildList {
            add(divider)
            add(messages.raw("sidebar.red", "score" to scores.points(GameTeam.RED)))
            add(messages.raw("sidebar.blue", "score" to scores.points(GameTeam.BLUE)))
            add("")
            add(messages.raw("sidebar.target", "points" to config.match.targetPoints))
            if (session != null) {
                add("")
                val teamLabel = session.team?.let { "${it.chatColor}${it.displayName}" }
                    ?: messages.raw(if (session.observer) "sidebar.team-observer" else "sidebar.team-lobby")
                add(messages.raw("sidebar.team", "value" to teamLabel))
                add(messages.raw("sidebar.points", "points" to session.points))
                add(messages.raw("sidebar.kd", "kills" to session.kills, "deaths" to session.deaths))
            }
            add(divider)
        }

        // Scores count down so the first line renders at the top.
        lines.forEachIndexed { index, text ->
            adapter.setLine(board, objective, lines.size - index, text)
        }
        for (stale in lines.size until lastLineCount) {
            adapter.clearLine(board, objective, stale + 1)
        }
        lastLineCount = lines.size
    }

    private fun signature(state: GameState): String =
        "$state:${scores.points(GameTeam.RED)}:${scores.points(GameTeam.BLUE)}"

    private companion object {
        const val OBJECTIVE = "towers"
        const val ROSTER_PREFIX = "tt_"
        const val OBSERVER_TEAM = "tt_observer"
        const val NEUTRAL_TEAM = "tt_neutral"
    }
}
