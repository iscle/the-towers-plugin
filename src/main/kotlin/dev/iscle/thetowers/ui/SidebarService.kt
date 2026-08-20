package dev.iscle.thetowers.ui

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.ScoreService
import dev.iscle.thetowers.model.GameState
import dev.iscle.thetowers.model.GameTeam

import dev.iscle.thetowers.model.TowersPlayer
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Bukkit
import org.bukkit.ChatColor
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Criteria
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team
import java.util.UUID

/**
 * Per-player sidebar and coloured name tags.
 *
 * Each player gets their own [Scoreboard] so the "you" highlight works, but
 * lines are only rewritten when a value actually changed - the original map
 * pushed a full scoreboard update every single tick.
 */
@SingleIn(AppScope::class)
@Inject
class SidebarService(
    private val config: TowersConfig,
    private val registry: PlayerRegistry,
    private val scores: ScoreService,
    private val messages: Messages,
) {
    private val boards = HashMap<UUID, Scoreboard>()
    private var lastSignature: String = ""

    fun attach(player: Player) {
        val board = Bukkit.getScoreboardManager()?.newScoreboard ?: return
        val objective = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY, messages.legacy("sidebar.title"))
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
        render(player, force = true)
    }

    private fun TowersPlayer.teamName(): String = when {
        observer -> OBSERVER_TEAM
        team != null -> team!!.id
        else -> NEUTRAL_TEAM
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
                render(player, force = false)
                session?.sidebarDirty = false
            }
        }
    }

    fun updateNameTag(player: Player) {
        val session = registry.find(player) ?: return
        val teamName = session.teamName()
        for (board in boards.values) {
            board.teams.forEach { it.removeEntry(player.name) }
            board.getTeam(teamName)?.addEntry(player.name)
        }
    }

    // ------------------------------------------------------------------ internals

    private fun registerTeams(board: Scoreboard) {
        for (team in GameTeam.entries) {
            board.registerNewTeam(team.id).apply {
                prefix = "${team.chatColor}"
                color = team.chatColor
                setAllowFriendlyFire(config.match.friendlyFire)
                setCanSeeFriendlyInvisibles(true)
                setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS)
            }
        }
        board.registerNewTeam(OBSERVER_TEAM).apply {
            prefix = "${ChatColor.GREEN}"
            color = ChatColor.GREEN
            setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.FOR_OTHER_TEAMS)
        }
        board.registerNewTeam(NEUTRAL_TEAM).apply {
            prefix = "${ChatColor.GRAY}"
            color = ChatColor.GRAY
        }
    }

    private fun render(player: Player, force: Boolean) {
        val board = boards[player.uniqueId] ?: return
        val objective = board.getObjective(OBJECTIVE) ?: return
        val session = registry.find(player)

        val divider = messages.legacy("sidebar.divider")
        val lines = buildList {
            add(divider)
            add(messages.legacy("sidebar.red", "score" to scores.points(GameTeam.RED)))
            add(messages.legacy("sidebar.blue", "score" to scores.points(GameTeam.BLUE)))
            add("")
            add(messages.legacy("sidebar.target", "points" to config.match.targetPoints))
            if (session != null) {
                add("")
                val teamLabel = session.team?.let { "${it.chatColor}${it.displayName}" }
                    ?: messages.legacy(if (session.observer) "sidebar.team-observer" else "sidebar.team-lobby")
                add(messages.legacy("sidebar.team", "value" to teamLabel))
                add(messages.legacy("sidebar.points", "points" to session.points))
                add(messages.legacy("sidebar.kd", "kills" to session.kills, "deaths" to session.deaths))
            }
            add(divider)
        }

        // Clearing and re-adding every entry would flicker; only touch scores
        // whose text actually differs from what the client already has.
        val existing = board.entries
        val rendered = LinkedHashSet<String>(lines.size)
        lines.forEachIndexed { index, text ->
            // Scoreboard entries must be unique; pad duplicates with colour resets.
            var unique = text
            var pad = 0
            while (!rendered.add(unique)) {
                unique = text + "${ChatColor.RESET}".repeat(++pad)
            }
            objective.getScore(unique).score = lines.size - index
        }
        for (stale in existing) {
            if (stale !in rendered) board.resetScores(stale)
        }
        if (force) player.scoreboard = board
    }

    private fun signature(state: GameState): String =
        "$state:${scores.points(GameTeam.RED)}:${scores.points(GameTeam.BLUE)}"

    private companion object {
        const val OBJECTIVE = "towers"
        const val OBSERVER_TEAM = "zz_observer"
        const val NEUTRAL_TEAM = "zz_neutral"
    }
}
