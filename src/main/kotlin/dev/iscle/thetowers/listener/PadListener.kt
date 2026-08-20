package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.BlockPos
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.LoadoutService
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.TeamService
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.util.giveOrDrop
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.block.Block
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import java.util.UUID

/**
 * Wires the map's original pressure plates and buttons to plugin actions.
 *
 * Keeping the physical controls means the map still *reads* the way it did in
 * 2013 - players walk onto the same plate to pick a team - while the logic
 * behind it is a plain event handler instead of a redstone clock.
 */
@SingleIn(AppScope::class)
@Inject
class PadListener(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val teams: TeamService,
    private val loadouts: LoadoutService,
) : Listener {

    /** Last time a player triggered a one-shot pad, per UUID. */
    private val lastTrigger = HashMap<UUID, Long>()

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onInteract(event: PlayerInteractEvent) {
        val block = event.clickedBlock ?: return
        if (block.world != arena.world) return
        when (event.action) {
            Action.PHYSICAL -> handlePlate(event.player, block)
            // Both hands fire an interact event; only act on the main one.
            Action.RIGHT_CLICK_BLOCK -> if (event.hand == EquipmentSlot.HAND) {
                handleButton(event.player, block)
            }

            else -> Unit
        }
    }

    private fun handlePlate(player: Player, block: Block) {
        val pads = config.pads
        for (team in GameTeam.entries) {
            // The ready plate is a *held* control: standing on it means ready,
            // stepping off cancels. PHYSICAL fires repeatedly while a player
            // stands there, so this must be idempotent - never a toggle.
            if (block.matches(pads.ready.getValue(team))) {
                val session = registry.find(player) ?: return
                if (session.team == team) teams.setReady(player, true)
                return
            }
        }

        // Everything else is a one-shot action, and PHYSICAL would otherwise
        // re-fire several times per second while the player stands on it.
        if (!claimTrigger(player)) return

        for (team in GameTeam.entries) {
            if (block.matches(pads.joinTeam.getValue(team))) {
                teams.joinTeam(player, team)
                return
            }
            if (block.matches(pads.leaveTeam.getValue(team))) {
                teams.leaveTeam(player)
                return
            }
        }
        if (block.matches(pads.joinObserver)) {
            teams.joinObserver(player)
            return
        }
        if (block.matches(pads.leaveObserver)) {
            teams.leaveObserver(player)
            return
        }
        if (block.matches(pads.ruleBook)) {
            player.giveOrDrop(loadouts.ruleBook())
        }
    }

    private fun handleButton(player: Player, block: Block) {
        if (!claimTrigger(player)) return
        // The lobby's "Spawn" / "Map" buttons became simple teleports.
        if (block.x == SPAWN_BUTTON_X && block.y == BUTTON_Y && block.z == BUTTON_Z) {
            player.teleport(arena.hub)
        } else if (block.x == MAP_BUTTON_X && block.y == BUTTON_Y && block.z == BUTTON_Z) {
            player.teleport(arena.mapPreview)
        }
    }

    /** Debounce; returns false while the player is still in cooldown. */
    private fun claimTrigger(player: Player): Boolean {
        val now = System.currentTimeMillis()
        val previous = lastTrigger[player.uniqueId]
        if (previous != null && now - previous < TRIGGER_COOLDOWN_MS) return false
        lastTrigger[player.uniqueId] = now
        return true
    }

    fun forget(player: Player) {
        lastTrigger.remove(player.uniqueId)
    }

    private fun Block.matches(pos: BlockPos): Boolean = x == pos.x && y == pos.y && z == pos.z

    private companion object {
        const val SPAWN_BUTTON_X = -1
        const val MAP_BUTTON_X = 1
        const val BUTTON_Y = 70
        const val BUTTON_Z = 1028
        const val TRIGGER_COOLDOWN_MS = 1000L
    }
}
