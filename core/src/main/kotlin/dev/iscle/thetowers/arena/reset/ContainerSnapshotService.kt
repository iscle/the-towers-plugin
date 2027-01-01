package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.model.Cuboid
import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.ChunkAdapter
import dev.iscle.thetowers.storage.ContainerBaselineRepository
import dev.iscle.thetowers.util.Positions
import dev.iscle.thetowers.util.Scheduler
import dev.iscle.thetowers.util.getItems
import dev.iscle.thetowers.util.setItems
import org.bukkit.block.Block
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.inventory.ItemStack
import java.util.logging.Logger

/** Saves and restores the contents of the arena's chests. */
class ContainerSnapshotService(
    private val arena: ArenaService,
    private val repository: ContainerBaselineRepository,
    private val blocks: BlockAdapter,
    private val chunks: ChunkAdapter,
    private val scheduler: Scheduler,
    private val logger: Logger,
) {
    /** Packed position to serialized contents. */
    private var baseline: Map<Long, ByteArray> = emptyMap()

    val isLoaded: Boolean get() = baseline.isNotEmpty()
    val size: Int get() = baseline.size

    /** Whether the map came with a container here, as opposed to one that a player placed. */
    fun isSupplyChest(block: Block): Boolean = Positions.pack(block) in baseline

    fun loadFromDatabase() {
        baseline = repository.loadAll().associate { it.packed to it.contents }
        logger.info("Loaded container baseline for ${baseline.size} container(s)")
    }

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
            // Some of the map's fireworks can't be read back by older servers, so leave untouched chests alone.
            if (serialize(inventory.contents).contentEquals(bytes)) continue
            // The inventory is live; state.update() would put the looted contents back.
            inventory.contents = deserialize(bytes)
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

    private fun serialize(contents: Array<ItemStack?>): ByteArray {
        val yaml = YamlConfiguration()
        yaml.setItems(contents)
        return yaml.saveToString().toByteArray(Charsets.UTF_8)
    }

    private fun deserialize(bytes: ByteArray): Array<ItemStack?> {
        val yaml = YamlConfiguration()
        yaml.loadFromString(String(bytes, Charsets.UTF_8))
        return yaml.getItems()
    }

    private companion object {
        // Converted chunks only get their tile entities a few ticks after loading.
        const val LOAD_SETTLE_TICKS = 40L
    }
}
