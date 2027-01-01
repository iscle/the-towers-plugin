package dev.iscle.thetowers.ui

import dev.iscle.thetowers.model.GameTeam
import org.bukkit.Bukkit
import org.bukkit.ChatColor
import org.bukkit.command.CommandSender
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/** Loads and formats the messages in the language set in config.yml. */
class Messages(private val plugin: Plugin) {
    private var config: YamlConfiguration = YamlConfiguration()
    private var prefix: String = ""

    /** Who sees broadcasts. */
    var audience: () -> Collection<Player> = { emptyList() }

    fun load() {
        val language = plugin.config.getString("language", ENGLISH)!!.lowercase()
        val fileName = if (language == ENGLISH) ENGLISH_FILE else "messages_$language.yml"
        val file = File(plugin.dataFolder, fileName)
        val bundled = plugin.getResource(fileName)?.use(::read)
        if (!file.exists() && bundled != null) plugin.saveResource(fileName, false)

        config = if (file.exists()) {
            file.inputStream().use(::read)
        } else {
            plugin.logger.warning("There is no translation for '$language' ($fileName); using English")
            YamlConfiguration()
        }
        // Fill in keys missing from the file with the bundled translation, then with English.
        val defaults = plugin.getResource(ENGLISH_FILE)!!.use(::read)
        bundled?.getValues(true)?.forEach { (key, value) ->
            if (value !is ConfigurationSection) defaults.set(key, value)
        }
        config.setDefaults(defaults)
        prefix = raw("prefix")
    }

    /** Always UTF-8, unlike the system encoding that old servers read files with. */
    private fun read(stream: InputStream): YamlConfiguration =
        YamlConfiguration.loadConfiguration(InputStreamReader(stream, StandardCharsets.UTF_8))

    /** The team's name in its colour. */
    fun teamName(team: GameTeam): String =
        "${team.chatColor}${ChatColor.BOLD}${plainTeamName(team)}${ChatColor.RESET}"

    fun plainTeamName(team: GameTeam): String = raw("team-names.${team.id.lowercase()}")

    /** Finds a team by its translated or English name. */
    fun findTeam(name: String): GameTeam? =
        GameTeam.entries.firstOrNull { plainTeamName(it).equals(name, ignoreCase = true) } ?: GameTeam.byId(name)

    fun raw(path: String, vararg placeholders: Pair<String, Any?>): String =
        format(config.getString(path) ?: path, placeholders)

    fun list(path: String, vararg placeholders: Pair<String, Any?>): List<String> =
        config.getStringList(path).map { format(it, placeholders) }

    private fun format(template: String, placeholders: Array<out Pair<String, Any?>>): String {
        var text = template
        for ((key, value) in placeholders) {
            text = text.replace("<$key>", value?.toString() ?: "")
        }
        return ChatColor.translateAlternateColorCodes('&', text)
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

    private companion object {
        const val ENGLISH = "en"
        const val ENGLISH_FILE = "messages.yml"
    }
}
