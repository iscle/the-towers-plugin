package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.config.BlockPos
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.LoadoutService
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.TeamService
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.platform.PlayerAdapter
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.util.Permissions
import dev.iscle.thetowers.util.giveOrDrop
import org.bukkit.block.Block
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.entity.Player
import java.util.UUID

/** Handles the map's pressure plates and buttons. */
class PadListener(
    private val config: TowersConfig,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val teams: TeamService,
    private val loadouts: LoadoutService,
    private val messages: Messages,
    private val players: PlayerAdapter,
) : Listener {
    private val lastTrigger = HashMap<UUID, Long>()

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onInteract(event: PlayerInteractEvent) {
        val block = event.clickedBlock ?: return
        if (block.world != arena.world) return
        when (event.action) {
            Action.PHYSICAL -> handlePlate(event.player, block)
            Action.RIGHT_CLICK_BLOCK -> if (players.isMainHand(event)) {
                handleButton(event.player, block)
            }

            else -> Unit
        }
    }

    private fun handlePlate(player: Player, block: Block) {
        val readyTeam = GameTeam.entries.firstOrNull { block.matches(config.pads.ready.getValue(it)) }
        if (readyTeam != null) {
            // Fires repeatedly while the player stands on the plate, so never toggle.
            if (registry.find(player)?.team == readyTeam) teams.setReady(player, true)
            return
        }
        val action = plateAction(player, block) ?: return
        if (claimTrigger(player)) action()
    }

    private fun plateAction(player: Player, block: Block): (() -> Unit)? {
        val pads = config.pads
        for (team in GameTeam.entries) {
            if (block.matches(pads.joinTeam.getValue(team))) {
                return { if (messages.checkPermission(player, Permissions.PLAY)) teams.joinTeam(player, team) }
            }
            if (block.matches(pads.leaveTeam.getValue(team))) return { teams.leaveTeam(player) }
        }
        return when {
            block.matches(pads.joinObserver) -> ({
                if (messages.checkPermission(player, Permissions.OBSERVE)) teams.joinObserver(player)
            })
            block.matches(pads.leaveObserver) -> ({ teams.leaveObserver(player) })
            block.matches(pads.ruleBook) -> ({ player.giveOrDrop(loadouts.ruleBook()) })
            else -> null
        }
    }

    private fun handleButton(player: Player, block: Block) {
        val destination = when {
            block.y != BUTTON_Y || block.z != BUTTON_Z -> return
            block.x == SPAWN_BUTTON_X -> arena.hub
            block.x == MAP_BUTTON_X -> arena.mapPreview
            else -> return
        }
        if (claimTrigger(player)) player.teleport(destination)
    }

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
