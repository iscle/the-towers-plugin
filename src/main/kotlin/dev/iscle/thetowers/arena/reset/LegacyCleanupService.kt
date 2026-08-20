package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.Cuboid
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import java.util.logging.Logger

/**
 * Strips the original map's command-block machinery.
 *
 * The 2013 map ran ~120 command blocks off always-on redstone clocks that tick
 * every game tick whether anyone is playing or not. Once this plugin drives
 * the game that machinery is pure server load, so this service removes it from
 * the hidden control rooms declared in the config.
 *
 * Purely additive to gameplay: the pressure plates and buttons players
 * actually touch live above the control rooms and are never removed, so the
 * plugin still reads them.
 */
@SingleIn(AppScope::class)
@Inject
class LegacyCleanupService(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val logger: Logger,
) {
    data class Report(val blocksRemoved: Int, val objectivesRemoved: Int, val dryRun: Boolean)

    /**
     * @param dryRun when true nothing is modified; the report only counts what
     *               *would* be removed.
     */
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
            if (!dryRun) block.setType(Material.AIR, false)
        }
        return removed
    }

    /** Drops the vanilla objectives/teams the command blocks left behind. */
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
