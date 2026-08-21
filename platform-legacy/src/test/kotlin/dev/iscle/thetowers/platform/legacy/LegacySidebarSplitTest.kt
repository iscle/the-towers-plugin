package dev.iscle.thetowers.platform.legacy

import org.bukkit.ChatColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Before 1.13 a sidebar row is a fake player name capped at 16 characters, so
 * longer lines are split across the row's team prefix and suffix. Both halves
 * must stay within the cap and no colour code may be cut in half.
 */
class LegacySidebarSplitTest {

    @Test
    fun `short lines are left alone`() {
        val (prefix, suffix) = splitSidebarLine("§7Points §f12")
        assertEquals("§7Points §f12", prefix)
        assertEquals("", suffix)
    }

    @Test
    fun `long lines are split and both halves fit the cap`() {
        val (prefix, suffix) = splitSidebarLine("§7A rather long sidebar line indeed")
        assertTrue(prefix.length <= 16, "prefix was ${prefix.length}")
        assertTrue(suffix.length <= 16, "suffix was ${suffix.length}")
        assertTrue(prefix.isNotEmpty() && suffix.isNotEmpty())
    }

    @Test
    fun `a colour code is never cut in half`() {
        // The section sign lands exactly on the boundary here.
        val text = "0123456789ABCDE" + ChatColor.COLOR_CHAR + "cmore text"
        val (prefix, _) = splitSidebarLine(text)
        assertTrue(!prefix.endsWith(ChatColor.COLOR_CHAR), "prefix ended on a bare section sign")
    }

    @Test
    fun `formatting carries into the suffix`() {
        val (prefix, suffix) = splitSidebarLine("§cA long red line that wraps over")
        assertEquals("§c", ChatColor.getLastColors(prefix))
        assertTrue(suffix.startsWith("§c"), "suffix lost the colour: '$suffix'")
    }

    @Test
    fun `respects a custom cap`() {
        val (prefix, suffix) = splitSidebarLine("abcdefghij", max = 4)
        assertEquals("abcd", prefix)
        assertTrue(suffix.length <= 4)
    }
}
