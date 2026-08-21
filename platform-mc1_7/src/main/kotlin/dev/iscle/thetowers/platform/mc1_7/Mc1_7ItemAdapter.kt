package dev.iscle.thetowers.platform.mc1_7

import dev.iscle.thetowers.platform.ItemAdapter
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BookMeta
import org.bukkit.inventory.meta.LeatherArmorMeta

/** Item metadata on 1.7.10 - 1.10, where `setUnbreakable` lives on `ItemMeta.spigot()`. */
@Suppress("DEPRECATION")
class Mc1_7ItemAdapter : ItemAdapter {

    override fun makeUnbreakable(stack: ItemStack): ItemStack {
        val meta = stack.itemMeta ?: return stack
        meta.spigot().isUnbreakable = true
        stack.itemMeta = meta
        return stack
    }

    override fun dyedLeather(material: Material, color: Color, displayName: String): ItemStack {
        val stack = ItemStack(material)
        val meta = stack.itemMeta ?: return stack
        if (meta is LeatherArmorMeta) meta.setColor(color)
        meta.displayName = displayName
        stack.itemMeta = meta
        return stack
    }

    override fun addProjectileProtection(stack: ItemStack, level: Int): ItemStack {
        stack.addUnsafeEnchantment(Enchantment.PROTECTION_PROJECTILE, level)
        return stack
    }

    override fun writtenBook(title: String, author: String, pages: List<String>): ItemStack {
        val stack = ItemStack(Material.WRITTEN_BOOK)
        val meta = stack.itemMeta
        if (meta is BookMeta) {
            meta.title = title
            meta.author = author
            meta.pages = pages
            stack.itemMeta = meta
        }
        return stack
    }

    override fun addLore(stack: ItemStack, line: String): ItemStack {
        val meta = stack.itemMeta ?: return stack
        val lore = meta.lore?.toMutableList() ?: mutableListOf()
        lore.add(line)
        meta.lore = lore
        stack.itemMeta = meta
        return stack
    }

    override fun lore(stack: ItemStack?): List<String> =
        stack?.itemMeta?.lore ?: emptyList()
}
