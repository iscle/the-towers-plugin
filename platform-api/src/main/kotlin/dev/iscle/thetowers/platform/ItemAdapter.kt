package dev.iscle.thetowers.platform

import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

/** Item construction whose metadata API changed across versions. */
interface ItemAdapter {

    /** `ItemMeta.setUnbreakable` moved out of the Spigot sub-interface in 1.11. */
    fun makeUnbreakable(stack: ItemStack): ItemStack

    /**
     * Dyed leather armour with a display name.
     *
     * Deliberately breakable: the armour in the map's respawn-room chests is
     * ordinary leather, so it wears down over a long fight.
     */
    fun dyedLeather(material: Material, color: Color, displayName: String): ItemStack

    /**
     * Adds Projectile Protection at [level].
     *
     * The enchantment enum was renamed in 1.13 and turned into a registry in
     * 1.20.5, so resolving it is left to the platform.
     */
    fun addProjectileProtection(stack: ItemStack, level: Int): ItemStack

    /** A written book. `BookMeta.setPages` changed signature over time. */
    fun writtenBook(title: String, author: String, pages: List<String>): ItemStack

    /** Adds a lore line, creating the lore list if needed. */
    fun addLore(stack: ItemStack, line: String): ItemStack

    /** Every lore line on the stack, or an empty list. */
    fun lore(stack: ItemStack?): List<String>
}
