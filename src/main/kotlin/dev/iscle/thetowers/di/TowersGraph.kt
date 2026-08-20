package dev.iscle.thetowers.di

import dev.iscle.thetowers.TheTowersPlugin
import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.arena.ItemSpawnerService
import dev.iscle.thetowers.arena.reset.BlockJournal
import dev.iscle.thetowers.arena.reset.ContainerSnapshotService
import dev.iscle.thetowers.arena.reset.LegacyCleanupService
import dev.iscle.thetowers.arena.reset.MapResetCoordinator
import dev.iscle.thetowers.arena.reset.WorldTemplateService
import dev.iscle.thetowers.command.TowersCommand
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.game.GameManager
import dev.iscle.thetowers.game.PlayerRegistry
import dev.iscle.thetowers.game.TeamService
import dev.iscle.thetowers.listener.BuildListener
import dev.iscle.thetowers.listener.CombatListener
import dev.iscle.thetowers.listener.ConnectionListener
import dev.iscle.thetowers.listener.MovementListener
import dev.iscle.thetowers.listener.PadListener
import dev.iscle.thetowers.listener.ProtectionListener
import dev.iscle.thetowers.listener.WorldListener
import dev.iscle.thetowers.storage.BlockJournalRepository
import dev.iscle.thetowers.storage.Database
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.ui.SidebarService
import dev.iscle.thetowers.util.Scheduler
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import org.bukkit.event.Listener
import org.bukkit.plugin.Plugin
import java.util.logging.Logger

/**
 * The plugin's object graph.
 *
 * Metro builds and validates this at compile time, so a missing or ambiguous
 * binding fails the build instead of the server. Everything is scoped to
 * [AppScope], which lives exactly as long as one plugin enable.
 */
@DependencyGraph(AppScope::class)
interface TowersGraph {

    // ------------------------------------------------------------- accessors

    val gameManager: GameManager
    val arenaService: ArenaService
    val itemSpawnerService: ItemSpawnerService
    val containerSnapshotService: ContainerSnapshotService
    val worldTemplateService: WorldTemplateService
    val legacyCleanupService: LegacyCleanupService
    val mapResetCoordinator: MapResetCoordinator
    val database: Database
    val scheduler: Scheduler
    val towersCommand: TowersCommand
    val playerRegistry: PlayerRegistry
    val teamService: TeamService
    val sidebarService: SidebarService

    val connectionListener: ConnectionListener
    val padListener: PadListener
    val movementListener: MovementListener
    val combatListener: CombatListener
    val buildListener: BuildListener
    val protectionListener: ProtectionListener
    val worldListener: WorldListener

    /** Every listener the plugin registers, in one place. */
    val listeners: List<Listener>
        get() = listOf(
            connectionListener,
            padListener,
            movementListener,
            combatListener,
            buildListener,
            protectionListener,
            worldListener,
        )

    // -------------------------------------------------------------- bindings

    @Provides
    fun providePlugin(plugin: TheTowersPlugin): Plugin = plugin

    @Provides
    fun provideLogger(plugin: TheTowersPlugin): Logger = plugin.logger

    /**
     * Built by hand because the file name comes from the config rather than
     * from another binding.
     */
    @Provides
    @SingleIn(AppScope::class)
    fun provideDatabase(plugin: TheTowersPlugin, config: TowersConfig, logger: Logger): Database =
        Database(plugin.dataFolder, config.databaseFile, logger)

    @Provides
    @SingleIn(AppScope::class)
    fun provideBlockJournal(repository: BlockJournalRepository, config: TowersConfig): BlockJournal =
        BlockJournal(repository, config.reset.crashSafeJournal)

    // --------------------------------------------------------------- factory

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(
            @Provides plugin: TheTowersPlugin,
            @Provides config: TowersConfig,
            @Provides messages: Messages,
        ): TowersGraph
    }
}
