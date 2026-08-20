package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.GameManager
import dev.iscle.thetowers.game.MatchContext
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.TeamService
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerTeleportEvent

/**
 * Scorebox detection.
 *
 * The original map ran a `@a[x,y,z,r=2]` selector on a redstone clock every
 * tick for every player. Here the check only runs when a player crosses a
 * block boundary, and bails out after two integer comparisons for everyone
 * who is nowhere near a tower.
 */
@SingleIn(AppScope::class)
@Inject
class MovementListener(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val teams: TeamService,
    private val game: GameManager,
) : Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        val to = event.to ?: return
        val from = event.from
        // Cheapest possible early-out: most move events are sub-block jitter.
        if (from.blockX == to.blockX && from.blockY == to.blockY && from.blockZ == to.blockZ) return
        check(event.player, to.blockX, to.blockY, to.blockZ)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) {
        val to = event.to ?: return
        check(event.player, to.blockX, to.blockY, to.blockZ)
    }

    private fun check(player: Player, x: Int, y: Int, z: Int) {
        val session = registry.find(player) ?: return
        if (session.observer) {
            checkObserverExit(player, x, y, z)
            return
        }
        if (!context.isLive) return
        if (!session.playing || session.respawning) return
        val owner = arena.scoreboxOwnerAt(x, y, z) ?: return
        game.handleScoreboxEntry(player, owner)
    }

    /**
     * The deck's exit is a pressure plate, and spectators do not trigger
     * pressure plates - so walking onto the plate's position is what counts.
     */
    private fun checkObserverExit(player: Player, x: Int, y: Int, z: Int) {
        val pad = config.pads.leaveObserver
        if (x != pad.x || z != pad.z) return
        if (y !in (pad.y - 1)..(pad.y + 1)) return
        teams.leaveObserver(player)
    }
}
