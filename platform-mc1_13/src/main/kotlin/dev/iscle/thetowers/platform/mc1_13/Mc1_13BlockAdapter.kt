package dev.iscle.thetowers.platform.mc1_13

import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.BlockSnapshot
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.block.Container
import org.bukkit.block.TileState
import org.bukkit.block.data.BlockData
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.inventory.Inventory

/**
 * Blocks on 1.13 and later, where a block is a [BlockData] instance and
 * `BlockData.getAsString()` round-trips exactly.
 */
class Mc1_13BlockAdapter : BlockAdapter {

    private class Snapshot(
        val data: BlockData,
        val state: BlockState?,
    ) : BlockSnapshot {
        override val hasTileEntity: Boolean get() = state != null
    }

    override fun snapshot(block: Block): BlockSnapshot {
        val state = block.state
        return Snapshot(block.blockData, state.takeIf { it is TileState || it is Container })
    }

    override fun snapshotOf(state: BlockState): BlockSnapshot =
        Snapshot(state.blockData, state.takeIf { it is TileState || it is Container })

    override fun restore(world: World, x: Int, y: Int, z: Int, snapshot: BlockSnapshot) {
        val snap = snapshot as Snapshot
        val state = snap.state
        if (state != null) {
            // Restores block type *and* tile-entity payload in one shot.
            state.update(true, false)
            return
        }
        world.getBlockAt(x, y, z).setBlockData(snap.data, false)
    }

    override fun matches(block: Block, snapshot: BlockSnapshot): Boolean =
        block.blockData == (snapshot as Snapshot).data

    override fun serialize(snapshot: BlockSnapshot): String = (snapshot as Snapshot).data.asString

    override fun deserialize(raw: String): BlockSnapshot? =
        runCatching { Snapshot(Bukkit.createBlockData(raw), null) }.getOrNull()

    override fun clearBlock(block: Block) {
        block.setType(org.bukkit.Material.AIR, false)
    }

    override fun isContainer(state: BlockState): Boolean = state is Container

    override fun inventoryOf(state: BlockState): Inventory? = (state as? Container)?.inventory

    override fun pistonRetractBlocks(event: BlockPistonRetractEvent): List<Block> = event.blocks
}
