package dev.iscle.thetowers

import dev.iscle.thetowers.config.ConfigLoader
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.di.TowersGraph
import dev.iscle.thetowers.ui.Messages
import dev.zacsweers.metro.createGraphFactory
import org.bukkit.plugin.java.JavaPlugin

/**
 * The Towers - gameplay engine and map reset for the classic 2013 PvP map.
 *
 * The original map drove everything from ~120 command blocks on always-on
 * redstone clocks, and had no way to undo the damage a match did. This plugin
 * replaces that with event-driven logic, and restores the map afterwards by
 * copying the pristine region files back over the live ones.
 */
class TheTowersPlugin : JavaPlugin() {

    private var graph: TowersGraph? = null
    private var messages: Messages? = null

    override fun onEnable() {
        saveDefaultConfig()

        val towersConfig = ConfigLoader(logger).load(config)
        val messages = Messages(this).apply { load() }
        this.messages = messages

        val graph = createGraphFactory<TowersGraph.Factory>().create(this, towersConfig, messages)
        this.graph = graph

        if (!resolveArenaWorld(graph, towersConfig)) {
            logger.severe(
                "World '${towersConfig.worldName}' is neither loaded nor present in the server " +
                    "directory. Put the map folder next to your main world (or load it with a " +
                    "world manager) and restart; the plugin stays idle until then.",
            )
            return
        }

        if (!bootstrapStorage(graph)) {
            logger.severe("The Towers could not open its database; disabling to avoid running half-configured.")
            server.pluginManager.disablePlugin(this)
            return
        }
        graph.listeners.forEach { server.pluginManager.registerEvents(it, this) }
        registerCommands(graph)
        graph.gameManager.enable()
        adoptOnlinePlayers(graph)
        bootstrapWorldState(graph, towersConfig)

        logger.info("The Towers enabled (world '${towersConfig.worldName}')")
    }

    override fun onDisable() {
        val graph = graph ?: return
        runCatching { graph.gameManager.disable() }
            .onFailure { logger.warning("Failed to shut down the game manager: ${it.message}") }
        runCatching { graph.itemSpawnerService.stop() }
        runCatching { graph.database.close() }
        runCatching { messages?.close() }
        this.graph = null
        this.messages = null
        logger.info("The Towers disabled")
    }

    /** Re-reads `messages.yml`; called by `/towers reload`. */
    fun reloadMessages() {
        reloadConfig()
        messages?.load()
        logger.info("Reloaded messages.yml (restart the server to apply config.yml geometry changes)")
    }

    // ------------------------------------------------------------- bootstrap

    private fun bootstrapStorage(graph: TowersGraph): Boolean =
        runCatching { graph.database.open() }
            .onFailure { logger.severe("Could not open the database: ${it.message}") }
            .isSuccess

    private fun resolveArenaWorld(graph: TowersGraph, config: TowersConfig): Boolean {
        val arena = graph.arenaService
        if (arena.resolveWorld() != null) return true
        if (!config.autoLoadWorld) return false
        logger.info("World '${config.worldName}' is not loaded; loading it from disk")
        return arena.loadWorldFromDisk() != null
    }

    /**
     * Registers players who were already online.
     *
     * On a `/reload` or a hot install, `PlayerJoinEvent` never fires for them,
     * and every protection in the plugin keys off having a session - so
     * without this they would be invisible to the game and unprotected.
     */
    private fun adoptOnlinePlayers(graph: TowersGraph) {
        val online = server.onlinePlayers
        if (online.isEmpty()) return
        logger.info("Adopting ${online.size} player(s) that were already online")
        for (player in online) {
            graph.playerRegistry.register(player)
            graph.sidebarService.attach(player)
            graph.teamService.sendToLobby(player)
            graph.sidebarService.updateNameTag(player)
        }
    }

    /**
     * Everything that needs the world: the container baseline, the pristine
     * template and crash recovery.
     */
    private fun bootstrapWorldState(graph: TowersGraph, config: TowersConfig) {
        val scheduler = graph.scheduler
        val containers = graph.containerSnapshotService

        scheduler.async {
            runCatching { containers.loadFromDatabase() }
                .onFailure { logger.warning("Could not read the container baseline: ${it.message}") }
            // Whether a previous run crashed decides the order of everything
            // below, so it is read first - and off the main thread.
            val crashed = runCatching { graph.mapResetCoordinator.hasUnfinishedMatches() }.getOrDefault(false)

            scheduler.sync {
                if (!containers.isLoaded) {
                    logger.info("No container baseline stored yet; capturing one now")
                    containers.captureBaseline()
                }

                if (config.legacy.autoPurgeOnEnable) graph.legacyCleanupService.purge(dryRun = false)

                if (crashed) {
                    // Recover first: capturing a template now would enshrine
                    // the damage from the match the server died in.
                    graph.mapResetCoordinator.recoverCrashedMatches()
                    return@sync
                }
                if (!graph.worldTemplateService.exists) {
                    logger.info("No pristine world template found; capturing one from the current map state.")
                    logger.info("If the map is NOT pristine right now, restore it and run /towers template capture.")
                    captureTemplate(graph)
                }
            }
        }
    }

    /**
     * Flushes the world to disk before copying it.
     *
     * The template is a copy of the *files*, so it is only correct if the
     * files match the world the server has in memory - hence the explicit
     * save, and the auto-save pause that stops the server writing underneath
     * the copy.
     */
    private fun captureTemplate(graph: TowersGraph, onDone: (Boolean) -> Unit = {}) {
        val scheduler = graph.scheduler
        scheduler.requireSync()
        val world = graph.arenaService.world ?: run {
            onDone(false)
            return
        }
        val autoSave = world.isAutoSave
        world.isAutoSave = false
        world.save()
        val folder = world.worldFolder

        scheduler.async {
            val captured = graph.worldTemplateService.capture(folder)
            scheduler.sync {
                graph.arenaService.world?.isAutoSave = autoSave
                onDone(captured)
            }
        }
    }

    /** Used by `/towers template capture`. */
    fun captureWorldTemplate(onDone: (Boolean) -> Unit) {
        val graph = graph ?: return onDone(false)
        captureTemplate(graph, onDone)
    }

    private fun registerCommands(graph: TowersGraph) {
        val executor = graph.towersCommand
        getCommand("towers")?.apply {
            setExecutor(executor)
            tabCompleter = executor
        } ?: logger.warning("Command 'towers' is missing from plugin.yml")
    }
}
