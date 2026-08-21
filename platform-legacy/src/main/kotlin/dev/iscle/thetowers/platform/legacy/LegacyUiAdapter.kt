package dev.iscle.thetowers.platform.legacy

import dev.iscle.thetowers.platform.UiAdapter
import org.bukkit.entity.Player

/**
 * Titles, action bars and boss bars do not exist on 1.7.10.
 *
 * Rather than dropping the feedback, everything falls back to chat - which is
 * exactly what the original map's `/say` command blocks did. Progress updates
 * are throttled so a reset does not spam the chat log.
 */
class LegacyUiAdapter : UiAdapter {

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
