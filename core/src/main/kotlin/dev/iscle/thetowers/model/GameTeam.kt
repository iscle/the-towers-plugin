package dev.iscle.thetowers.model

import org.bukkit.ChatColor
import org.bukkit.Color

enum class GameTeam(
    val id: String,
    val displayName: String,
    val chatColor: ChatColor,
    val armorColor: Color,
) {
    // Colours taken from the map's scoreboard teams and dyed armour.
    RED("Red", "Red", ChatColor.DARK_RED, Color.fromRGB(0xFF0000)),
    BLUE("Blue", "Blue", ChatColor.DARK_BLUE, Color.fromRGB(0x0000FF));

    val opposite: GameTeam get() = if (this == RED) BLUE else RED

    val coloredName: String get() = "$chatColor${ChatColor.BOLD}$displayName${ChatColor.RESET}"

    companion object {
        fun byId(id: String): GameTeam? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}
