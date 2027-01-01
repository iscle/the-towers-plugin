package dev.iscle.thetowers.util

import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.inventory.ItemStack

fun ConfigurationSection.setItems(items: Array<ItemStack?>) {
    set("size", items.size)
    items.forEachIndexed { index, item ->
        if (item != null && item.type != Material.AIR) set("slot.$index", item)
    }
}

fun ConfigurationSection.getItems(): Array<ItemStack?> =
    Array(getInt("size")) { index -> getItemStack("slot.$index") }
