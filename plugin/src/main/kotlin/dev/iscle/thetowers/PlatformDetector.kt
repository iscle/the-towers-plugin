package dev.iscle.thetowers

import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.platform.legacy.LegacyPlatform
import dev.iscle.thetowers.platform.modern.ModernPlatform
import org.bukkit.Bukkit
import org.bukkit.plugin.Plugin
import java.util.logging.Logger

/**
 * Picks the [TowersPlatform] implementation for the server it is running on.
 *
 * The dividing line is Minecraft 1.13, the "flattening" release that replaced
 * numeric block ids with block states. Everything below that uses the legacy
 * implementation.
 *
 * The two implementations are only *loaded* once chosen, so the modern one
 * referencing classes a 1.7.10 server has never heard of is harmless.
 */
object PlatformDetector {

    fun detect(plugin: Plugin, logger: Logger): TowersPlatform {
        val version = serverMinor()
        val platform = if (version >= FLATTENING_MINOR) {
            modernOrFallback(plugin, logger)
        } else {
            LegacyPlatform()
        }
        logger.info("Detected Minecraft 1.$version; using the ${platform.name} platform")
        return platform
    }

    /**
     * Falls back to the legacy implementation if the modern one cannot load.
     *
     * A `NoClassDefFoundError` here means the version guess was wrong, which
     * is worth surviving rather than failing to enable.
     */
    private fun modernOrFallback(plugin: Plugin, logger: Logger): TowersPlatform = try {
        ModernPlatform(plugin)
    } catch (error: LinkageError) {
        logger.warning("Modern platform failed to load (${error.message}); falling back to legacy")
        LegacyPlatform()
    }

    /**
     * The minor version, e.g. 7 for 1.7.10 and 21 for 1.21.4.
     *
     * `Bukkit.getBukkitVersion()` looks like "1.7.10-R0.1-SNAPSHOT" on every
     * version the plugin supports.
     */
    private fun serverMinor(): Int {
        val raw = Bukkit.getBukkitVersion()
        val match = Regex("""^(\d+)\.(\d+)""").find(raw) ?: return FLATTENING_MINOR
        return match.groupValues[2].toIntOrNull() ?: FLATTENING_MINOR
    }

    private const val FLATTENING_MINOR = 13
}
