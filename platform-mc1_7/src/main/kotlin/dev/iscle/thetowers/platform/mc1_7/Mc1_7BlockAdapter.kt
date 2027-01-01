package dev.iscle.thetowers.platform.mc1_7

import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.BlockSnapshot
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder

@Suppress("DEPRECATION")
class Mc1_7BlockAdapter : BlockAdapter {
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

    override fun pistonRetractBlocks(event: BlockPistonRetractEvent): List<Block> {
        // Only sticky pistons pull a block back.
        if (!event.isSticky) return emptyList()
        val location = event.retractLocation ?: return emptyList()
        return listOf(location.block)
    }
}
