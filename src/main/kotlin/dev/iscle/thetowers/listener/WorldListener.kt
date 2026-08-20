package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.weather.WeatherChangeEvent
import org.bukkit.event.weather.ThunderChangeEvent
import org.bukkit.event.world.PortalCreateEvent

/**
 * World-level hygiene for the arena world.
 *
 * The original map relied on gamerules and a `/time set` command block; this
 * keeps the same guarantees without a per-tick command.
 */
@SingleIn(AppScope::class)
@Inject
class WorldListener(private val arena: ArenaService) : Listener {

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onWeather(event: WeatherChangeEvent) {
        if (event.world == arena.world && event.toWeatherState()) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onThunder(event: ThunderChangeEvent) {
        if (event.world == arena.world && event.toThunderState()) event.isCancelled = true
    }

    /** Only plugin-spawned entities are allowed; no natural mobs in the arena. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onCreatureSpawn(event: CreatureSpawnEvent) {
        if (event.location.world != arena.world) return
        when (event.spawnReason) {
            CreatureSpawnEvent.SpawnReason.CUSTOM,
            CreatureSpawnEvent.SpawnReason.COMMAND,
            -> Unit

            else -> event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPortalCreate(event: PortalCreateEvent) {
        if (event.world == arena.world) event.isCancelled = true
    }

    /** Observers must not be able to hoover up the arena's loot. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPickup(event: EntityPickupItemEvent) {
        val player = event.entity as? Player ?: return
        if (player.gameMode == GameMode.SPECTATOR) event.isCancelled = true
    }
}
