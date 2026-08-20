package dev.iscle.thetowers.arena

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.util.Scheduler
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Location
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitTask

/**
 * Replacement for the map's two vanilla item spawners.
 *
 * Vanilla spawners tick constantly and pile up entities; these run on a fixed
 * schedule and refuse to spawn when nobody is nearby or when the cap is
 * already met, which keeps the arena entity count flat.
 */
@SingleIn(AppScope::class)
@Inject
class ItemSpawnerService(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val scheduler: Scheduler,
) {
    private val tasks = ArrayList<BukkitTask>(2)

    fun start() {
        stop()
        val world = arena.world ?: return
        for (spawner in config.arena.itemSpawners) {
            val location = Location(world, spawner.x, spawner.y, spawner.z)
            val period = (spawner.intervalSeconds.coerceAtLeast(1)) * 20L
            tasks += scheduler.syncTimer(period, period) {
                if (!world.isChunkLoaded(location.blockX shr 4, location.blockZ shr 4)) return@syncTimer
                if (world.getNearbyEntities(location, PLAYER_RANGE, PLAYER_RANGE, PLAYER_RANGE)
                        .none { it is Player }
                ) return@syncTimer
                if (countNearbyItems(location) >= MAX_STACKED) return@syncTimer

                val item = world.dropItem(location, ItemStack(spawner.item, spawner.amount))
                item.velocity = item.velocity.zero()
                if (config.arena.itemDespawnSeconds > 0) {
                    // Bukkit counts ticks up to 6000 before despawning.
                    item.ticksLived = (6000 - config.arena.itemDespawnSeconds * 20).coerceAtLeast(1)
                }
            }
        }
    }

    fun stop() {
        tasks.forEach { it.cancel() }
        tasks.clear()
    }

    private fun countNearbyItems(location: Location): Int =
        location.world?.getNearbyEntities(location, 3.0, 3.0, 3.0)
            ?.count { it is Item } ?: 0

    private companion object {
        const val PLAYER_RANGE = 64.0
        const val MAX_STACKED = 8
    }
}
