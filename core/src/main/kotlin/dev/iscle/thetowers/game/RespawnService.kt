package dev.iscle.thetowers.game

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.platform.PlayerAdapter
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.util.Scheduler
import dev.iscle.thetowers.util.applyEffects
import dev.iscle.thetowers.util.fullReset
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask
import java.util.UUID

class RespawnService(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val registry: PlayerRegistry,
    private val arena: ArenaService,
    private val loadouts: LoadoutService,
    private val messages: Messages,
    private val playerAdapter: PlayerAdapter,
    private val scheduler: Scheduler,
) {
    private val pending = HashMap<UUID, BukkitTask>()

    /** Null for players without a team. */
    fun respawnLocation(player: Player): Location? {
        val team = registry.find(player)?.team ?: return null
        return if (context.isLive) arena.respawnRoom(team) else arena.readyRoom(team)
    }

    fun onRespawn(player: Player) {
        val session = registry.find(player) ?: return
        val team = session.team ?: return
        if (!context.isLive) {
            loadouts.applyLobby(player)
            return
        }
        // Inventory changes made during PlayerRespawnEvent can get lost.
        scheduleDeploy(player, team)
    }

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

    fun deploy(player: Player, team: GameTeam) {
        val session = registry.find(player) ?: return
        session.respawning = false
        player.fullReset(GameMode.SURVIVAL, playerAdapter)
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
