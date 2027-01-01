package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.GameManager
import dev.iscle.thetowers.game.MatchContext
import dev.iscle.thetowers.game.PlayerRegistry
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.entity.PlayerDeathEvent

class CombatListener(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val game: GameManager,
) : Listener {
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        val session = registry.find(player) ?: return
        if (!context.isLive || session.observer || !session.playing || session.respawning) {
            event.isCancelled = true
            return
        }
        if (arena.isInLobby(player.location)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDamageByEntity(event: EntityDamageByEntityEvent) {
        val victim = registry.find(event.entity as? Player ?: return) ?: return
        val attacker = registry.find(event.damager.attacker() ?: return)
        if (attacker?.playing != true || (!config.match.friendlyFire && victim.team == attacker.team)) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onDeath(event: PlayerDeathEvent) {
        val victim = event.entity
        if (registry.find(victim)?.playing != true) return
        event.deathMessage = null
        event.keepInventory = false
        game.handleKill(victim, victim.killer)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onHunger(event: FoodLevelChangeEvent) {
        val player = event.entity as? Player ?: return
        val session = registry.find(player) ?: return
        if (!context.isLive || !session.playing) event.isCancelled = true
    }

    private fun Entity.attacker(): Player? = when (this) {
        is Player -> this
        is Projectile -> shooter as? Player
        else -> null
    }
}
