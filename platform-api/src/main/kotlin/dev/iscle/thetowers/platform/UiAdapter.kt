package dev.iscle.thetowers.platform

import org.bukkit.entity.Player

/** Titles and progress bars, or chat messages where they don't exist. */
interface UiAdapter {
    fun title(player: Player, title: String, subtitle: String, fadeIn: Int, stay: Int, fadeOut: Int)

    fun actionBar(player: Player, text: String)

    fun showProgress(players: Collection<Player>, text: String, progress: Double, style: ProgressStyle)

    fun hideProgress()

    fun dispose()

    enum class ProgressStyle { NEUTRAL, WARNING, DANGER }
}
