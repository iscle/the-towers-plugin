package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.model.Cuboid
import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.ChunkAdapter
import dev.iscle.thetowers.storage.ContainerBaselineRepository
import dev.iscle.thetowers.util.Positions
import dev.iscle.thetowers.util.Scheduler
import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.inventory.ItemStack
import java.util.logging.Logger

/**
 * Captures and restores the contents of every supply chest in the arena.
 *
 * The map ships around forty chests full of loot; without this they would sit
 * empty after the first match.
 */
class ContainerSnapshotService(
    private val arena: ArenaService,
    private val repository: ContainerBaselineRepository,
    private val blocks: BlockAdapter,
    private val chunks: ChunkAdapter,
    private val scheduler: Scheduler,
    private val logger: Logger,
) {
    /** packed position -> serialised `ItemStack[]` */
    private var baseline: Map<Long, ByteArray> = emptyMap()

    val isLoaded: Boolean get() = baseline.isNotEmpty()
    val size: Int get() = baseline.size

    /** Loads the stored baseline. Blocking; call off the main thread. */
    fun loadFromDatabase() {
        baseline = repository.loadAll().associate { it.packed to it.contents }
        logger.info("Loaded container baseline for ${baseline.size} container(s)")
    }

    /**
     * Walks the arena and records the contents of every container it finds.
     *
     * Split across ticks on purpose. A world converted from an old Minecraft
     * version hands back chunks whose block entities are not attached yet, so
     * scanning in the same tick that force-loads them finds nothing at all.
     * Phase one pins the chunks, phase two - a few ticks later, once the
     * server has actually finished loading them - reads them.
     *
     * @param onDone receives the number of containers captured
     */
    fun captureBaseline(onDone: (Int) -> Unit = {}) {
        scheduler.requireSync()
        val world = arena.world ?: run {
            onDone(0)
            return
        }
        val region = arena.arenaRegion.clampToWorld(world)
        val coordinates = chunkCoordinates(region)
        for ((cx, cz) in coordinates) {
            chunks.hold(world.getChunkAt(cx, cz))
        }

        scheduler.syncLater(LOAD_SETTLE_TICKS) {
            val captured = ArrayList<ContainerBaselineRepository.Entry>(64)
            var blockEntities = 0
            for ((cx, cz) in coordinates) {
                val chunk = world.getChunkAt(cx, cz)
                for (tile in chunk.tileEntities) {
                    blockEntities++
                    if (!blocks.isContainer(tile)) continue
                    if (!region.contains(tile.x, tile.y, tile.z)) continue
                    val inventory = blocks.inventoryOf(tile) ?: continue
                    captured.add(
                        ContainerBaselineRepository.Entry(
                            Positions.pack(tile.x, tile.y, tile.z),
                            serialize(inventory.contents),
                        ),
                    )
                }
                chunks.release(chunk)
            }

            baseline = captured.associate { it.packed to it.contents }
            repository.replaceAll(captured)
            logger.info(
                "Captured container baseline: ${captured.size} container(s) " +
                    "from ${coordinates.size} chunks and $blockEntities block entities",
            )
            if (captured.isEmpty()) {
                logger.warning(
                    "No containers were found in the arena. If the map really does have supply " +
                        "chests, run /towers baseline once the world has finished loading.",
                )
            }
            onDone(captured.size)
        }
    }

    /**
     * Restores every known container. Returns how many were written.
     *
     * Positions whose block is no longer a container are skipped; the block
     * restore already handled those.
     */
    fun restoreAll(): Int {
        val world = arena.world ?: return 0
        if (baseline.isEmpty()) return 0
        var restored = 0
        for ((packed, bytes) in baseline) {
            val state = world.getBlockAt(
                Positions.unpackX(packed),
                Positions.unpackY(packed),
                Positions.unpackZ(packed),
            ).state
            if (!blocks.isContainer(state)) continue
            val inventory = blocks.inventoryOf(state) ?: continue
            inventory.contents = deserialize(bytes)
            state.update(true, false)
            restored++
        }
        return restored
    }

    private fun chunkCoordinates(region: Cuboid): List<Pair<Int, Int>> {
        val result = ArrayList<Pair<Int, Int>>()
        for (cx in (region.minX shr 4)..(region.maxX shr 4)) {
            for (cz in (region.minZ shr 4)..(region.maxZ shr 4)) {
                result.add(cx to cz)
            }
        }
        return result
    }

    /**
     * Serialised through [YamlConfiguration] because the configuration
     * serialisation contract tolerates null slots and has been stable across
     * every version the plugin supports.
     */
    private fun serialize(contents: Array<ItemStack?>): ByteArray {
        val yaml = YamlConfiguration()
        yaml.set("size", contents.size)
        contents.forEachIndexed { index, item ->
            if (item != null && item.type != Material.AIR) yaml.set("slot.$index", item)
        }
        return yaml.saveToString().toByteArray(Charsets.UTF_8)
    }

    private fun deserialize(bytes: ByteArray): Array<ItemStack?> {
        val yaml = YamlConfiguration()
        yaml.loadFromString(String(bytes, Charsets.UTF_8))
        val size = yaml.getInt("size")
        return Array(size) { index -> yaml.getItemStack("slot.$index") }
    }

    private companion object {
        /** Long enough for a freshly converted chunk to finish loading. */
        const val LOAD_SETTLE_TICKS = 40L
    }
}
