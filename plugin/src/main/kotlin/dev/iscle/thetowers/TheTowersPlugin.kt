package dev.iscle.thetowers

import dev.iscle.thetowers.bootstrap.TowersServices
import dev.iscle.thetowers.command.TowersCommand
import dev.iscle.thetowers.config.ConfigLoader
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.ui.Messages
import org.bukkit.plugin.java.JavaPlugin

/**
 * The Towers - gameplay engine and map restore for the classic 2013 PvP map.
 *
 * The original map drove everything from ~120 command blocks on always-on
 * redstone clocks, and had no way to undo the damage a match did. This plugin
 * replaces that with event-driven logic, and restores the map afterwards by
 * copying the pristine region files back over the live ones.
 *
 * Runs on Minecraft 1.7.10 through 1.21: everything the two eras disagree on
 * sits behind `platform-api`, and the right implementation is chosen here.
 */
class TheTowersPlugin : JavaPlugin(), TowersCommand.Host {

    private var services: TowersServices? = null
    private var messages: Messages? = null

    override fun onEnable() {
        saveDefaultConfig()

        val towersConfig = ConfigLoader(logger).load(config)
        val messages = Messages(this).apply { load() }
        this.messages = messages

        val platform = PlatformDetector.detect(this, logger)
        val services = TowersServices(this, towersConfig, messages, platform, this)
        this.services = services

        if (!resolveArenaWorld(services, towersConfig)) {
            logger.severe(
                "World '${towersConfig.worldName}' is neither loaded nor present in the server " +
                    "directory. Put the map folder next to your main world (or load it with a " +
                    "world manager) and restart; the plugin stays idle until then.",
            )
            return
        }
        if (!openDatabase(services)) {
            logger.severe("The Towers could not open its database; disabling to avoid running half-configured.")
            server.pluginManager.disablePlugin(this)
            return
        }

        services.listeners.forEach { server.pluginManager.registerEvents(it, this) }
        registerCommands(services)
        services.game.enable()
        adoptOnlinePlayers(services)
        bootstrapWorldState(services, towersConfig)

        logger.info("The Towers enabled (world '${towersConfig.worldName}', ${platform.name})")
    }

    override fun onDisable() {
        val services = services ?: return
        runCatching { services.game.disable() }
            .onFailure { logger.warning("Failed to shut down the game manager: ${it.message}") }
        runCatching { services.itemSpawners.stop() }
        runCatching { services.platform.ui.dispose() }
        runCatching { services.database.close() }
        this.services = null
        this.messages = null
        logger.info("The Towers disabled")
    }

    // ------------------------------------------------------ TowersCommand.Host

    /**
     * Flushes the world to disk before copying it.
     *
     * The template is a copy of the *files*, so it is only correct if the
     * files match the world the server has in memory - hence the explicit
     * save, and the auto-save pause that stops the server writing underneath
     * the copy.
     */
    override fun captureWorldTemplate(onDone: (Boolean) -> Unit) {
        val services = services ?: return onDone(false)
        val scheduler = services.scheduler
        scheduler.ensureSync {
            val world = services.arena.world ?: return@ensureSync onDone(false)
            val autoSave = world.isAutoSave
            world.isAutoSave = false
            world.save()
            val folder = world.worldFolder

            scheduler.async {
                val captured = services.worldTemplate.capture(folder)
                scheduler.sync {
                    services.arena.world?.isAutoSave = autoSave
                    onDone(captured)
                }
            }
        }
    }

    override fun reloadMessages() {
        reloadConfig()
        messages?.load()
        logger.info("Reloaded messages.yml (restart the server to apply config.yml geometry changes)")
    }

    // ------------------------------------------------------------- bootstrap

    private fun resolveArenaWorld(services: TowersServices, config: TowersConfig): Boolean {
        val arena = services.arena
        if (arena.resolveWorld() != null) return true
        if (!config.autoLoadWorld) return false
        logger.info("World '${config.worldName}' is not loaded; loading it from disk")
        return arena.loadWorldFromDisk() != null
    }

    private fun openDatabase(services: TowersServices): Boolean =
        runCatching { services.database.open() }
            .onFailure { logger.severe("Could not open the database: ${it.message}") }
            .isSuccess

    /**
     * Registers players who were already online.
     *
     * On a `/reload` or a hot install, `PlayerJoinEvent` never fires for them,
     * and every protection in the plugin keys off having a session - so
     * without this they would be invisible to the game and unprotected.
     */
    private fun adoptOnlinePlayers(services: TowersServices) {
        val online = server.onlinePlayers
        if (online.isEmpty()) return
        logger.info("Adopting ${online.size} player(s) that were already online")
        for (player in online) {
            services.registry.register(player)
            services.sidebar.attach(player)
            services.teams.sendToLobby(player)
            services.sidebar.updateNameTag(player)
        }
    }

    /**
     * Everything that needs the world: the container baseline, the pristine
     * template and crash recovery.
     */
    private fun bootstrapWorldState(services: TowersServices, config: TowersConfig) {
        val scheduler = services.scheduler
        val containers = services.containers

        scheduler.async {
            runCatching { containers.loadFromDatabase() }
                .onFailure { logger.warning("Could not read the container baseline: ${it.message}") }
            // Whether a previous run crashed decides the order of everything
            // below, so it is read first - and off the main thread.
            val crashed = runCatching { services.reset.hasUnfinishedMatches() }.getOrDefault(false)

            scheduler.sync {
                if (!containers.isLoaded) {
                    logger.info("No container baseline stored yet; capturing one now")
                    containers.captureBaseline()
                }
                if (config.legacy.autoPurgeOnEnable) services.legacyCleanup.purge(dryRun = false)

                if (crashed) {
                    // Recover first: capturing a template now would enshrine
                    // the damage from the match the server died in.
                    services.reset.recoverCrashedMatches()
                    return@sync
                }
                if (!services.worldTemplate.exists) {
                    logger.info("No pristine world template found; capturing one from the current map state.")
                    logger.info("If the map is NOT pristine right now, restore it and run /towers template capture.")
                    captureWorldTemplate { }
                }
            }
        }
    }

    private fun registerCommands(services: TowersServices) {
        val executor = services.command
        getCommand("towers")?.apply {
            setExecutor(executor)
            tabCompleter = executor
        } ?: logger.warning("Command 'towers' is missing from plugin.yml")
    }
}
