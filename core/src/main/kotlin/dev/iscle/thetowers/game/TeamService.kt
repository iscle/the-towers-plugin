package dev.iscle.thetowers.game

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.BlockPos
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.GameState
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.model.TowersPlayer
import dev.iscle.thetowers.platform.PlayerAdapter
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.ui.SidebarService
import dev.iscle.thetowers.util.fullReset
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.World
import org.bukkit.entity.Player
import kotlin.math.abs

class TeamService(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val registry: PlayerRegistry,
    private val arena: ArenaService,
    private val loadouts: LoadoutService,
    private val sidebar: SidebarService,
    private val messages: Messages,
    private val playerAdapter: PlayerAdapter,
) {
    var onReadyChanged: (() -> Unit)? = null

    var onMidMatchJoin: ((Player, GameTeam) -> Unit)? = null

    fun sendToLobby(player: Player) {
        val session = registry.require(player)
        if (session.observer) playerAdapter.clearSpectator(player, otherPlayers(player))
        registry.setTeam(session, null)
        session.ready = false
        session.respawning = false
        player.fullReset(GameMode.ADVENTURE, playerAdapter)
        player.teleport(arena.lobbySpawn)
        loadouts.applyLobby(player)
        sidebar.updateNameTag(player)
        session.sidebarDirty = true
    }

    fun joinTeam(player: Player, requested: GameTeam?): Boolean {
        val session = registry.require(player)
        if (!context.state.acceptsJoins) {
            messages.send(player, "match.not-running")
            return false
        }
        if (context.state == GameState.RUNNING && session.playing) {
            messages.send(player, "team.cannot-switch-mid-match")
            return false
        }
        val team = requested ?: registry.smallestTeam()
        if (session.team == team) {
            messages.send(player, "team.already-in")
            return false
        }
        if (!isBalanced(team, session)) {
            messages.send(player, "team.balance")
            return false
        }

        registry.setTeam(session, team)
        session.ready = false
        sidebar.updateNameTag(player)
        session.sidebarDirty = true
        messages.broadcast("team.joined", "player" to player.name, "team" to team.coloredName)

        when (context.state) {
            GameState.RUNNING -> onMidMatchJoin?.invoke(player, team)
            else -> moveToReadyRoom(player, team)
        }
        onReadyChanged?.invoke()
        return true
    }

    fun leaveTeam(player: Player): Boolean {
        val session = registry.find(player) ?: return false
        if (session.observer) {
            leaveObserver(player)
            return true
        }
        val team = session.team ?: return false
        messages.broadcast("team.left", "player" to player.name, "team" to team.coloredName)
        sendToLobby(player)
        onReadyChanged?.invoke()
        return true
    }

    fun announceRejoin(player: Player, team: GameTeam) {
        messages.broadcast("team.rejoined", "player" to player.name, "team" to team.coloredName)
    }

    fun returnObserver(player: Player) {
        val session = registry.find(player) ?: return
        if (!session.observer) return
        player.fullReset(GameMode.ADVENTURE, playerAdapter)
        player.teleport(arena.observerSpawn)
        loadouts.applyObserver(player, otherPlayers(player))
    }

    fun joinObserver(player: Player) {
        val session = registry.require(player)
        if (session.team != null) leaveTeam(player)
        registry.setObserver(session)
        session.ready = false
        player.fullReset(GameMode.ADVENTURE, playerAdapter)
        player.teleport(arena.observerSpawn)
        loadouts.applyObserver(player, otherPlayers(player))
        sidebar.updateNameTag(player)
        session.sidebarDirty = true
        messages.send(player, "observer.joined")
    }

    fun leaveObserver(player: Player) {
        val session = registry.find(player) ?: return
        if (!session.observer) return
        registry.setTeam(session, null)
        playerAdapter.clearSpectator(player, otherPlayers(player))
        player.fullReset(GameMode.ADVENTURE, playerAdapter)
        player.teleport(arena.observerExit)
        loadouts.applyLobby(player)
        sidebar.updateNameTag(player)
        messages.send(player, "observer.left")
    }

    private fun otherPlayers(player: Player): Collection<Player> =
        Bukkit.getOnlinePlayers().filter { it.uniqueId != player.uniqueId }

    fun moveToReadyRoom(player: Player, team: GameTeam) {
        player.fullReset(GameMode.ADVENTURE, playerAdapter)
        player.teleport(arena.readyRoom(team))
        loadouts.applyLobby(player)
    }

    fun setReady(player: Player, ready: Boolean) {
        val session = registry.find(player) ?: return
        val team = session.team ?: return
        if (session.ready == ready) return
        session.ready = ready
        val path = if (ready) "ready.marked" else "ready.unmarked"
        messages.broadcast(path, "team" to team.coloredName)
        onReadyChanged?.invoke()
    }

    /** Plates only fire when first pressed, so hopping off and back on would be missed without this. */
    fun refreshReadyFlags() {
        val world = arena.world ?: return
        for (team in GameTeam.entries) {
            val pad = config.pads.ready.getValue(team)
            for (session in registry.roster(team).toList()) {
                val player = registry.bukkit(session) ?: continue
                setReady(player, player.isStandingOn(world, pad))
            }
        }
    }

    private fun Player.isStandingOn(world: World, pad: BlockPos): Boolean {
        if (this.world != world) return false
        val location = location
        return location.blockX == pad.x &&
            location.blockZ == pad.z &&
            location.blockY in (pad.y - 1)..(pad.y + 1)
    }

    fun isTeamReady(team: GameTeam): Boolean {
        val roster = registry.roster(team)
        if (roster.size < config.match.minPlayersPerTeam) return false
        return roster.any { it.ready }
    }

    fun bothTeamsReady(): Boolean = GameTeam.entries.all { isTeamReady(it) }

    fun clearReady() {
        registry.all.forEach { it.ready = false }
    }

    /** Rejects joins that would put a team more than one player ahead. */
    private fun isBalanced(target: GameTeam, session: TowersPlayer): Boolean {
        val current = session.team
        val targetSize = registry.size(target) + 1
        val otherSize = registry.size(target.opposite) - (if (current == target.opposite) 1 else 0)
        return abs(targetSize - otherSize) <= 1 || targetSize <= otherSize
    }
}
