package dev.iscle.thetowers.platform

import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.inventory.Inventory

/**
 * Reading and writing blocks.
 *
 * This is the widest gap between the two eras: before 1.13 a block is a
 * numeric id plus a data nibble, after it is a `BlockData` instance. The
 * journal and the map reset only ever see an opaque [BlockSnapshot].
 */
interface BlockAdapter {

    /** Captures [block] exactly as it is now, tile entity included. */
    fun snapshot(block: Block): BlockSnapshot

    /**
     * Captures an already-taken [BlockState].
     *
     * `BlockPlaceEvent` fires after CraftBukkit has written the new block, so
     * re-reading the world there returns the wrong data; its
     * `blockReplacedState` is the only correct source and must be read
     * directly rather than through its location.
     */
    fun snapshotOf(state: BlockState): BlockSnapshot

    /** Writes a snapshot back without triggering physics or block updates. */
    fun restore(world: World, x: Int, y: Int, z: Int, snapshot: BlockSnapshot)

    /** Whether the block already matches the snapshot, so a write can be skipped. */
    fun matches(block: Block, snapshot: BlockSnapshot): Boolean

    /** Compact form for the crash-recovery journal in the database. */
    fun serialize(snapshot: BlockSnapshot): String

    /** Inverse of [serialize]; null when the string cannot be understood. */
    fun deserialize(raw: String): BlockSnapshot?

    /**
     * Clears a block to air without physics.
     *
     * `Block.setType(Material, boolean)` only arrived in 1.8, and letting
     * physics run while stripping a redstone control room would cascade.
     */
    fun clearBlock(block: Block)

    /** Whether this block state holds an inventory (chest, dropper, hopper...). */
    fun isContainer(state: BlockState): Boolean

    /** The inventory of a container block state, or null. */
    fun inventoryOf(state: BlockState): Inventory?

    /**
     * The blocks a retracting piston is about to move.
     *
     * `BlockPistonRetractEvent.getBlocks()` only exists from 1.8 onwards; the
     * legacy implementation reconstructs the list from `getRetractLocation()`.
     */
    fun pistonRetractBlocks(event: BlockPistonRetractEvent): List<Block>
}

/**
 * An opaque captured block.
 *
 * Implementations differ per era; `core` only ever stores and replays these.
 */
interface BlockSnapshot {
    /** True when the captured block carried a tile entity worth restoring. */
    val hasTileEntity: Boolean
}
