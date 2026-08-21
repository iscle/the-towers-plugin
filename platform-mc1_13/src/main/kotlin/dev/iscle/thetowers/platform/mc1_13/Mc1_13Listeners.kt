package dev.iscle.thetowers.platform.mc1_13

import dev.iscle.thetowers.platform.PlatformHooks
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockDispenseArmorEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.player.PlayerArmorStandManipulateEvent

/**
 * Events that only exist on modern servers.
 *
 * `BlockExplodeEvent` (bed and respawn-anchor blasts), armour stands and
 * dispensers equipping armour all arrived after 1.7.10, so they can only be
 * referenced from this module.
 */
class Mc1_13Listeners(private val hooks: PlatformHooks) : Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBlockExplode(event: BlockExplodeEvent) = hooks.onBlocksWillChange(event.blockList())

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPickup(event: EntityPickupItemEvent) {
        val player = event.entity as? Player ?: return
        if (hooks.shouldCancelItemPickup(player)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDispenseArmor(event: BlockDispenseArmorEvent) {
        val player = event.targetEntity as? Player ?: return
        if (hooks.isForeignTeamGear(player, event.item)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onArmorStand(event: PlayerArmorStandManipulateEvent) {
        hooks.onBlockWillChange(event.rightClicked.location.block)
        event.isCancelled = true
    }
}
