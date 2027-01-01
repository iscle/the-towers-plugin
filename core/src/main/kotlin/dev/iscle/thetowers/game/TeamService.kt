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
import org.bukkit.Location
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
    private val savedPlayers: SavedPlayers,
) {
    var onReadyChanged: (() -> Unit)? = null
    var onMidMatchJoin: ((Player, GameTeam) -> Unit)? = null

    /** Brings a player into the game, putting away what they were carrying. */
    fun enter(player: Player): TowersPlayer {
        registry.find(player)?.let { return it }
        savedPlayers.save(player)
        val session = registry.register(player)
        sidebar.attach(player)
        return session
    }

    /** Takes a player out of the game once they have left the arena world. */
    fun exit(player: Player) {
        val session = registry.find(player) ?: return
        if (session.observer) playerAdapter.clearSpectator(player, otherPlayers(player))
        registry.unregister(player)
        sidebar.detach(player)
        savedPlayers.restore(player)
        if (session.team != null) onReadyChanged?.invoke()
    }

    /** Sends a player back to where they joined from. Changing world then takes them out of the game. */
    fun sendHome(player: Player) {
        if (registry.find(player) == null || !arena.isReady) return
        val origin = savedPlayers.origin(player)?.takeIf { it.world != arena.world }
        val fallback = Bukkit.getWorlds().firstOrNull { it != arena.world }?.spawnLocation
        player.teleport(origin ?: fallback ?: return)
    }

    fun sendToLobby(player: Player) {
        val session = enter(player)
        if (session.observer) playerAdapter.clearSpectator(player, otherPlayers(player))
        registry.setTeam(session, null)
        session.ready = false
        session.respawning = false
        enterLobby(player, arena.lobbySpawn)
        sidebar.updateNameTag(player)
        session.sidebarDirty = true
    }

    fun joinTeam(player: Player, requested: GameTeam?): Boolean {
        if (!context.state.acceptsJoins) {
            messages.send(player, "match.not-running")
            return false
        }
        val current = registry.find(player)?.team
        if (context.state == GameState.RUNNING && current != null) {
            messages.send(player, "team.cannot-switch-mid-match")
            return false
        }
        val team = requested ?: registry.smallestTeam()
        if (current == team) {
            messages.send(player, "team.already-in")
            return false
        }
        if (!isBalanced(team, current)) {
            messages.send(player, "team.balance")
            return false
        }

        val session = enter(player)
        if (session.observer) playerAdapter.clearSpectator(player, otherPlayers(player))
        registry.setTeam(session, team)
        session.ready = false
        sidebar.updateNameTag(player)
        session.sidebarDirty = true
        messages.broadcast("team.joined", "player" to player.name, "team" to messages.teamName(team))

        when (context.state) {
            GameState.RUNNING -> onMidMatchJoin?.invoke(player, team)
            else -> enterLobby(player, arena.readyRoom(team))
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
        messages.broadcast("team.left", "player" to player.name, "team" to messages.teamName(team))
        sendToLobby(player)
        onReadyChanged?.invoke()
        return true
    }

    fun announceRejoin(player: Player, team: GameTeam) {
        messages.broadcast("team.rejoined", "player" to player.name, "team" to messages.teamName(team))
    }

    fun returnObserver(player: Player) {
        val session = registry.find(player) ?: return
        if (session.observer) enterObserverDeck(player)
    }

    /** Makes an observer visible again for the celebration. */
    fun revealObserver(player: Player) = playerAdapter.clearSpectator(player, otherPlayers(player))

    fun joinObserver(player: Player) {
        if (!arena.isReady) {
            messages.send(player, "general.world-not-loaded")
            return
        }
        val session = enter(player)
        if (session.team != null) leaveTeam(player)
        registry.setObserver(session)
        session.ready = false
        enterObserverDeck(player)
        sidebar.updateNameTag(player)
        session.sidebarDirty = true
        messages.send(player, "observer.joined")
    }

    fun leaveObserver(player: Player) {
        val session = registry.find(player) ?: return
        if (!session.observer) return
        registry.setTeam(session, null)
        playerAdapter.clearSpectator(player, otherPlayers(player))
        enterLobby(player, arena.observerExit)
        sidebar.updateNameTag(player)
        messages.send(player, "observer.left")
    }

    private fun otherPlayers(player: Player): Collection<Player> =
        Bukkit.getOnlinePlayers().filter { it.uniqueId != player.uniqueId }

    private fun enterLobby(player: Player, destination: Location) {
        player.fullReset(GameMode.ADVENTURE)
        player.teleport(destination)
        loadouts.applyLobby(player)
    }

    private fun enterObserverDeck(player: Player) {
        player.fullReset(GameMode.ADVENTURE)
        player.teleport(arena.observerSpawn)
        loadouts.applyObserver(player, otherPlayers(player))
    }

    fun setReady(player: Player, ready: Boolean) {
        val session = registry.find(player) ?: return
        val team = session.team ?: return
        if (session.ready == ready) return
        session.ready = ready
        val path = if (ready) "ready.marked" else "ready.unmarked"
        messages.broadcast(path, "team" to messages.teamName(team))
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

    private fun isTeamReady(team: GameTeam): Boolean {
        val roster = registry.roster(team)
        if (roster.size < config.match.minPlayersPerTeam) return false
        return roster.any { it.ready }
    }

    fun bothTeamsReady(): Boolean = GameTeam.entries.all { isTeamReady(it) }

    fun clearReady() {
        registry.all.forEach { it.ready = false }
    }

    /** Rejects joins that would put a team more than one player ahead. */
    private fun isBalanced(target: GameTeam, current: GameTeam?): Boolean {
        val targetSize = registry.size(target) + 1
        val otherSize = registry.size(target.opposite) - (if (current == target.opposite) 1 else 0)
        return abs(targetSize - otherSize) <= 1 || targetSize <= otherSize
    }
}
