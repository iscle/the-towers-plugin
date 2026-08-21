package dev.iscle.thetowers.model

import org.bukkit.ChatColor
import org.bukkit.Color

/** One of the two playable teams. */
enum class GameTeam(
    val id: String,
    val displayName: String,
    val chatColor: ChatColor,
    val armorColor: Color,
) {
    // Colours taken from the map itself: the scoreboard teams used dark red
    // and dark blue, and the armour in the respawn-room chests is dyed pure
    // red (0xFF0000) and pure blue (0x0000FF).
    RED("Red", "Red", ChatColor.DARK_RED, Color.fromRGB(0xFF0000)),
    BLUE("Blue", "Blue", ChatColor.DARK_BLUE, Color.fromRGB(0x0000FF));

    val opposite: GameTeam get() = if (this == RED) BLUE else RED

    /** Coloured, bold name used in every broadcast. */
    val coloredName: String get() = "$chatColor${ChatColor.BOLD}$displayName${ChatColor.RESET}"

    companion object {
        fun byId(id: String): GameTeam? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}
