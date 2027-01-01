package dev.iscle.thetowers.platform

import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** Lets version-specific listeners call back into the game. */
interface PlatformHooks {
    fun onBlockWillChange(block: Block)

    fun onBlocksWillChange(blocks: Collection<Block>)

    fun shouldCancelItemPickup(player: Player): Boolean

    fun isForeignTeamGear(player: Player, item: ItemStack?): Boolean
}
