package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.game.LoadoutService
import dev.iscle.thetowers.game.MatchContext
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.platform.PlayerAdapter
import dev.iscle.thetowers.ui.Messages
import org.bukkit.GameMode
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack

/**
 * Player-facing rules that are not about placing blocks:
 * team armour, lobby inventory locking and observer isolation.
 */
class ProtectionListener(
    private val context: MatchContext,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val loadouts: LoadoutService,
    private val messages: Messages,
    private val players: PlayerAdapter,
) : Listener {

    /** "Don't wear the dyed armor of the other team" - now enforced. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        val session = registry.find(player) ?: return

        if (!context.isLive || !session.playing) {
            // Lobby / observer inventories are read-only apart from chest UIs.
            if (event.inventory.type == InventoryType.PLAYER ||
                event.inventory.type == InventoryType.CRAFTING
            ) {
                if (player.gameMode != GameMode.CREATIVE) event.isCancelled = true
            }
            return
        }
        // Cancel *any* click that touches the other team's gear, not just a
        // click on the armour slot: shift-click, number-key swap, offhand swap
        // and drag all reach the armour slots without ever reporting
        // SlotType.ARMOR, and a number-key swap does not put the item in
        // currentItem or cursor at all.
        // A number-key swap puts the moved item in neither currentItem nor
        // cursor, so the hotbar slot has to be read directly. (Off-hand swaps
        // cannot reach an armour slot on any supported version.)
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
        // Only right-clicks equip armour; filtering here stops every swing of
        // a held helmet from being cancelled and spamming the message.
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

    /** Also reachable from the platform's version-specific listeners. */
    fun isForeignArmor(item: ItemStack?, player: Player): Boolean {
        val owner = loadouts.teamOf(item) ?: return false
        val team = registry.find(player)?.team ?: return true
        return owner != team
    }
}
