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
        val block = event.blockPlaced
        if (block.world != arena.world) return
        if (!canBuild(event.player, block, placing = true)) {
            event.isCancelled = true
            return
        }
        if (context.isRecording) reset.record(event.blockReplacedState)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onMultiPlace(event: BlockMultiPlaceEvent) {
        if (event.blockPlaced.world != arena.world) return
        if (!context.isRecording) return
        event.replacedBlockStates.forEach(reset::record)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        val block = event.block
        if (block.world != arena.world) return
        if (!canBuild(event.player, block, placing = false)) {
            event.isCancelled = true
            return
        }
        if (context.isRecording) reset.record(block)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBucketEmpty(event: PlayerBucketEmptyEvent) {
        val block = event.blockClicked.getRelative(event.blockFace)
        if (block.world != arena.world) return
        // The target block is still air, so check the bucket itself.
        if (event.bucket in config.protection.blacklistedBlocks) {
            messages.send(event.player, "protection.blacklisted")
            event.isCancelled = true
            return
        }
        if (!canBuild(event.player, block, placing = true)) {
            event.isCancelled = true
            return
        }
        if (context.isRecording) reset.record(block)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBucketFill(event: PlayerBucketFillEvent) {
        val block = event.blockClicked
        if (block.world != arena.world) return
        if (!canBuild(event.player, block, placing = false)) {
            event.isCancelled = true
            return
        }
        if (context.isRecording) reset.record(block)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEntityExplode(event: EntityExplodeEvent) = recordAll(event.blockList())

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
        if (!context.isRecording) return
        for (block in blocks) {
            recordIfManaged(block)
            recordIfManaged(block.getRelative(direction))
            recordIfManaged(block.getRelative(direction.oppositeFace))
        }
    }

    private fun recordAll(blocks: List<Block>) {
        if (!context.isRecording) return
        for (block in blocks) recordIfManaged(block)
    }

    private fun recordIfManaged(block: Block) {
        if (!context.isRecording) return
        if (!arena.isManaged(block)) return
        reset.record(block)
    }

    private fun canBuild(player: Player, block: Block, placing: Boolean): Boolean {
        // Anything goes after a win, as long as the reset can undo it.
        if (context.state == GameState.ENDING) return arena.isManaged(block)
        if (player.hasPermission("towers.admin") && !context.isLive) return true
        val session = registry.find(player)
        if (session?.playing != true || !context.isLive) return false

        if (config.protection.protectObserverDeck && arena.observerDeck.contains(block)) {
            messages.send(player, "protection.no-build-observer")
            return false
        }
        if (block.world != arena.world || !arena.arenaRegion.contains(block)) {
            messages.send(player, "protection.no-build-outside")
            return false
        }
        if (config.protection.protectTowers && arena.towerOwnerAt(block.x, block.y, block.z) != null) {
            messages.send(player, "protection.no-build-tower")
            return false
        }
        if (!placing && config.protection.protectContainers && blocks.isContainer(block.state)) {
            messages.send(player, "protection.no-break-container")
            return false
        }
        if (placing && block.type in config.protection.blacklistedBlocks) {
            messages.send(player, "protection.blacklisted")
            return false
        }
        return true
    }
}
