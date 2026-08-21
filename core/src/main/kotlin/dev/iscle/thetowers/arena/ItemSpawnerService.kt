package dev.iscle.thetowers.arena

import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.util.Scheduler
import org.bukkit.Location
import org.bukkit.entity.Item
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitTask

/**
 * Replacement for the map's two vanilla item spawners.
 *
 * Vanilla spawners tick constantly and pile up entities; these run on a fixed
 * schedule and refuse to spawn when nobody is nearby or when the local cap is
 * already met, which keeps the arena entity count flat.
 */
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
                if (!hasPlayerNearby(location)) return@syncTimer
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

    /**
     * Scans the player list rather than `World.getNearbyEntities`, which does
     * not exist before 1.8 - and with a handful of players it is cheaper too.
     */
    private fun hasPlayerNearby(location: Location): Boolean =
        location.world?.players?.any { it.location.distanceSquared(location) <= PLAYER_RANGE_SQ } ?: false

    private fun countNearbyItems(location: Location): Int =
        location.world?.entities?.count {
            it is Item && it.location.distanceSquared(location) <= ITEM_RANGE_SQ
        } ?: 0

    private companion object {
        /** `RequiredPlayerRange` on the map's spawners. */
        const val PLAYER_RANGE_SQ = 64.0 * 64.0

        /**
         * `MaxNearbyEntities` on the map's spawners.
         *
         * The vanilla check never actually fired, because it looks around the
         * spawner block - which sits sealed in bedrock twenty blocks below
         * where the items appear. Keeping the number honours the map's stated
         * limit while still bounding the pile if despawning is turned off.
         */
        const val MAX_STACKED = 64
        const val ITEM_RANGE_SQ = 8.0 * 8.0
    }
}
