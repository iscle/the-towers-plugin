package dev.iscle.thetowers

import dev.iscle.thetowers.config.Aliases
import org.bukkit.Material
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The alias table is what lets one `config.yml` work on both sides of the 1.13
 * flattening. These run against the 1.7.10 API on the test classpath, so a
 * modern name resolving here proves the legacy direction works.
 */
class AliasesTest {

    @Test
    fun `modern names resolve to their pre-flattening equivalents`() {
        assertEquals(Material.MOB_SPAWNER, Aliases.material("SPAWNER"))
        assertEquals(Material.PISTON_BASE, Aliases.material("PISTON"))
        assertEquals(Material.PISTON_STICKY_BASE, Aliases.material("STICKY_PISTON"))
        assertEquals(Material.DIODE_BLOCK_OFF, Aliases.material("REPEATER"))
        assertEquals(Material.EXP_BOTTLE, Aliases.material("EXPERIENCE_BOTTLE"))
        assertEquals(Material.WEB, Aliases.material("COBWEB"))
    }

    @Test
    fun `names that are already correct still resolve`() {
        assertEquals(Material.TNT, Aliases.material("TNT"))
        assertEquals(Material.BAKED_POTATO, Aliases.material("BAKED_POTATO"))
        assertEquals(Material.LEATHER_HELMET, Aliases.material("LEATHER_HELMET"))
        assertEquals(Material.WRITTEN_BOOK, Aliases.material("WRITTEN_BOOK"))
    }

    @Test
    fun `lookup is case and whitespace insensitive`() {
        assertNotNull(Aliases.material("  tnt  "))
        assertEquals(Aliases.material("TNT"), Aliases.material("tnt"))
    }

    @Test
    fun `unknown names return null rather than throwing`() {
        assertNull(Aliases.material("DEFINITELY_NOT_A_BLOCK"))
    }

    @Test
    fun `blocks that only exist on one side are marked optional`() {
        // These appear in the shipped config; on 1.7.10 they cannot resolve,
        // and the loader must stay quiet about it rather than warn on boot.
        for (name in listOf("BARRIER", "STRUCTURE_BLOCK", "OBSERVER", "CHAIN_COMMAND_BLOCK")) {
            assertTrue(Aliases.isOptional(name), "$name should be optional")
        }
        assertTrue(!Aliases.isOptional("TNT"))
    }
}
