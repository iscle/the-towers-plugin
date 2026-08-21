package dev.iscle.thetowers.platform

import org.bukkit.block.Block
import org.bukkit.entity.Player

/**
 * The callbacks a platform's version-specific listeners hand back to `core`.
 *
 * Keeps the direction of dependency one-way: platform modules never import
 * game logic, they just report what happened.
 */
interface PlatformHooks {

    /** A block inside a managed region is about to change. */
    fun onBlockWillChange(block: Block)

    /** Several blocks are about to change (explosions, pistons). */
    fun onBlocksWillChange(blocks: Collection<Block>)

    /** @return true if the pickup should be cancelled. */
    fun shouldCancelItemPickup(player: Player): Boolean

    /** @return true if the interaction with an armour piece should be blocked. */
    fun isForeignTeamGear(player: Player, item: org.bukkit.inventory.ItemStack?): Boolean

    /** Reports a rule violation to the player, using the configured message. */
    fun denyWithMessage(player: Player, messageKey: String)
}
