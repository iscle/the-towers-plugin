package dev.iscle.thetowers.bootstrap

import dev.iscle.thetowers.command.TowersCommand
import dev.iscle.thetowers.config.ConfigLoader
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.util.minecraftRelease
import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin

/** Plugin entry point shared by both jars. */
abstract class TowersPluginBase : JavaPlugin(), TowersCommand.Host {
    private var services: TowersServices? = null
    private var messages: Messages? = null

    protected abstract fun createPlatform(): TowersPlatform

    protected abstract val supportedVersions: IntRange

    protected abstract val supportedVersionsLabel: String

    protected abstract val otherVariant: String

    final override fun onEnable() {
        if (!checkServerVersion()) {
            server.pluginManager.disablePlugin(this)
            return
        }

        saveDefaultConfig()

        val towersConfig = ConfigLoader(logger).load(config)
        val messages = Messages(this).apply { load() }
        this.messages = messages

        val platform = createPlatform()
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

    final override fun onDisable() {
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

    private fun checkServerVersion(): Boolean {
        val raw = Bukkit.getBukkitVersion()
        val release = minecraftRelease(raw)
        if (release == null) {
            logger.warning("Could not read the server version from '$raw'; continuing anyway")
            return true
        }
        if (release in supportedVersions) return true
        logger.severe(
            "This jar is the Minecraft $supportedVersionsLabel build of The Towers, " +
                "but this server is Minecraft ${raw.substringBefore('-')}. Install $otherVariant instead.",
        )
        return false
    }

    final override fun captureWorldTemplate(onDone: (Boolean) -> Unit) {
        val services = services ?: return onDone(false)
        val scheduler = services.scheduler
        scheduler.ensureSync {
            val world = services.arena.world ?: return@ensureSync onDone(false)
            val autoSave = world.isAutoSave
            world.isAutoSave = false
            // The template is a copy of the files, so flush the world first.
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

    final override fun reloadMessages() {
        reloadConfig()
        messages?.load()
        logger.info("Reloaded messages.yml (restart the server to apply config.yml geometry changes)")
    }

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

    /** PlayerJoinEvent doesn't fire for players who are online during a /reload. */
    private fun adoptOnlinePlayers(services: TowersServices) {
        val online = server.onlinePlayers
        if (online.isEmpty()) return
        logger.info("Adopting ${online.size} player(s) that were already online")
        online.forEach(services.connections::welcome)
    }

    private fun bootstrapWorldState(services: TowersServices, config: TowersConfig) {
        val scheduler = services.scheduler
        val containers = services.containers

        scheduler.async {
            runCatching { containers.loadFromDatabase() }
                .onFailure { logger.warning("Could not read the container baseline: ${it.message}") }
            val crashed = runCatching { services.reset.hasUnfinishedMatches() }.getOrDefault(false)

            scheduler.sync {
                if (!containers.isLoaded) {
                    logger.info("No container baseline stored yet; capturing one now")
                    containers.captureBaseline()
                }
                // Recover first, or the template would capture the damaged map.
                if (crashed) {
                    services.reset.recoverCrashedMatches { prepareTemplate(services, config) }
                } else {
                    prepareTemplate(services, config)
                }
            }
        }
    }

    private fun prepareTemplate(services: TowersServices, config: TowersConfig) {
        val purged = config.legacy.autoPurgeOnEnable &&
            services.legacyCleanup.purge(dryRun = false).blocksRemoved > 0
        if (!services.worldTemplate.exists) {
            logger.info("No pristine world template found; capturing one from the current map state.")
            logger.info("If the map is NOT pristine right now, restore it and run /towers template capture.")
        } else if (!purged) {
            return
        }
        captureWorldTemplate { }
    }

    private fun registerCommands(services: TowersServices) {
        val executor = services.command
        getCommand("towers")?.apply {
            setExecutor(executor)
            tabCompleter = executor
        } ?: logger.warning("Command 'towers' is missing from plugin.yml")
    }
}
