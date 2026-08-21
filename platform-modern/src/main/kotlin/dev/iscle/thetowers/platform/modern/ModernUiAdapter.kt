package dev.iscle.thetowers.platform.modern

import dev.iscle.thetowers.platform.UiAdapter
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/** Titles, action bars and a real boss bar. */
class ModernUiAdapter(private val plugin: Plugin) : UiAdapter {

    private val key = NamespacedKey(plugin, "towers")
    private var bar: BossBar? = null

    override fun title(player: Player, title: String, subtitle: String, fadeIn: Int, stay: Int, fadeOut: Int) {
        @Suppress("DEPRECATION")
        player.sendTitle(title, subtitle, fadeIn, stay, fadeOut)
    }

    override fun actionBar(player: Player, text: String) {
        player.spigot().sendMessage(
            net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
            *net.md_5.bungee.api.chat.TextComponent.fromLegacyText(text),
        )
    }

    override fun showProgress(
        players: Collection<Player>,
        text: String,
        progress: Double,
        style: UiAdapter.ProgressStyle,
    ) {
        val current = bar ?: (Bukkit.getBossBar(key) ?: Bukkit.createBossBar(key, text, BarColor.WHITE, BarStyle.SOLID))
            .also { bar = it }
        current.setTitle(text)
        current.color = when (style) {
            UiAdapter.ProgressStyle.NEUTRAL -> BarColor.WHITE
            UiAdapter.ProgressStyle.WARNING -> BarColor.YELLOW
            UiAdapter.ProgressStyle.DANGER -> BarColor.RED
        }
        current.progress = progress.coerceIn(0.0, 1.0)
        current.isVisible = true
        for (player in players) {
            if (!current.players.contains(player)) current.addPlayer(player)
        }
    }

    override fun hideProgress() {
        bar?.let {
            it.isVisible = false
            it.removeAll()
        }
    }

    override fun dispose() {
        bar?.removeAll()
        bar = null
        Bukkit.removeBossBar(key)
    }
}
