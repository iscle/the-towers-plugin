package dev.iscle.thetowers.bootstrap

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.arena.ItemSpawnerService
import dev.iscle.thetowers.arena.reset.BlockJournal
import dev.iscle.thetowers.arena.reset.ContainerSnapshotService
import dev.iscle.thetowers.arena.reset.JournalRollbackStrategy
import dev.iscle.thetowers.arena.reset.LegacyCleanupService
import dev.iscle.thetowers.arena.reset.MapResetCoordinator
import dev.iscle.thetowers.arena.reset.WorldSwapStrategy
import dev.iscle.thetowers.arena.reset.WorldTemplateService
import dev.iscle.thetowers.command.TowersCommand
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.CountdownService
import dev.iscle.thetowers.game.GameManager
import dev.iscle.thetowers.game.LoadoutService
import dev.iscle.thetowers.game.MatchContext
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.RespawnService
import dev.iscle.thetowers.game.ScoreService
import dev.iscle.thetowers.game.SoundPlayer
import dev.iscle.thetowers.game.TeamService
import dev.iscle.thetowers.listener.BuildListener
import dev.iscle.thetowers.listener.CombatListener
import dev.iscle.thetowers.listener.ConnectionListener
import dev.iscle.thetowers.listener.MovementListener
import dev.iscle.thetowers.listener.PadListener
import dev.iscle.thetowers.listener.ProtectionListener
import dev.iscle.thetowers.listener.WorldListener
import dev.iscle.thetowers.platform.PlatformHooks
import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.storage.ContainerBaselineRepository
import dev.iscle.thetowers.storage.Database
import dev.iscle.thetowers.storage.MatchRepository
import dev.iscle.thetowers.storage.PlayerStatsRepository
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.ui.SidebarService
import dev.iscle.thetowers.util.Scheduler
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

/**
 * The composition root: every object the plugin needs, wired by constructor.
 *
 * Deliberately hand-written rather than a DI container. The graph is small and
 * fixed, a container would add reflection and a runtime dependency, and the
 * one framework worth using here ships Java 11 bytecode - which a 1.7.10
 * server cannot load.
 *
 * Reading this file top to bottom is the same as reading the dependency graph.
 */
class TowersServices(
    plugin: Plugin,
    val config: TowersConfig,
    val messages: Messages,
    val platform: TowersPlatform,
    host: TowersCommand.Host,
) {
    private val logger = plugin.logger

    val scheduler = Scheduler(plugin)
    val context = MatchContext()

    // ------------------------------------------------------------- storage
    val database = Database(plugin.dataFolder, config.databaseFile, logger)
    private val matchRepository = MatchRepository(database)
    val statsRepository = PlayerStatsRepository(database)
    private val journalRepository = BlockJournalRepository(database)
    private val baselineRepository = ContainerBaselineRepository(database)

    // --------------------------------------------------------------- arena
    val arena = ArenaService(config)
    val itemSpawners = ItemSpawnerService(config, arena, scheduler)
    private val journal = BlockJournal(platform.blocks, journalRepository, config.reset.crashSafeJournal)
    val containers = ContainerSnapshotService(
        arena, baselineRepository, platform.blocks, platform.chunks, scheduler, logger,
    )
    val worldTemplate = WorldTemplateService(config, logger, plugin)
    private val swapStrategy = WorldSwapStrategy(config, arena, worldTemplate, scheduler, logger)
    private val rollbackStrategy = JournalRollbackStrategy(
        config, arena, platform.blocks, journal, containers, journalRepository, matchRepository, scheduler, logger,
    )
    val reset = MapResetCoordinator(
        config, swapStrategy, rollbackStrategy, journal, journalRepository, matchRepository, scheduler, logger,
    ).apply { platformName = platform.name }
    val legacyCleanup = LegacyCleanupService(config, arena, platform.blocks, logger)

    // ---------------------------------------------------------------- game
    val registry = PlayerRegistry()
    private val scores = ScoreService(config)
    private val loadouts = LoadoutService(config, platform.items, platform.players)
    val sidebar = SidebarService(config, registry, scores, messages, platform.sidebar)
    val teams = TeamService(config, context, registry, arena, loadouts, sidebar, messages, platform.players)
    private val respawns = RespawnService(
        config, context, registry, arena, loadouts, messages, platform.players, scheduler,
    )
    private val countdown = CountdownService(messages, platform.ui, SoundPlayer(), scheduler)

    val game = GameManager(
        config, context, arena, registry, teams, scores, respawns, countdown, loadouts, reset,
        itemSpawners, sidebar, platform.ui, platform.players, messages, matchRepository, statsRepository,
        scheduler, logger,
    )

    // ----------------------------------------------------------- listeners
    private val padListener = PadListener(config, arena, registry, teams, loadouts, platform.players)
    private val protectionListener =
        ProtectionListener(context, arena, registry, loadouts, messages, platform.players)

    private val coreListeners: List<Listener> = listOf(
        ConnectionListener(arena, registry, teams, respawns, game, sidebar, statsRepository, padListener),
        padListener,
        MovementListener(config, context, arena, registry, teams, game),
        CombatListener(config, context, arena, registry, game),
        BuildListener(config, context, arena, registry, reset, platform.blocks, messages),
        protectionListener,
        WorldListener(arena),
    )

    /**
     * Bridges the platform's version-specific listeners back into the game.
     *
     * Platform modules never import game logic; they report through this.
     */
    private val hooks = object : PlatformHooks {
        override fun onBlockWillChange(block: Block) {
            if (!context.isRecording) return
            if (!arena.isManaged(block)) return
            reset.record(block)
        }

        override fun onBlocksWillChange(blocks: Collection<Block>) {
            blocks.forEach(::onBlockWillChange)
        }

        override fun shouldCancelItemPickup(player: Player): Boolean =
            platform.players.isSpectating(player)

        override fun isForeignTeamGear(player: Player, item: ItemStack?): Boolean {
            val owner = loadouts.teamOf(item) ?: return false
            return owner != registry.find(player)?.team
        }

        override fun denyWithMessage(player: Player, messageKey: String) {
            messages.send(player, messageKey)
        }
    }

    val listeners: List<Listener> get() = coreListeners + platform.versionListeners(hooks)

    val command = TowersCommand(
        config, context, arena, registry, teams, scores, game, containers, legacyCleanup,
        statsRepository, messages, scheduler, reset, worldTemplate, host,
    )
}
