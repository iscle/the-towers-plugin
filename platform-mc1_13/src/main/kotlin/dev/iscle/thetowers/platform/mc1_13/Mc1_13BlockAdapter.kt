package dev.iscle.thetowers.platform.mc1_13

import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.BlockSnapshot
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockState
import org.bukkit.block.Container
import org.bukkit.block.data.BlockData
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.inventory.Inventory

class Mc1_13BlockAdapter : BlockAdapter {
    private class Snapshot(
        val data: BlockData,
        val state: BlockState?,
    ) : BlockSnapshot {
        override val hasTileEntity: Boolean get() = state != null
    }

    // TileState was only added in 1.14.
    private val tileState = runCatching { Class.forName("org.bukkit.block.TileState") }.getOrNull()

    private fun isTile(state: BlockState) = state is Container || tileState?.isInstance(state) == true

    override fun snapshot(block: Block): BlockSnapshot {
        val state = block.state
        return Snapshot(block.blockData, state.takeIf(::isTile))
    }

    override fun snapshotOf(state: BlockState): BlockSnapshot =
        Snapshot(state.blockData, state.takeIf(::isTile))

    override fun restore(world: World, x: Int, y: Int, z: Int, snapshot: BlockSnapshot) {
        val snap = snapshot as Snapshot
        val state = snap.state
        if (state != null) {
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
        block.setType(Material.AIR, false)
    }

    override fun isContainer(state: BlockState): Boolean = state is Container

    override fun inventoryOf(state: BlockState): Inventory? = (state as? Container)?.inventory

    override fun pistonRetractBlocks(event: BlockPistonRetractEvent): List<Block> = event.blocks
}
