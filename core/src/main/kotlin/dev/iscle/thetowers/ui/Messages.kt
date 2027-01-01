package dev.iscle.thetowers.ui

import org.bukkit.Bukkit
import org.bukkit.ChatColor
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/** Loads and formats messages.yml. */
class Messages(private val plugin: Plugin) {
    private var config: YamlConfiguration = YamlConfiguration()
    private var prefix: String = ""

    /** Who sees broadcasts. */
    var audience: () -> Collection<Player> = { emptyList() }

    fun load() {
        val file = File(plugin.dataFolder, FILE_NAME)
        if (!file.exists()) plugin.saveResource(FILE_NAME, false)
        config = YamlConfiguration.loadConfiguration(file)

        // Fill in keys missing from files created by older versions.
        plugin.getResource(FILE_NAME)?.use { stream ->
            val defaults = YamlConfiguration.loadConfiguration(InputStreamReader(stream, StandardCharsets.UTF_8))
            config.setDefaults(defaults)
            config.options().copyDefaults(true)
        }
        prefix = colorize(config.getString("prefix", "") ?: "")
    }

    fun raw(path: String, vararg placeholders: Pair<String, Any?>): String {
        var text = config.getString(path) ?: return path
        for ((key, value) in placeholders) {
            text = text.replace("<$key>", value?.toString() ?: "")
        }
        return colorize(text)
    }

    fun of(path: String, vararg placeholders: Pair<String, Any?>): String =
        prefix + raw(path, *placeholders)

    fun send(sender: CommandSender, path: String, vararg placeholders: Pair<String, Any?>) {
        sender.sendMessage(of(path, *placeholders))
    }

    /** Tells the sender if they don't have [permission]. */
    fun checkPermission(sender: CommandSender, permission: String): Boolean {
        if (sender.hasPermission(permission)) return true
        send(sender, "general.no-permission")
        return false
    }

    fun broadcast(path: String, vararg placeholders: Pair<String, Any?>) {
        val message = of(path, *placeholders)
        audience().forEach { it.sendMessage(message) }
        Bukkit.getConsoleSender().sendMessage(message)
    }

    private fun colorize(text: String): String = ChatColor.translateAlternateColorCodes('&', text)

    private companion object {
        const val FILE_NAME = "messages.yml"
    }
}
