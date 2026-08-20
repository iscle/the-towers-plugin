package dev.iscle.thetowers.game

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.util.Scheduler
import dev.iscle.thetowers.util.applyEffects
import dev.iscle.thetowers.util.fullReset
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask
import java.util.UUID

/**
 * The respawn pipeline.
 *
 * The original map faked this with a teleport into the void, a spawnpoint
 * command and a chain of pressure plates. Here it is a single scheduled hop:
 * respawn room -> short delay -> tower, with the map's anti-spawn-camp
 * effects applied on arrival.
 */
@SingleIn(AppScope::class)
@Inject
class RespawnService(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val registry: PlayerRegistry,
    private val arena: ArenaService,
    private val loadouts: LoadoutService,
    private val messages: Messages,
    private val scheduler: Scheduler,
) {
    private val pending = HashMap<UUID, BukkitTask>()

    /** Where Bukkit should place the player right after they die. */
    fun respawnLocation(player: Player): Location? {
        val team = registry.find(player)?.team ?: return null
        return if (context.isLive) arena.respawnRoom(team) else arena.readyRoom(team)
    }

    /** Called from `PlayerRespawnEvent`; queues the launch back into the tower. */
    fun onRespawn(player: Player) {
        val session = registry.find(player) ?: return
        val team = session.team ?: return
        if (!context.isLive) {
            loadouts.applyLobby(player)
            return
        }
        // Inventory and game-mode changes made inside PlayerRespawnEvent are
        // routinely lost to the respawn packet, so everything happens on the
        // following tick.
        scheduleDeploy(player, team)
    }

    /**
     * Queues a deploy after the configured respawn delay.
     *
     * Shared by dying and by joining mid-match, so neither route is cheaper
     * than the other.
     */
    fun scheduleDeploy(player: Player, team: GameTeam) {
        val session = registry.find(player) ?: return
        session.respawning = true
        cancel(player.uniqueId)
        val delay = config.respawn.delaySeconds
        if (delay > 0) messages.send(player, "match.respawn-in", "seconds" to delay)
        pending[player.uniqueId] = scheduler.syncLater(maxOf(delay, 0) * 20L + 1L) {
            pending.remove(player.uniqueId)
            if (player.isOnline && context.isLive) deploy(player, team)
        }
    }

    /** Teleports a player into their tower with a fresh kit and spawn protection. */
    fun deploy(player: Player, team: GameTeam) {
        val session = registry.find(player) ?: return
        session.respawning = false
        player.fullReset(GameMode.SURVIVAL)
        player.teleport(arena.towerSpawn(team))
        loadouts.applyCombat(player, team)
        player.applyEffects(config.respawn.effects)
    }

    fun cancel(uuid: UUID) {
        pending.remove(uuid)?.cancel()
    }

    fun cancelAll() {
        pending.values.forEach { it.cancel() }
        pending.clear()
    }
}
