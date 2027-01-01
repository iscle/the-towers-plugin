package dev.iscle.thetowers.platform

import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.inventory.Inventory

/** Block access: numeric ids before 1.13, BlockData since. */
interface BlockAdapter {
    fun snapshot(block: Block): BlockSnapshot

    fun snapshotOf(state: BlockState): BlockSnapshot

    /** Doesn't trigger block updates. */
    fun restore(world: World, x: Int, y: Int, z: Int, snapshot: BlockSnapshot)

    fun matches(block: Block, snapshot: BlockSnapshot): Boolean

    fun serialize(snapshot: BlockSnapshot): String

    /** Null if [raw] is malformed. */
    fun deserialize(raw: String): BlockSnapshot?

    /** Sets the block to air without triggering block updates. */
    fun clearBlock(block: Block)

    fun isContainer(state: BlockState): Boolean

    fun inventoryOf(state: BlockState): Inventory?

    fun pistonRetractBlocks(event: BlockPistonRetractEvent): List<Block>
}

interface BlockSnapshot {
    val hasTileEntity: Boolean
}
