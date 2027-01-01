package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.arena.reset.MapResetCoordinator
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.GameManager
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.RespawnService
import dev.iscle.thetowers.game.SavedPlayers
import dev.iscle.thetowers.game.TeamService
import dev.iscle.thetowers.storage.PlayerStatsRepository
import dev.iscle.thetowers.ui.SidebarService
import dev.iscle.thetowers.util.Permissions
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent

class ConnectionListener(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val savedPlayers: SavedPlayers,
    private val teams: TeamService,
    private val respawns: RespawnService,
    private val game: GameManager,
    private val reset: MapResetCoordinator,
    private val sidebar: SidebarService,
    private val stats: PlayerStatsRepository,
    private val pads: PadListener,
) : Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onJoin(event: PlayerJoinEvent) = welcome(event.player)

    /** Also called for players who are already online when the plugin is enabled. */
    fun welcome(player: Player) {
        if (!arena.isReady && !reset.isSwappingWorld) {
            // There is no game to go back to, so at least return their things.
            savedPlayers.restore(player)
            return
        }
        if (!belongsInGame(player)) return
        stats.touch(player.uniqueId, player.name)

        val team = if (game.state.isLive) registry.reclaim(player)?.team else null
        if (team != null) {
            sidebar.attach(player)
            sidebar.updateNameTag(player)
            teams.announceRejoin(player, team)
            respawns.scheduleDeploy(player, team)
        } else if (arena.isReady) {
            teams.sendToLobby(player)
        } else {
            // The lobby opens once the world is back.
            teams.enter(player)
        }
    }

    private fun belongsInGame(player: Player): Boolean =
        config.lobby.joinOnLogin || savedPlayers.has(player) || isStrayVisitor(player)

    /** Staff may walk around the map without joining. */
    private fun isStrayVisitor(player: Player): Boolean =
        player.world == arena.world && !player.hasPermission(Permissions.VISIT)

    @EventHandler(priority = EventPriority.MONITOR)
    fun onWorldChange(event: PlayerChangedWorldEvent) {
        if (!arena.isReady || reset.isSwappingWorld) return
        val player = event.player
        if (event.from == arena.world) {
            respawns.cancel(player.uniqueId)
            teams.exit(player)
        } else if (registry.find(player) == null && isStrayVisitor(player)) {
            teams.sendToLobby(player)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        val player = event.player
        pads.forget(player)
        val session = registry.find(player) ?: return
        respawns.cancel(player.uniqueId)
        sidebar.detach(player)
        registry.unregister(player, retain = session.playing && game.state.isLive)
        if (session.playing) game.onRosterChanged()
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onRespawn(event: PlayerRespawnEvent) {
        if (registry.find(event.player) == null || !arena.isReady) return
        event.respawnLocation = respawns.respawnLocation(event.player) ?: arena.lobbySpawn
        respawns.onRespawn(event.player)
    }
}
