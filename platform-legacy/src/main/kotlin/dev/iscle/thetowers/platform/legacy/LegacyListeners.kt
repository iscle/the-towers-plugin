package dev.iscle.thetowers.platform.legacy

import dev.iscle.thetowers.platform.PlatformHooks
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerPickupItemEvent

/**
 * Events that exist on 1.7.10 but not on modern servers.
 *
 * `PlayerPickupItemEvent` was replaced by `EntityPickupItemEvent` in 1.12, so
 * it can only be referenced from this module.
 */
class LegacyListeners(private val hooks: PlatformHooks) : Listener {

    @Suppress("DEPRECATION")
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPickup(event: PlayerPickupItemEvent) {
        if (hooks.shouldCancelItemPickup(event.player)) event.isCancelled = true
    }
}
