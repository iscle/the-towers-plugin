package dev.iscle.thetowers.command

import dev.iscle.thetowers.TheTowersPlugin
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
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.storage.PlayerStatsRepository
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.util.Scheduler
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

/** Single entry point for `/towers`. */
@SingleIn(AppScope::class)
@Inject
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
    private val plugin: TheTowersPlugin,
) : CommandExecutor, TabCompleter {

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        val sub = args.firstOrNull()?.lowercase() ?: "help"
        val rest = args.drop(1)
        when (sub) {
            "help" -> help(sender)
            "status" -> status(sender)
            "join" -> playerOnly(sender) { join(it, rest.firstOrNull()) }
            "leave" -> playerOnly(sender) { teams.leaveTeam(it) }
            "observe", "spectate" -> playerOnly(sender) { teams.joinObserver(it) }
            "ready" -> playerOnly(sender) { ready(it) }
            "stats" -> stats(sender, rest.firstOrNull())
            "top" -> top(sender)

            "start" -> admin(sender) { start(sender) }
            "stop", "abort" -> admin(sender) { game.abort() }
            "reset" -> admin(sender) { reset(sender) }
            "baseline" -> admin(sender) { baseline(sender) }
            "template" -> admin(sender) { template(sender, rest) }
            "purge-legacy" -> admin(sender) { purgeLegacy(sender, rest) }
            "setteam" -> admin(sender) { setTeam(sender, rest) }
            "reload" -> admin(sender) { reload(sender) }
            else -> messages.send(sender, "general.unknown-subcommand")
        }
        return true
    }

    // -------------------------------------------------------------- player

    private fun join(player: Player, raw: String?) {
        val team = raw?.let { GameTeam.byId(it) }
        teams.joinTeam(player, team)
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
            // Resolving an offline name hits Mojang's API, so it stays off the
            // main thread.
            @Suppress("DEPRECATION")
            val uuid = online?.uniqueId ?: Bukkit.getOfflinePlayer(name!!).uniqueId
            val found = stats.find(uuid)
            scheduler.sync {
                if (found == null) {
                    messages.sendRaw(sender, Component.text("No statistics recorded yet.", NamedTextColor.GRAY))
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
                    messages.sendRaw(sender, messages.raw("stats.line", "label" to label, "value" to value))
                }
            }
        }
    }

    private fun top(sender: CommandSender) {
        scheduler.async {
            val rows = stats.topByPoints(10)
            scheduler.sync {
                messages.sendRaw(sender, Component.text("Top players by points", NamedTextColor.AQUA))
                rows.forEachIndexed { index, row ->
                    messages.sendRaw(
                        sender,
                        Component.text("${index + 1}. ", NamedTextColor.DARK_GRAY)
                            .append(Component.text(row.name, NamedTextColor.WHITE))
                            .append(Component.text(" - ${row.points} pts, ${row.wins} wins", NamedTextColor.GRAY)),
                    )
                }
            }
        }
    }

    // --------------------------------------------------------------- admin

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

    private fun purgeLegacy(sender: CommandSender, args: List<String>) {
        val dryRun = args.firstOrNull()?.lowercase() != "confirm"
        val report = legacy.purge(dryRun)
        val verb = if (dryRun) "Would remove" else "Removed"
        messages.sendRaw(
            sender,
            Component.text(
                "$verb ${report.blocksRemoved} machinery block(s) and " +
                    "${report.objectivesRemoved} legacy objective(s)." +
                    if (dryRun) " Run /towers purge-legacy confirm to apply." else "",
                NamedTextColor.GRAY,
            ),
        )
    }

    private fun setTeam(sender: CommandSender, args: List<String>) {
        if (args.size < 2) {
            messages.sendRaw(sender, Component.text("Usage: /towers setteam <player> <red|blue|none>", NamedTextColor.RED))
            return
        }
        val target = Bukkit.getPlayerExact(args[0]) ?: run {
            messages.sendRaw(sender, Component.text("Player not online.", NamedTextColor.RED))
            return
        }
        when (val id = args[1].lowercase()) {
            "none", "lobby" -> teams.sendToLobby(target)
            else -> {
                val team = GameTeam.byId(id) ?: run {
                    messages.sendRaw(sender, Component.text("Unknown team '$id'.", NamedTextColor.RED))
                    return
                }
                teams.joinTeam(target, team)
            }
        }
    }

    private fun template(sender: CommandSender, args: List<String>) {
        if (args.firstOrNull()?.lowercase() != "capture") {
            val state = if (template.exists) "present at ${template.templateDir.absolutePath}" else "MISSING"
            messages.sendRaw(
                sender,
                Component.text(
                    "Pristine template: $state. Run /towers template capture to (re)create it " +
                        "- only ever do that while the map is untouched.",
                    NamedTextColor.GRAY,
                ),
            )
            return
        }
        if (!arena.isReady) {
            messages.send(sender, "general.world-not-loaded")
            return
        }
        messages.sendRaw(sender, Component.text("Saving the world and capturing the template...", NamedTextColor.GRAY))
        plugin.captureWorldTemplate { ok ->
            messages.sendRaw(
                sender,
                if (ok) Component.text("Template captured.", NamedTextColor.GREEN)
                else Component.text("Template capture failed; see console.", NamedTextColor.RED),
            )
        }
    }

    private fun reload(sender: CommandSender) {
        plugin.reloadMessages()
        messages.sendRaw(sender, Component.text("Configuration reloaded.", NamedTextColor.GREEN))
    }

    // ---------------------------------------------------------------- output

    private fun status(sender: CommandSender) {
        messages.sendRaw(sender, Component.text("The Towers", NamedTextColor.AQUA))
        val lines = listOf(
            "State" to context.state.name,
            "World" to (arena.world?.name ?: "not loaded"),
            "Reset strategy" to resetCoordinator.activeStrategy().id,
            "Red" to "${scores.points(GameTeam.RED)} pts / ${registry.size(GameTeam.RED)} players",
            "Blue" to "${scores.points(GameTeam.BLUE)} pts / ${registry.size(GameTeam.BLUE)} players",
            "Observers" to registry.observerList().size,
            "Container baseline" to if (containers.isLoaded) "${containers.size} containers" else "missing",
        )
        lines.forEach { (label, value) ->
            messages.sendRaw(
                sender,
                Component.text("$label: ", NamedTextColor.GRAY).append(Component.text("$value", NamedTextColor.WHITE)),
            )
        }
    }

    private fun help(sender: CommandSender) {
        messages.sendRaw(sender, Component.text("The Towers commands", NamedTextColor.AQUA))
        PLAYER_HELP.forEach { messages.sendRaw(sender, line(it.first, it.second)) }
        if (sender.hasPermission("towers.admin")) {
            messages.sendRaw(sender, Component.text("Admin", NamedTextColor.AQUA))
            ADMIN_HELP.forEach { messages.sendRaw(sender, line(it.first, it.second)) }
        }
    }

    private fun line(usage: String, description: String): Component =
        Component.text("/towers $usage", NamedTextColor.WHITE)
            .append(Component.text(" - $description", NamedTextColor.GRAY))

    // ------------------------------------------------------------- plumbing

    private inline fun playerOnly(sender: CommandSender, action: (Player) -> Unit) {
        val player = sender as? Player ?: run { messages.send(sender, "general.players-only"); return }
        action(player)
    }

    private inline fun admin(sender: CommandSender, action: () -> Unit) {
        if (!sender.hasPermission("towers.admin")) {
            messages.send(sender, "general.no-permission")
            return
        }
        action()
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>,
    ): List<String> {
        val admin = sender.hasPermission("towers.admin")
        return when (args.size) {
            1 -> {
                val options = PLAYER_SUBS + if (admin) ADMIN_SUBS else emptyList()
                options.filter { it.startsWith(args[0], ignoreCase = true) }
            }

            2 -> when (args[0].lowercase()) {
                "join" -> listOf("red", "blue").filter { it.startsWith(args[1], ignoreCase = true) }
                "setteam" -> Bukkit.getOnlinePlayers().map { it.name }
                    .filter { it.startsWith(args[1], ignoreCase = true) }

                "stats" -> Bukkit.getOnlinePlayers().map { it.name }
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

    private companion object {
        val PLAYER_SUBS = listOf("help", "status", "join", "leave", "observe", "ready", "stats", "top")
        val ADMIN_SUBS =
            listOf("start", "stop", "reset", "baseline", "template", "purge-legacy", "setteam", "reload")

        val PLAYER_HELP = listOf(
            "join [red|blue]" to "Join a team (auto-balances when omitted)",
            "leave" to "Return to the lobby",
            "observe" to "Move to the observer deck",
            "ready" to "Toggle your ready flag",
            "status" to "Show the current match state",
            "stats [player]" to "Show lifetime statistics",
            "top" to "Show the points leaderboard",
        )

        val ADMIN_HELP = listOf(
            "start" to "Force-start a match",
            "stop" to "Abort the running match and reset",
            "reset" to "Roll the map back now",
            "baseline" to "Re-capture the pristine chest contents",
            "template [capture]" to "Inspect or re-capture the pristine world template",
            "purge-legacy [confirm]" to "Strip the original command-block machinery",
            "setteam <player> <team>" to "Move a player to a team",
            "reload" to "Reload config.yml and messages.yml",
        )
    }
}
