package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.weather.WeatherChangeEvent
import org.bukkit.event.weather.ThunderChangeEvent
import org.bukkit.event.world.PortalCreateEvent

class WorldListener(private val arena: ArenaService) : Listener {
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onWeather(event: WeatherChangeEvent) {
        if (event.world == arena.world && event.toWeatherState()) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onThunder(event: ThunderChangeEvent) {
        if (event.world == arena.world && event.toThunderState()) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onCreatureSpawn(event: CreatureSpawnEvent) {
        if (event.location.world != arena.world) return
        // Mobs from spawn eggs and infested blocks are part of the map's loot.
        if (event.spawnReason.name in WORLD_SPAWNS) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPortalCreate(event: PortalCreateEvent) {
        if (event.world == arena.world) event.isCancelled = true
    }

    private companion object {
        val WORLD_SPAWNS = setOf("NATURAL", "CHUNK_GEN", "PATROL", "RAID")
    }
}
