package dev.iscle.thetowers.ui

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/** Shared boss bar used for the start countdown and the reset progress. */
@SingleIn(AppScope::class)
@Inject
class BossBarService(private val plugin: Plugin) {

    private var bar: BossBar? = null

    private fun bar(): BossBar {
        bar?.let { return it }
        val key = NamespacedKey(plugin, "towers")
        val created = Bukkit.getBossBar(key)
            ?: Bukkit.createBossBar(key, "", BarColor.WHITE, BarStyle.SOLID)
        bar = created
        return created
    }

    fun show(title: String, progress: Double, color: BarColor = BarColor.WHITE) {
        val b = bar()
        b.setTitle(title)
        b.color = color
        b.progress = progress.coerceIn(0.0, 1.0)
        b.isVisible = true
        for (player in Bukkit.getOnlinePlayers()) {
            if (!b.players.contains(player)) b.addPlayer(player)
        }
    }

    fun addPlayer(player: Player) {
        bar?.takeIf { it.isVisible }?.addPlayer(player)
    }

    fun removePlayer(player: Player) {
        bar?.removePlayer(player)
    }

    fun hide() {
        bar?.let {
            it.isVisible = false
            it.removeAll()
        }
    }

    fun dispose() {
        bar?.removeAll()
        bar = null
        Bukkit.removeBossBar(NamespacedKey(plugin, "towers"))
    }
}
