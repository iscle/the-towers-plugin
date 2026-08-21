package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.game.GameManager
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.RespawnService
import dev.iscle.thetowers.game.TeamService
import dev.iscle.thetowers.storage.PlayerStatsRepository
import dev.iscle.thetowers.ui.SidebarService
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent

class ConnectionListener(
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val teams: TeamService,
    private val respawns: RespawnService,
    private val game: GameManager,
    private val sidebar: SidebarService,
    private val stats: PlayerStatsRepository,
    private val pads: PadListener,
) : Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        stats.touch(player.uniqueId, player.name)

        // Someone who dropped out of the running match gets their team, their
        // score and their place back.
        val resumed = if (game.state.isLive) registry.reclaim(player) else null
        if (resumed == null) registry.register(player)

        sidebar.attach(player)
        if (!arena.isReady) return

        val team = resumed?.team
        if (team != null) {
            sidebar.updateNameTag(player)
            teams.announceRejoin(player, team)
            respawns.scheduleDeploy(player, team)
            return
        }
        teams.sendToLobby(player)
        sidebar.updateNameTag(player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        val player = event.player
        respawns.cancel(player.uniqueId)
        sidebar.detach(player)
        pads.forget(player)
        val wasPlaying = registry.find(player)?.playing == true
        // Hold the session only while a match is actually running; outside
        // one there is nothing to come back to.
        registry.unregister(player, retain = wasPlaying && game.state.isLive)
        // A leaver can drop a team below the minimum, so the lobby has to
        // re-evaluate - and the session is already gone, hence the direct call.
        if (wasPlaying) game.onRosterChanged()
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onRespawn(event: PlayerRespawnEvent) {
        val target = respawns.respawnLocation(event.player) ?: arena.takeIf { it.isReady }?.lobbySpawn
        if (target != null) event.respawnLocation = target
        // Kit and effects are applied a tick later, once the client has spawned.
        respawns.onRespawn(event.player)
    }
}
