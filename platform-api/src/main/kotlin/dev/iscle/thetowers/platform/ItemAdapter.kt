package dev.iscle.thetowers.platform

import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

interface ItemAdapter {
    fun makeUnbreakable(stack: ItemStack): ItemStack

    fun dyedLeather(material: Material, color: Color, displayName: String): ItemStack

    fun addProjectileProtection(stack: ItemStack, level: Int): ItemStack

    fun writtenBook(title: String, author: String, pages: List<String>): ItemStack

    fun addLore(stack: ItemStack, line: String): ItemStack

    fun lore(stack: ItemStack?): List<String>
}
