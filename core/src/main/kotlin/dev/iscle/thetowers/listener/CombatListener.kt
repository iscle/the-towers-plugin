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

/**
 * Damage rules: friendly fire, spawn-camp protection, and lobby invulnerability.
 */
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
        // Nobody takes damage outside a live match, or in the lobby.
        if (!context.isLive || session.observer || !session.playing || session.respawning) {
            event.isCancelled = true
            return
        }
        if (arena.isInLobby(player.location)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDamageByEntity(event: EntityDamageByEntityEvent) {
        val victim = event.entity as? Player ?: return
        val attacker = event.damager.attacker() ?: return
        val victimSession = registry.find(victim)
        val attackerSession = registry.find(attacker)

        if (victimSession?.observer == true || attackerSession?.observer == true) {
            event.isCancelled = true
            return
        }
        if (!config.match.friendlyFire &&
            victimSession?.team != null &&
            victimSession.team == attackerSession?.team
        ) {
            event.isCancelled = true
            return
        }
        // No hitting someone who is still standing in their own spawn chamber.
        val team = victimSession?.team
        if (team != null && arena.spawnChamber(team).contains(victim.location)) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onDeath(event: PlayerDeathEvent) {
        val victim = event.entity
        if (registry.find(victim)?.playing != true) return
        // The plugin announces deaths itself, with team colours.
        event.deathMessage = null
        // Drops are deliberately left alone. The map runs with
        // keepInventory=false, so a kill spills the loser's gear into the
        // arena for whoever is standing over it - which is a large part of
        // why the fight over the middle towers matters.
        event.keepInventory = false
        game.handleKill(victim, victim.killer)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onHunger(event: FoodLevelChangeEvent) {
        val player = event.entity as? Player ?: return
        val session = registry.find(player) ?: return
        if (!context.isLive || !session.playing) event.isCancelled = true
    }

    /** Resolves the real attacker behind an arrow, snowball, potion, etc. */
    private fun Entity.attacker(): Player? = when (this) {
        is Player -> this
        is Projectile -> shooter as? Player
        else -> null
    }
}
