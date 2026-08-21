package dev.iscle.thetowers.platform

import org.bukkit.entity.Player

/**
 * Titles, action bars and boss bars.
 *
 * None of these exist on 1.7.10. Rather than silently dropping the feedback,
 * the legacy implementation falls back to chat, which is what the original
 * map used anyway.
 */
interface UiAdapter {

    fun title(player: Player, title: String, subtitle: String, fadeIn: Int, stay: Int, fadeOut: Int)

    fun actionBar(player: Player, text: String)

    /** Shows or updates the shared progress bar. [progress] is 0.0 to 1.0. */
    fun showProgress(players: Collection<Player>, text: String, progress: Double, style: ProgressStyle)

    fun hideProgress()

    /** Called on plugin disable. */
    fun dispose()

    enum class ProgressStyle { NEUTRAL, WARNING, DANGER }
}
