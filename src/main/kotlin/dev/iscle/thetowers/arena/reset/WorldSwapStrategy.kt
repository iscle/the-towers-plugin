package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.Cuboid
import dev.iscle.thetowers.util.Scheduler
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.entity.Player
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.logging.Logger

/**
 * Restores the map by putting the pristine region files back.
 *
 * Sequence: park the players in a fallback world -> unload the arena world
 * without saving -> copy the template's `.mca` files over the live ones ->
 * load the world again.
 *
 * The result is byte-identical to the map as shipped. Nothing is replayed, so
 * there is no class of block change that can "leak" past the reset - which is
 * exactly the guarantee a journal-based rollback cannot make.
 *
 * The change journal is still consulted, but only to work out which region
 * files went dirty so that a reset copies four megabytes instead of fourteen.
 */
@SingleIn(AppScope::class)
@Inject
class WorldSwapStrategy(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val template: WorldTemplateService,
    private val scheduler: Scheduler,
    private val logger: Logger,
) : ResetStrategy {

    override val id: String get() = "WORLD_SWAP"

    override val unit: String get() = "region files"

    override var isRunning: Boolean = false
        private set

    /** Region files touched during the current match. */
    private val dirtyRegions = HashSet<RegionKey>(8)

    override fun onMatchStart(matchId: Long) {
        dirtyRegions.clear()
        // The managed regions are always restored: they are what a match is
        // played in, and they are cheap (four files for this map).
        markManagedRegions()
    }

    override fun record(block: Block) = mark(block.x, block.z)

    override fun record(state: BlockState) = mark(state.x, state.z)

    private fun mark(x: Int, z: Int) {
        dirtyRegions.add(RegionKey.ofBlock(x, z))
    }

    private fun markManagedRegions() {
        for (region in listOf(arena.arenaRegion, arena.lobbyRegion, arena.observerDeck)) {
            markRegion(region)
        }
    }

    private fun markRegion(region: Cuboid) {
        for (rx in (region.minX shr 9)..(region.maxX shr 9)) {
            for (rz in (region.minZ shr 9)..(region.maxZ shr 9)) {
                dirtyRegions.add(RegionKey(rx, rz))
            }
        }
    }

    /** Whether this strategy can run at all right now. */
    fun preconditionFailure(): String? = when {
        !template.exists -> "no pristine world template has been captured (/towers template capture)"
        arena.world == null -> "the arena world is not loaded"
        // Bukkit refuses to unload the primary world, so a swap could never
        // work; say so up front rather than failing halfway through.
        Bukkit.getWorlds().firstOrNull()?.name == config.worldName ->
            "the arena is the server's main world, which cannot be unloaded"

        fallbackWorld() == null -> "there is no other world to park players in"
        else -> null
    }

    override fun restore(matchId: Long, callbacks: ResetStrategy.Callbacks): Boolean {
        scheduler.requireSync()
        if (isRunning) return false
        preconditionFailure()?.let {
            callbacks.onFailure(it)
            return false
        }

        val world = arena.world ?: return false
        val fallback = fallbackWorld() ?: return false
        val worldFolder = world.worldFolder
        val creator = WorldCreator(world.name).copy(world)
        val regions = if (config.reset.swapOnlyDirtyRegions) dirtyRegions.toSet() else null

        isRunning = true
        val startedAt = System.nanoTime()
        callbacks.onProgress(5, "Evacuating players")

        val parked = evacuate(world, fallback)

        callbacks.onProgress(20, "Unloading world")
        if (!Bukkit.unloadWorld(world, false)) {
            isRunning = false
            // The players are already out; put them back where they were
            // rather than stranding them in the fallback world.
            val home = runCatching { arena.lobbySpawn }.getOrElse { world.spawnLocation }
            parked.forEach { if (it.isOnline) it.teleport(home) }
            callbacks.onFailure("the server refused to unload '${world.name}'")
            return false
        }
        // Nothing may touch the map until it is back; every consumer reads
        // ArenaService.world, so clearing it disables them all at once.
        arena.markWorldUnloaded()
        val copyDone = CountDownLatch(1)
        pendingReload = PendingReload(creator, parked, copyDone)

        // File IO happens off the main thread; the world is unloaded, so
        // nothing can be reading those files while we overwrite them.
        scheduler.async {
            val written = runCatching { template.restoreRegions(worldFolder, regions) }
                .onFailure { logger.severe("Region restore failed: ${it.message}") }
                .getOrDefault(-1)
            copyDone.countDown()

            scheduler.sync {
                if (pendingReload == null) return@sync // finishNow() already handled it
                pendingReload = null
                if (written < 0) {
                    isRunning = false
                    reloadWorld(creator, parked)
                    callbacks.onFailure("could not copy the pristine region files; see console")
                    return@sync
                }
                callbacks.onProgress(70, "Reloading world")
                val reloaded = reloadWorld(creator, parked)
                isRunning = false
                dirtyRegions.clear()
                markManagedRegions()
                if (reloaded == null) {
                    callbacks.onFailure("the world could not be loaded again")
                } else {
                    val millis = (System.nanoTime() - startedAt) / 1_000_000
                    logger.info("World swap restored $written region file(s) in ${millis}ms")
                    callbacks.onComplete(written, millis)
                }
            }
        }
        return true
    }

    override fun cancel() = finishNow()

    /**
     * Brings the world back immediately, even mid-swap.
     *
     * Called on plugin disable: without it, a server shut down during the
     * file-copy window would come back up with the arena world unloaded and
     * the scheduled reload never delivered.
     */
    fun finishNow() {
        val pending = pendingReload ?: return
        pendingReload = null
        logger.warning("World swap interrupted; waiting for the file copy and reloading '${pending.creator.name()}'")
        if (!pending.copyDone.await(COPY_WAIT_SECONDS, TimeUnit.SECONDS)) {
            logger.severe("Region copy did not finish in time; the world may be inconsistent")
        }
        reloadWorld(pending.creator, pending.parked)
        isRunning = false
    }

    private class PendingReload(
        val creator: WorldCreator,
        val parked: List<Player>,
        val copyDone: CountDownLatch,
    )

    private var pendingReload: PendingReload? = null

    // ---------------------------------------------------------------- helpers

    @Suppress("DEPRECATION")
    private fun evacuate(world: World, fallback: World): List<Player> {
        val parked = ArrayList<Player>(Bukkit.getOnlinePlayers().size)
        val safe = fallback.spawnLocation
        for (player in Bukkit.getOnlinePlayers()) {
            if (player.world != world) continue
            // A player sitting on the death screen cannot be teleported, and
            // a single one of them would keep the world loaded forever.
            if (player.isDead) runCatching { player.spigot().respawn() }
            player.teleport(safe)
            parked.add(player)
        }
        return parked
    }

    private fun reloadWorld(creator: WorldCreator, parked: List<Player>): World? {
        val world = Bukkit.createWorld(creator)
        if (world == null) {
            logger.severe("Failed to re-create world '${creator.name()}' after the swap")
            return null
        }
        arena.resolveWorld()
        val destination: Location = runCatching { arena.lobbySpawn }.getOrElse { world.spawnLocation }
        for (player in parked) {
            if (player.isOnline) player.teleport(destination)
        }
        return world
    }

    private companion object {
        const val COPY_WAIT_SECONDS = 30L
    }

    private fun fallbackWorld(): World? {
        val configured = config.reset.fallbackWorld
        if (configured.isNotBlank()) {
            return Bukkit.getWorld(configured)?.takeIf { it.name != config.worldName }
        }
        return Bukkit.getWorlds().firstOrNull { it.name != config.worldName }
    }
}
