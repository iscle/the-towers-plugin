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
        teams.joinTeam(player, raw?.let { messages.findTeam(it) })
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
                    messages.send(sender, "stats.none")
                    return@sync
                }
                messages.send(sender, "stats.header", "player" to found.name)
                listOf(
                    "matches" to found.matches,
                    "wins" to found.wins,
                    "points" to found.points,
                    "kills" to found.kills,
                    "deaths" to found.deaths,
                    "kd" to String.format("%.2f", found.kdr),
                ).forEach { (label, value) ->
                    sender.sendMessage(
                        messages.raw("stats.line", "label" to messages.raw("stats.labels.$label"), "value" to value),
                    )
                }
            }
        }
    }

    private fun top(sender: CommandSender) {
        scheduler.async {
            val rows = stats.topByPoints(10)
            scheduler.sync {
                sender.sendMessage(messages.raw("top.header"))
                rows.forEachIndexed { index, row ->
                    sender.sendMessage(
                        messages.raw(
                            "top.line",
                            "rank" to index + 1, "player" to row.name, "points" to row.points, "wins" to row.wins,
                        ),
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
            if (template.exists) {
                messages.send(sender, "template.present", "path" to template.templateDir.absolutePath)
            } else {
                messages.send(sender, "template.missing")
            }
            return
        }
        if (!arena.isReady) {
            messages.send(sender, "general.world-not-loaded")
            return
        }
        captureTemplate(sender)
    }

    private fun captureTemplate(sender: CommandSender) {
        messages.send(sender, "template.capturing")
        host.captureWorldTemplate { ok ->
            messages.send(sender, if (ok) "template.captured" else "template.failed")
        }
    }

    private fun purgeLegacy(sender: CommandSender, args: List<String>) {
        val dryRun = args.firstOrNull()?.lowercase() != "confirm"
        if (!dryRun && context.state != GameState.LOBBY) {
            messages.send(sender, "general.match-in-progress")
            return
        }
        val report = legacy.purge(dryRun)
        messages.send(
            sender,
            if (dryRun) "purge.preview" else "purge.done",
            "blocks" to report.blocksRemoved, "objectives" to report.objectivesRemoved,
        )
        // Otherwise the next reset would bring everything back.
        if (report.blocksRemoved > 0 && !dryRun) captureTemplate(sender)
    }

    private fun setTeam(sender: CommandSender, args: List<String>) {
        if (args.size < 2) {
            messages.send(sender, "general.setteam-usage")
            return
        }
        val target = Bukkit.getPlayerExact(args[0]) ?: run {
            messages.send(sender, "general.player-not-online")
            return
        }
        when (val id = args[1].lowercase()) {
            "none", "lobby" -> teams.sendToLobby(target)
            else -> {
                val team = messages.findTeam(id) ?: run {
                    messages.send(sender, "general.unknown-team", "team" to id)
                    return
                }
                teams.joinTeam(target, team)
            }
        }
    }

    private fun reload(sender: CommandSender) {
        host.reloadMessages()
        messages.send(sender, "general.reloaded")
    }

    private fun status(sender: CommandSender) {
        fun teamStatus(team: GameTeam) =
            messages.raw("status.team", "points" to scores.points(team), "players" to registry.size(team))

        sender.sendMessage(messages.raw("status.header"))
        listOf(
            messages.raw("status.labels.state") to messages.raw("status.states.${context.state.name.lowercase()}"),
            messages.raw("status.labels.world") to (arena.world?.name ?: messages.raw("status.not-loaded")),
            messages.raw("status.labels.platform") to platformName,
            messages.raw("status.labels.reset") to resetCoordinator.activeStrategy().id,
            messages.plainTeamName(GameTeam.RED) to teamStatus(GameTeam.RED),
            messages.plainTeamName(GameTeam.BLUE) to teamStatus(GameTeam.BLUE),
            messages.raw("status.labels.observers") to registry.observerList().size,
            messages.raw("status.labels.chests") to containers.size,
        ).forEach { (label, value) ->
            sender.sendMessage(messages.raw("status.line", "label" to label, "value" to value))
        }
    }

    private fun help(sender: CommandSender) {
        sender.sendMessage(messages.raw("help.header"))
        for (sub in SUBCOMMANDS) {
            if (!sub.allowedFor(sender)) continue
            sender.sendMessage(messages.raw("help.line", "command" to messages.raw("help.commands.${sub.name}")))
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
                "join" -> teamNames().filter { it.startsWith(args[1], ignoreCase = true) }
                "setteam", "stats" -> Bukkit.getOnlinePlayers().map { it.name }
                    .filter { it.startsWith(args[1], ignoreCase = true) }

                "purge-legacy" -> listOf("confirm").filter { it.startsWith(args[1], ignoreCase = true) }
                "template" -> listOf("capture").filter { it.startsWith(args[1], ignoreCase = true) }
                else -> emptyList()
            }

            3 -> if (args[0].equals("setteam", true)) {
                (teamNames() + "none").filter { it.startsWith(args[2], ignoreCase = true) }
            } else emptyList()

            else -> emptyList()
        }
    }

    private fun teamNames() = GameTeam.entries.map { messages.plainTeamName(it).lowercase() }

    private class Subcommand(
        val name: String,
        val permission: String? = null,
        val alias: String? = null,
    ) {
        fun allowedFor(sender: CommandSender) = permission == null || sender.hasPermission(permission)
    }

    private companion object {
        val SUBCOMMANDS = listOf(
            Subcommand("help"),
            Subcommand("join", Permissions.PLAY),
            Subcommand("leave"),
            Subcommand("observe", Permissions.OBSERVE, alias = "spectate"),
            Subcommand("ready"),
            Subcommand("status"),
            Subcommand("stats"),
            Subcommand("top"),

            Subcommand("start", "towers.start"),
            Subcommand("stop", "towers.stop", alias = "abort"),
            Subcommand("reset", "towers.reset"),
            Subcommand("setteam", "towers.setteam"),
            Subcommand("template", "towers.template"),
            Subcommand("baseline", "towers.baseline"),
            Subcommand("purge-legacy", "towers.purge-legacy"),
            Subcommand("reload", "towers.reload"),
        )
    }
}
