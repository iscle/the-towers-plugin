package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.util.Positions
import dev.iscle.thetowers.util.Scheduler
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.entity.Player
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.logging.Logger

/** Unloads the world, copies the original region files back and loads it again. */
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

    private val dirtyRegions = HashSet<RegionKey>(8)
    private var pendingReload: PendingReload? = null

    override fun onMatchStart(matchId: Long) = dirtyRegions.clear()

    override fun record(block: Block) = mark(block.x, block.z)

    override fun record(state: BlockState) = mark(state.x, state.z)

    fun markChanged(packed: Long) = mark(Positions.unpackX(packed), Positions.unpackZ(packed))

    private fun mark(x: Int, z: Int) {
        dirtyRegions.add(RegionKey.ofBlock(x, z))
    }

    /** The regions of the map itself, which are always restored. */
    private fun mapRegions(): List<RegionKey> =
        listOf(arena.arenaRegion, arena.lobbyRegion, arena.observerDeck).flatMap { region ->
            ((region.minX shr 9)..(region.maxX shr 9)).flatMap { x ->
                ((region.minZ shr 9)..(region.maxZ shr 9)).map { z -> RegionKey(x, z) }
            }
        }

    fun preconditionFailure(): String? = when {
        !template.exists -> "no pristine world template has been captured (/towers template capture)"
        arena.world == null -> "the arena world is not loaded"
        // Bukkit can't unload the main world.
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
        val regions = if (config.reset.swapOnlyDirtyRegions) dirtyRegions + mapRegions() else null

        isRunning = true
        val startedAt = System.nanoTime()
        callbacks.onProgress(5, "Evacuating players")
        val parked = evacuate(world, fallback)

        callbacks.onProgress(20, "Unloading world")
        if (!Bukkit.unloadWorld(world, false)) {
            isRunning = false
            sendBack(parked, world)
            callbacks.onFailure("the server refused to unload '${world.name}'")
            return false
        }
        arena.markWorldUnloaded()

        val copyDone = CountDownLatch(1)
        pendingReload = PendingReload(creator, parked, copyDone)

        scheduler.async {
            val written = runCatching { template.restoreRegions(worldFolder, regions) }
                .onFailure { logger.severe("Region restore failed: ${it.message}") }
                .getOrDefault(-1)
            copyDone.countDown()

            scheduler.sync {
                if (pendingReload == null) return@sync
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

    /** Finishes an interrupted swap so the world isn't left unloaded. */
    override fun cancel() {
        val pending = pendingReload ?: return
        pendingReload = null
        logger.warning("World swap interrupted; waiting for the file copy and reloading '${pending.creator.name()}'")
        if (!pending.copyDone.await(COPY_WAIT_SECONDS, TimeUnit.SECONDS)) {
            logger.severe("Region copy did not finish in time; the world may be inconsistent")
        }
        reloadWorld(pending.creator, pending.parked)
        isRunning = false
    }

    @Suppress("DEPRECATION")
    private fun evacuate(world: World, fallback: World): List<Player> {
        val parked = ArrayList<Player>(Bukkit.getOnlinePlayers().size)
        val safe = fallback.spawnLocation
        for (player in Bukkit.getOnlinePlayers()) {
            if (player.world != world) continue
            // Dead players can't be teleported and would keep the world loaded.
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
        sendBack(parked, world)
        return world
    }

    private fun sendBack(parked: List<Player>, world: World) {
        val destination = runCatching { arena.lobbySpawn }.getOrElse { world.spawnLocation }
        parked.filter { it.isOnline }.forEach { it.teleport(destination) }
    }

    private fun fallbackWorld(): World? {
        val configured = config.reset.fallbackWorld
        if (configured.isNotBlank()) {
            return Bukkit.getWorld(configured)?.takeIf { it.name != config.worldName }
        }
        return Bukkit.getWorlds().firstOrNull { it.name != config.worldName }
    }

    private class PendingReload(
        val creator: WorldCreator,
        val parked: List<Player>,
        val copyDone: CountDownLatch,
    )

    private companion object {
        const val COPY_WAIT_SECONDS = 30L
    }
}
