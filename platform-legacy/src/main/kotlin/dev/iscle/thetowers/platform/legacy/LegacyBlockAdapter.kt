package dev.iscle.thetowers.platform.legacy

import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.BlockSnapshot
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder

/**
 * Blocks on 1.7.10 through 1.12.2.
 *
 * Before the 1.13 flattening a block is a numeric id plus a four-bit data
 * value, so a snapshot is just those two numbers - plus the captured
 * [BlockState] when the block carried a tile entity worth restoring.
 */
@Suppress("DEPRECATION")
class LegacyBlockAdapter : BlockAdapter {

    private class Snapshot(
        val typeId: Int,
        val data: Byte,
        val state: BlockState?,
    ) : BlockSnapshot {
        override val hasTileEntity: Boolean get() = state != null
    }

    override fun snapshot(block: Block): BlockSnapshot {
        val state = block.state
        return Snapshot(block.typeId, block.data, state.takeIf { it is InventoryHolder })
    }

    override fun snapshotOf(state: BlockState): BlockSnapshot =
        Snapshot(state.typeId, state.rawData, state.takeIf { it is InventoryHolder })

    override fun restore(world: World, x: Int, y: Int, z: Int, snapshot: BlockSnapshot) {
        val snap = snapshot as Snapshot
        val state = snap.state
        if (state != null) {
            // Restores block type *and* tile-entity payload in one shot.
            state.update(true, false)
            return
        }
        world.getBlockAt(x, y, z).setTypeIdAndData(snap.typeId, snap.data, false)
    }

    override fun matches(block: Block, snapshot: BlockSnapshot): Boolean {
        val snap = snapshot as Snapshot
        return block.typeId == snap.typeId && block.data == snap.data
    }

    override fun serialize(snapshot: BlockSnapshot): String {
        val snap = snapshot as Snapshot
        return "${snap.typeId}:${snap.data}"
    }

    override fun deserialize(raw: String): BlockSnapshot? {
        val parts = raw.split(':')
        if (parts.size != 2) return null
        val id = parts[0].toIntOrNull() ?: return null
        val data = parts[1].toByteOrNull() ?: return null
        return Snapshot(id, data, null)
    }

    override fun clearBlock(block: Block) {
        block.setTypeIdAndData(0, 0, false)
    }

    override fun isContainer(state: BlockState): Boolean = state is InventoryHolder

    override fun inventoryOf(state: BlockState): Inventory? = (state as? InventoryHolder)?.inventory

    /**
     * `BlockPistonRetractEvent.getBlocks()` arrived in 1.8.
     *
     * Before that the event exposes only the single location the piston is
     * pulling from, and only for sticky pistons - a plain piston retract moves
     * nothing, so an empty list is correct there.
     */
    override fun pistonRetractBlocks(event: BlockPistonRetractEvent): List<Block> {
        if (!event.isSticky) return emptyList()
        val location = event.retractLocation ?: return emptyList()
        return listOf(location.block)
    }
}
