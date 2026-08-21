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
    RED("Red", "Red", ChatColor.DARK_RED, Color.fromRGB(0xB02E26)),
    BLUE("Blue", "Blue", ChatColor.BLUE, Color.fromRGB(0x3C44AA));

    val opposite: GameTeam get() = if (this == RED) BLUE else RED

    /** Coloured, bold name used in every broadcast. */
    val coloredName: String get() = "$chatColor${ChatColor.BOLD}$displayName${ChatColor.RESET}"

    companion object {
        fun byId(id: String): GameTeam? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}
