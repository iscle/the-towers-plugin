package dev.iscle.thetowers.model

import org.bukkit.Color
import org.bukkit.ChatColor
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration

/** One of the two playable teams. */
enum class GameTeam(
    val id: String,
    val displayName: String,
    val textColor: NamedTextColor,
    val chatColor: ChatColor,
    val armorColor: Color,
) {
    RED("Red", "Red", NamedTextColor.DARK_RED, ChatColor.DARK_RED, Color.fromRGB(0xB02E26)),
    BLUE("Blue", "Blue", NamedTextColor.BLUE, ChatColor.BLUE, Color.fromRGB(0x3C44AA));

    val opposite: GameTeam get() = if (this == RED) BLUE else RED

    /** Coloured, bold display component used in every broadcast. */
    val component: Component
        get() = Component.text(displayName, textColor).decoration(TextDecoration.BOLD, true)

    companion object {
        fun byId(id: String): GameTeam? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}
