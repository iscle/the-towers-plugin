package dev.iscle.thetowers

import dev.iscle.thetowers.arena.reset.RegionKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Region-file maths decides which `.mca` files a world swap copies back. Get
 * the negative case wrong and half the map silently stops being restored.
 */
class RegionKeyTest {

    @Test
    fun `maps positive block coordinates to their region file`() {
        assertEquals(RegionKey(0, 0), RegionKey.ofBlock(0, 0))
        assertEquals(RegionKey(0, 0), RegionKey.ofBlock(511, 511))
        assertEquals(RegionKey(1, 1), RegionKey.ofBlock(512, 512))
    }

    @Test
    fun `maps negative block coordinates to their region file`() {
        assertEquals(RegionKey(-1, -1), RegionKey.ofBlock(-1, -1))
        assertEquals(RegionKey(-1, -1), RegionKey.ofBlock(-512, -512))
        assertEquals(RegionKey(-2, -2), RegionKey.ofBlock(-513, -513))
    }

    @Test
    fun `maps the towers to the region files that hold them`() {
        // Both towers sit at z 1152, x +-84: region r.-1.2 and r.0.2.
        assertEquals(RegionKey(-1, 2), RegionKey.ofBlock(-84, 1152))
        assertEquals(RegionKey(0, 2), RegionKey.ofBlock(84, 1152))
        // The lobby at z 1024 is one region file further north.
        assertEquals(RegionKey(-1, 2), RegionKey.ofBlock(-8, 1024))
        assertEquals(RegionKey(0, 2), RegionKey.ofBlock(8, 1024))
    }

    @Test
    fun `parses and renders region file names`() {
        assertEquals(RegionKey(-1, 2), RegionKey.parse("r.-1.2.mca"))
        assertEquals("r.-1.2.mca", RegionKey(-1, 2).fileName)
        assertEquals(RegionKey(0, 0), RegionKey.parse("r.0.0.mca"))
        assertNull(RegionKey.parse("level.dat"))
        assertNull(RegionKey.parse("r.0.0.mcr"))
    }
}
