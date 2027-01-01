package dev.iscle.thetowers.command

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.arena.reset.ContainerSnapshotService
import dev.iscle.thetowers.arena.reset.LegacyCleanupService
import dev.iscle.thetowers.arena.reset.MapResetCoordinator
import dev.iscle.thetowers.arena.reset.WorldTemplateService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.GameManager
import dev.iscle.thetowers.game.MatchContext
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.ScoreService
import dev.iscle.thetowers.game.TeamService
import dev.iscle.thetowers.model.GameState
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.storage.PlayerStatsRepository
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.util.Permissions
import dev.iscle.thetowers.util.Scheduler
import org.bukkit.Bukkit
import org.bukkit.ChatColor
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

class TowersCommand(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val teams: TeamService,
    private val scores: ScoreService,
    private val game: GameManager,
    private val containers: ContainerSnapshotService,
    private val legacy: LegacyCleanupService,
    private val stats: PlayerStatsRepository,
    private val messages: Messages,
    private val scheduler: Scheduler,
    private val resetCoordinator: MapResetCoordinator,
    private val template: WorldTemplateService,
    private val platformName: String,
    private val host: Host,
) : CommandExecutor, TabCompleter {
    interface Host {
        fun captureWorldTemplate(onDone: (Boolean) -> Unit)

        fun reloadMessages()
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        val name = args.firstOrNull()?.lowercase() ?: "help"
        val rest = args.drop(1)
        val sub = SUBCOMMANDS.find { name == it.name || name == it.alias } ?: run {
            messages.send(sender, "general.unknown-subcommand")
            return true
        }
        if (sub.permission != null && !messages.checkPermission(sender, sub.permission)) return true

        when (sub.name) {
            "help" -> help(sender)
            "status" -> status(sender)
            "join" -> playerOnly(sender) { join(it, rest.firstOrNull()) }
            "leave" -> playerOnly(sender) { if (!teams.leaveTeam(it)) teams.sendHome(it) }
            "observe" -> playerOnly(sender) { teams.joinObserver(it) }
            "ready" -> playerOnly(sender) { ready(it) }
            "stats" -> stats(sender, rest.firstOrNull())
            "top" -> top(sender)

            "start" -> start(sender)
            "stop" -> game.abort()
            "reset" -> reset(sender)
            "setteam" -> setTeam(sender, rest)
            "template" -> template(sender, rest)
            "baseline" -> baseline(sender)
            "purge-legacy" -> purgeLegacy(sender, rest)
            "reload" -> reload(sender)
        }
        return true
    }

    private fun join(player: Player, raw: String?) {
        teams.joinTeam(player, raw?.let { GameTeam.byId(it) })
    }

    private fun ready(player: Player) {
        val session = registry.find(player) ?: return
        if (session.team == null) {
            messages.send(player, "ready.need-players", "count" to config.match.minPlayersPerTeam)
            return
        }
        teams.setReady(player, !session.ready)
    }

    private fun stats(sender: CommandSender, name: String?) {
        val online = name?.let { Bukkit.getPlayerExact(it) } ?: (sender as? Player)
        if (online == null && name == null) {
            messages.send(sender, "general.players-only")
            return
        }
        scheduler.async {
            @Suppress("DEPRECATION")
            // Looking up an offline player can call Mojang's API.
            val uuid = online?.uniqueId ?: Bukkit.getOfflinePlayer(name!!).uniqueId
            val found = stats.find(uuid)
            scheduler.sync {
                if (found == null) {
                    sender.sendMessage("${ChatColor.GRAY}No statistics recorded yet.")
                    return@sync
                }
                messages.send(sender, "stats.header", "player" to found.name)
                listOf(
                    "Matches" to found.matches,
                    "Wins" to found.wins,
                    "Points" to found.points,
                    "Kills" to found.kills,
                    "Deaths" to found.deaths,
                    "K/D" to String.format("%.2f", found.kdr),
                ).forEach { (label, value) ->
                    sender.sendMessage(messages.raw("stats.line", "label" to label, "value" to value))
                }
            }
        }
    }

    private fun top(sender: CommandSender) {
        scheduler.async {
            val rows = stats.topByPoints(10)
            scheduler.sync {
                sender.sendMessage("${ChatColor.AQUA}Top players by points")
                rows.forEachIndexed { index, row ->
                    sender.sendMessage(
                        "${ChatColor.DARK_GRAY}${index + 1}. ${ChatColor.WHITE}${row.name}" +
                            "${ChatColor.GRAY} - ${row.points} pts, ${row.wins} wins",
                    )
                }
            }
        }
    }

    private fun start(sender: CommandSender) {
        if (!game.startMatch()) messages.send(sender, "match.already-running")
    }

    private fun reset(sender: CommandSender) {
        if (!game.beginReset()) messages.send(sender, "reset.already-running")
    }

    private fun baseline(sender: CommandSender) {
        if (!arena.isReady) {
            messages.send(sender, "general.world-not-loaded")
            return
        }
        containers.captureBaseline { count ->
            messages.send(sender, "reset.baseline-saved", "count" to count)
        }
    }

    private fun template(sender: CommandSender, args: List<String>) {
        if (args.firstOrNull()?.lowercase() != "capture") {
            val state = if (template.exists) "present at ${template.templateDir.absolutePath}" else "MISSING"
            sender.sendMessage(
                "${ChatColor.GRAY}Pristine template: $state. Run /towers template capture to " +
                    "(re)create it - only ever do that while the map is untouched.",
            )
            return
        }
        if (!arena.isReady) {
            messages.send(sender, "general.world-not-loaded")
            return
        }
        captureTemplate(sender)
    }

    private fun captureTemplate(sender: CommandSender) {
        sender.sendMessage("${ChatColor.GRAY}Saving the world and capturing the template...")
        host.captureWorldTemplate { ok ->
            sender.sendMessage(
                if (ok) "${ChatColor.GREEN}Template captured."
                else "${ChatColor.RED}Template capture failed; see console.",
            )
        }
    }

    private fun purgeLegacy(sender: CommandSender, args: List<String>) {
        val dryRun = args.firstOrNull()?.lowercase() != "confirm"
        if (!dryRun && context.state != GameState.LOBBY) {
            messages.send(sender, "general.match-in-progress")
            return
        }
        val report = legacy.purge(dryRun)
        val verb = if (dryRun) "Would remove" else "Removed"
        sender.sendMessage(
            "${ChatColor.GRAY}$verb ${report.blocksRemoved} machinery block(s) and " +
                "${report.objectivesRemoved} legacy objective(s)." +
                if (dryRun) " Run /towers purge-legacy confirm to apply." else "",
        )
        // Otherwise the next reset would bring everything back.
        if (report.blocksRemoved > 0 && !dryRun) captureTemplate(sender)
    }

    private fun setTeam(sender: CommandSender, args: List<String>) {
        if (args.size < 2) {
            sender.sendMessage("${ChatColor.RED}Usage: /towers setteam <player> <red|blue|none>")
            return
        }
        val target = Bukkit.getPlayerExact(args[0]) ?: run {
            sender.sendMessage("${ChatColor.RED}Player not online.")
            return
        }
        when (val id = args[1].lowercase()) {
            "none", "lobby" -> teams.sendToLobby(target)
            else -> {
                val team = GameTeam.byId(id) ?: run {
                    sender.sendMessage("${ChatColor.RED}Unknown team '$id'.")
                    return
                }
                teams.joinTeam(target, team)
            }
        }
    }

    private fun reload(sender: CommandSender) {
        host.reloadMessages()
        sender.sendMessage("${ChatColor.GREEN}Messages reloaded.")
    }

    private fun status(sender: CommandSender) {
        sender.sendMessage("${ChatColor.AQUA}The Towers")
        listOf(
            "State" to context.state.name,
            "World" to (arena.world?.name ?: "not loaded"),
            "Platform" to platformName,
            "Reset strategy" to resetCoordinator.activeStrategy().id,
            "Red" to "${scores.points(GameTeam.RED)} pts / ${registry.size(GameTeam.RED)} players",
            "Blue" to "${scores.points(GameTeam.BLUE)} pts / ${registry.size(GameTeam.BLUE)} players",
            "Observers" to registry.observerList().size,
            "Container baseline" to if (containers.isLoaded) "${containers.size} containers" else "missing",
        ).forEach { (label, value) ->
            sender.sendMessage("${ChatColor.GRAY}$label: ${ChatColor.WHITE}$value")
        }
    }

    private fun help(sender: CommandSender) {
        sender.sendMessage("${ChatColor.AQUA}The Towers commands")
        for (sub in SUBCOMMANDS) {
            if (!sub.allowedFor(sender)) continue
            sender.sendMessage("${ChatColor.WHITE}/towers ${sub.usage}${ChatColor.GRAY} - ${sub.description}")
        }
    }

    private inline fun playerOnly(sender: CommandSender, action: (Player) -> Unit) {
        val player = sender as? Player ?: run { messages.send(sender, "general.players-only"); return }
        action(player)
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>,
    ): List<String> {
        if (args.size > 1 && SUBCOMMANDS.none { it.name.equals(args[0], true) && it.allowedFor(sender) }) {
            return emptyList()
        }
        return when (args.size) {
            1 -> SUBCOMMANDS.filter { it.allowedFor(sender) }.map { it.name }
                .filter { it.startsWith(args[0], ignoreCase = true) }

            2 -> when (args[0].lowercase()) {
                "join" -> listOf("red", "blue").filter { it.startsWith(args[1], ignoreCase = true) }
                "setteam", "stats" -> Bukkit.getOnlinePlayers().map { it.name }
                    .filter { it.startsWith(args[1], ignoreCase = true) }

                "purge-legacy" -> listOf("confirm").filter { it.startsWith(args[1], ignoreCase = true) }
                "template" -> listOf("capture").filter { it.startsWith(args[1], ignoreCase = true) }
                else -> emptyList()
            }

            3 -> if (args[0].equals("setteam", true)) {
                listOf("red", "blue", "none").filter { it.startsWith(args[2], ignoreCase = true) }
            } else emptyList()

            else -> emptyList()
        }
    }

    private class Subcommand(
        val usage: String,
        val description: String,
        val permission: String? = null,
        val alias: String? = null,
    ) {
        val name = usage.substringBefore(' ')

        fun allowedFor(sender: CommandSender) = permission == null || sender.hasPermission(permission)
    }

    private companion object {
        val SUBCOMMANDS = listOf(
            Subcommand("help", "Show this list"),
            Subcommand("join [red|blue]", "Join a team, or the smaller one", Permissions.PLAY),
            Subcommand("leave", "Leave your team, or the game if you are in the lobby"),
            Subcommand("observe", "Go to the observer deck", Permissions.OBSERVE, alias = "spectate"),
            Subcommand("ready", "Toggle whether you are ready"),
            Subcommand("status", "Show the match state and scores"),
            Subcommand("stats [player]", "Show a player's statistics"),
            Subcommand("top", "Show the points leaderboard"),

            Subcommand("start", "Start a match now", "towers.start"),
            Subcommand("stop", "Abort the match and reset the map", "towers.stop", alias = "abort"),
            Subcommand("reset", "Reset the map now", "towers.reset"),
            Subcommand("setteam <player> <red|blue|none>", "Move a player to a team", "towers.setteam"),
            Subcommand("template [capture]", "Show or replace the clean copy of the map", "towers.template"),
            Subcommand("baseline", "Save the current chest contents", "towers.baseline"),
            Subcommand("purge-legacy [confirm]", "Remove the map's old command blocks", "towers.purge-legacy"),
            Subcommand("reload", "Reload messages.yml", "towers.reload"),
        )
    }
}
