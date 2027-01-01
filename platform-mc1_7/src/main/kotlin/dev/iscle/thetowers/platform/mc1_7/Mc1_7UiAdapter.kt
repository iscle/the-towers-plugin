package dev.iscle.thetowers.platform.mc1_7

import dev.iscle.thetowers.platform.UiAdapter
import org.bukkit.entity.Player

class Mc1_7UiAdapter : UiAdapter {
    private var lastProgressText: String = ""

    override fun title(player: Player, title: String, subtitle: String, fadeIn: Int, stay: Int, fadeOut: Int) {
        if (title.isNotEmpty()) player.sendMessage(title)
        if (subtitle.isNotEmpty()) player.sendMessage(subtitle)
    }

    override fun actionBar(player: Player, text: String) {
        player.sendMessage(text)
    }

    override fun showProgress(
        players: Collection<Player>,
        text: String,
        progress: Double,
        style: UiAdapter.ProgressStyle,
    ) {
        if (text == lastProgressText) return
        lastProgressText = text
        players.forEach { it.sendMessage(text) }
    }

    override fun hideProgress() {
        lastProgressText = ""
    }

    override fun dispose() = Unit
}
