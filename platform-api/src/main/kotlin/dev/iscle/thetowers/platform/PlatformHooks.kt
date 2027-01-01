package dev.iscle.thetowers.platform

import org.bukkit.block.Block
import org.bukkit.entity.Player

/** Lets version-specific listeners call back into the game. */
interface PlatformHooks {
    fun onBlockWillChange(block: Block)

    fun onBlocksWillChange(blocks: Collection<Block>)

    fun shouldCancelItemPickup(player: Player): Boolean

    fun isForeignTeamGear(player: Player, item: org.bukkit.inventory.ItemStack?): Boolean

    fun denyWithMessage(player: Player, messageKey: String)
}
