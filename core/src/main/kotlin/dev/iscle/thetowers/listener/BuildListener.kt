package dev.iscle.thetowers.listener

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.arena.reset.MapResetCoordinator
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.MatchContext
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.model.GameState
import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.ui.Messages
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.BlockFormEvent
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.block.BlockIgniteEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.BlockMultiPlaceEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.BlockSpreadEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent

/** Enforces the building rules and records block changes for the reset. */
class BuildListener(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val reset: MapResetCoordinator,
    private val blocks: BlockAdapter,
    private val messages: Messages,
) : Listener {
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onPlace(event: BlockPlaceEvent) {
        if (checkBuild(event, event.player, event.blockPlaced, placing = true)) {
            reset.record(event.blockReplacedState)
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onMultiPlace(event: BlockMultiPlaceEvent) {
        if (event.blockPlaced.world != arena.world || !context.isRecording) return
        event.replacedBlockStates.forEach(reset::record)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        if (checkBuild(event, event.player, event.block, placing = false)) reset.record(event.block)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBucketEmpty(event: PlayerBucketEmptyEvent) {
        val block = event.blockClicked.getRelative(event.blockFace)
        // The target block is still air, so check the bucket itself.
        if (block.world == arena.world && event.bucket in config.protection.blacklistedBlocks) {
            messages.send(event.player, "protection.blacklisted")
            event.isCancelled = true
            return
        }
        if (checkBuild(event, event.player, block, placing = true)) reset.record(block)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBucketFill(event: PlayerBucketFillEvent) {
        val block = event.blockClicked
        if (checkBuild(event, event.player, block, placing = false)) reset.record(block)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEntityExplode(event: EntityExplodeEvent) = event.blockList().forEach(::recordIfManaged)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onIgnite(event: BlockIgniteEvent) = recordIfManaged(event.block)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBurn(event: BlockBurnEvent) = recordIfManaged(event.block)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onFade(event: BlockFadeEvent) = recordIfManaged(event.block)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onForm(event: BlockFormEvent) = recordIfManaged(event.block)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onSpread(event: BlockSpreadEvent) = recordIfManaged(event.block)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onFlow(event: BlockFromToEvent) = recordIfManaged(event.toBlock)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEntityChangeBlock(event: EntityChangeBlockEvent) = recordIfManaged(event.block)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPistonExtend(event: BlockPistonExtendEvent) = recordPistonMove(event.blocks, event.direction)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPistonRetract(event: BlockPistonRetractEvent) =
        recordPistonMove(blocks.pistonRetractBlocks(event), event.direction)

    private fun recordPistonMove(blocks: List<Block>, direction: BlockFace) {
        for (block in blocks) {
            recordIfManaged(block)
            recordIfManaged(block.getRelative(direction))
            recordIfManaged(block.getRelative(direction.oppositeFace))
        }
    }

    private fun recordIfManaged(block: Block) {
        if (context.isRecording && arena.isManaged(block)) reset.record(block)
    }

    /** Cancels the event if the player can't build there. Returns true if the change should be recorded. */
    private fun checkBuild(event: Cancellable, player: Player, block: Block, placing: Boolean): Boolean {
        if (block.world != arena.world) return false
        if (!canBuild(player, block, placing)) {
            event.isCancelled = true
            return false
        }
        return context.isRecording
    }

    private fun canBuild(player: Player, block: Block, placing: Boolean): Boolean {
        // Anything goes after a win, as long as the reset can undo it.
        if (context.state == GameState.ENDING) return arena.isManaged(block)
        if (player.hasPermission("towers.admin") && !context.isLive) return true
        if (!context.isLive || registry.find(player)?.playing != true) return false

        val rules = config.protection
        val reason = when {
            rules.protectObserverDeck && arena.observerDeck.contains(block) -> "protection.no-build-observer"
            !arena.arenaRegion.contains(block) -> "protection.no-build-outside"
            rules.protectTowers && arena.towerOwnerAt(block.x, block.y, block.z) != null -> "protection.no-build-tower"
            !placing && rules.protectContainers && blocks.isContainer(block.state) -> "protection.no-break-container"
            placing && block.type in rules.blacklistedBlocks -> "protection.blacklisted"
            else -> return true
        }
        messages.send(player, reason)
        return false
    }
}
