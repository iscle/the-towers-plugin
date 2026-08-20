package dev.iscle.thetowers.ui

import net.kyori.adventure.audience.Audience
import net.kyori.adventure.platform.bukkit.BukkitAudiences
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Loads `messages.yml` and renders it through MiniMessage.
 *
 * Also owns the Adventure audience provider, which is what makes the plugin
 * work identically on Spigot and Paper.
 */
class Messages(private val plugin: Plugin) : AutoCloseable {

    private val miniMessage = MiniMessage.miniMessage()
    private lateinit var audiences: BukkitAudiences
    private var config: YamlConfiguration = YamlConfiguration()
    private var prefix: Component = Component.empty()

    fun load() {
        if (!::audiences.isInitialized) audiences = BukkitAudiences.create(plugin)

        val file = File(plugin.dataFolder, FILE_NAME)
        if (!file.exists()) plugin.saveResource(FILE_NAME, false)
        config = YamlConfiguration.loadConfiguration(file)

        // Merge in any keys added by a plugin update.
        plugin.getResource(FILE_NAME)?.use { stream ->
            val defaults = YamlConfiguration.loadConfiguration(InputStreamReader(stream, StandardCharsets.UTF_8))
            config.setDefaults(defaults)
            config.options().copyDefaults(true)
        }
        prefix = miniMessage.deserialize(config.getString("prefix", "")!!)
    }

    override fun close() {
        if (::audiences.isInitialized) audiences.close()
    }

    // ------------------------------------------------------------- audiences

    fun audience(sender: CommandSender): Audience = audiences.sender(sender)

    fun audience(player: Player): Audience = audiences.player(player)

    fun all(): Audience = audiences.all()

    // -------------------------------------------------------------- rendering

    /** Renders `path` from `messages.yml`, without the plugin prefix. */
    fun raw(path: String, vararg placeholders: Pair<String, Any?>): Component {
        val template = config.getString(path) ?: return Component.text(path)
        return miniMessage.deserialize(template, *placeholders.toResolvers())
    }

    /** Renders `path` with the plugin prefix prepended. */
    fun of(path: String, vararg placeholders: Pair<String, Any?>): Component =
        prefix.append(raw(path, *placeholders))

    fun send(sender: CommandSender, path: String, vararg placeholders: Pair<String, Any?>) {
        audience(sender).sendMessage(of(path, *placeholders))
    }

    /**
     * Renders `path` down to a legacy section-sign string.
     *
     * The Bukkit scoreboard and boss-bar APIs are string-based, so everything
     * that goes through them has to be flattened - but it still comes from
     * `messages.yml`, so it stays translatable.
     */
    fun legacy(path: String, vararg placeholders: Pair<String, Any?>): String =
        LegacyComponentSerializer.legacySection().serialize(raw(path, *placeholders))

    fun sendRaw(sender: CommandSender, component: Component) {
        audience(sender).sendMessage(component)
    }

    fun broadcast(path: String, vararg placeholders: Pair<String, Any?>) {
        all().sendMessage(of(path, *placeholders))
    }

    fun broadcastRaw(component: Component) {
        all().sendMessage(component)
    }

    private fun Array<out Pair<String, Any?>>.toResolvers(): Array<TagResolver> = Array(size) { index ->
        val (key, value) = this[index]
        when (value) {
            is Component -> Placeholder.component(key, value)
            else -> Placeholder.unparsed(key, value?.toString() ?: "")
        }
    }

    private companion object {
        const val FILE_NAME = "messages.yml"
    }
}
