package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.Cuboid
import dev.iscle.thetowers.platform.BlockAdapter
import org.bukkit.Bukkit
import org.bukkit.World
import java.util.logging.Logger

/** Removes the original map's command blocks and redstone. */
class LegacyCleanupService(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val blocks: BlockAdapter,
    private val logger: Logger,
) {
    data class Report(val blocksRemoved: Int, val objectivesRemoved: Int, val dryRun: Boolean)

    fun purge(dryRun: Boolean): Report {
        val world = arena.world ?: return Report(0, 0, dryRun)
        var removed = 0
        for (room in config.legacy.controlRooms) {
            removed += purgeRoom(world, room, dryRun)
        }
        val objectives = if (config.legacy.purgeScoreboard) purgeScoreboard(dryRun) else 0
        val verb = if (dryRun) "would remove" else "removed"
        logger.info("Legacy cleanup $verb $removed machinery block(s) and $objectives scoreboard objective(s)")
        return Report(removed, objectives, dryRun)
    }

    private fun purgeRoom(world: World, room: Cuboid, dryRun: Boolean): Int {
        val clamped = room.clampToWorld(world)
        val machinery = config.legacy.machinery
        var removed = 0
        clamped.forEachPosition { x, y, z ->
            if (!world.isChunkLoaded(x shr 4, z shr 4)) {
                world.getChunkAt(x shr 4, z shr 4).load()
            }
            val block = world.getBlockAt(x, y, z)
            if (block.type !in machinery) return@forEachPosition
            removed++
            if (!dryRun) blocks.clearBlock(block)
        }
        return removed
    }

    private fun purgeScoreboard(dryRun: Boolean): Int {
        val board = Bukkit.getScoreboardManager()?.mainScoreboard ?: return 0
        var removed = 0
        for (name in config.legacy.scoreboardObjectives) {
            val objective = board.getObjective(name) ?: continue
            removed++
            if (!dryRun) objective.unregister()
        }
        if (!dryRun) {
            for (legacyTeam in listOf("Red", "Blue", "Neutral")) {
                board.getTeam(legacyTeam)?.unregister()
            }
        }
        return removed
    }
}
