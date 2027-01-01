package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.game.LoadoutService
import dev.iscle.thetowers.game.MatchContext
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.platform.PlayerAdapter
import dev.iscle.thetowers.ui.Messages
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack

class ProtectionListener(
    private val context: MatchContext,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val loadouts: LoadoutService,
    private val messages: Messages,
    private val players: PlayerAdapter,
) : Listener {
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        val session = registry.find(player) ?: return

        if (!context.isLive || !session.playing) {
            if (session.observer) event.isCancelled = true
            return
        }
        // Number-key swaps don't show up in currentItem or cursor.
        val swapped = if (event.click == ClickType.NUMBER_KEY) {
            event.view.bottomInventory.getItem(event.hotbarButton)
        } else {
            null
        }
        if (isForeignArmor(event.currentItem, player) ||
            isForeignArmor(event.cursor, player) ||
            isForeignArmor(swapped, player)
        ) {
            event.isCancelled = true
            messages.send(player, "protection.enemy-armor")
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onInventoryDrag(event: InventoryDragEvent) {
        val player = event.whoClicked as? Player ?: return
        if (event.newItems.values.none { isForeignArmor(it, player) }) return
        event.isCancelled = true
        messages.send(player, "protection.enemy-armor")
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onArmorRightClick(event: PlayerInteractEvent) {
        if (!players.isMainHand(event)) return
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
        val item = event.item ?: return
        if (!isForeignArmor(item, event.player)) return
        event.isCancelled = true
        messages.send(event.player, "protection.enemy-armor")
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDrop(event: PlayerDropItemEvent) {
        val session = registry.find(event.player) ?: return
        if (!context.isLive || !session.playing) event.isCancelled = true
    }

    fun isForeignArmor(item: ItemStack?, player: Player): Boolean {
        val owner = loadouts.teamOf(item) ?: return false
        val team = registry.find(player)?.team ?: return true
        return owner != team
    }
}
