package dev.iscle.thetowers.platform

import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

/** Item construction whose metadata API changed across versions. */
interface ItemAdapter {

    /** `ItemMeta.setUnbreakable` moved out of the Spigot sub-interface in 1.11. */
    fun makeUnbreakable(stack: ItemStack): ItemStack

    /** Dyed leather armour in the given colour, unbreakable, with a display name. */
    fun dyedLeather(material: Material, color: Color, displayName: String): ItemStack

    /** A written book. `BookMeta.setPages` changed signature over time. */
    fun writtenBook(title: String, author: String, pages: List<String>): ItemStack

    /** Adds a lore line, creating the lore list if needed. */
    fun addLore(stack: ItemStack, line: String): ItemStack

    /** Every lore line on the stack, or an empty list. */
    fun lore(stack: ItemStack?): List<String>
}
