package dev.iscle.thetowers.util

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BookMeta
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.inventory.meta.LeatherArmorMeta

/**
 * Item factory helpers; keeps `ItemMeta` juggling out of the game services.
 *
 * Display names go through the legacy section serialiser rather than Paper's
 * `displayName(Component)` so the plugin stays loadable on plain Spigot.
 */
object Items {

    private val legacy = LegacyComponentSerializer.legacySection()

    /** Applies [block] to the stack's meta and writes it back. */
    inline fun ItemStack.withMeta(block: (ItemMeta) -> Unit): ItemStack {
        val meta = itemMeta ?: return this
        block(meta)
        itemMeta = meta
        return this
    }

    fun name(component: Component): String =
        legacy.serialize(component.decoration(TextDecoration.ITALIC, false))

    fun of(material: Material, amount: Int = 1, displayName: Component? = null): ItemStack =
        ItemStack(material, amount).withMeta { meta ->
            if (displayName != null) meta.setDisplayName(name(displayName))
        }

    fun dyedLeather(
        material: Material,
        color: Color,
        displayName: Component?,
        unbreakable: Boolean = true,
    ): ItemStack = ItemStack(material).withMeta { meta ->
        if (meta is LeatherArmorMeta) meta.setColor(color)
        if (displayName != null) meta.setDisplayName(name(displayName))
        meta.isUnbreakable = unbreakable
    }

    fun book(title: String, author: String, pages: List<String>): ItemStack =
        ItemStack(Material.WRITTEN_BOOK).withMeta { meta ->
            if (meta is BookMeta) {
                meta.title = title
                meta.author = author
                @Suppress("DEPRECATION")
                meta.pages = pages
            }
        }
}
