package dev.iscle.thetowers.platform.mc1_7

import dev.iscle.thetowers.platform.PlatformHooks
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerPickupItemEvent

class Mc1_7Listeners(private val hooks: PlatformHooks) : Listener {
    @Suppress("DEPRECATION")
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPickup(event: PlayerPickupItemEvent) {
        if (hooks.shouldCancelItemPickup(event.player)) event.isCancelled = true
    }
}
