package dev.iscle.thetowers

import dev.iscle.thetowers.model.Cuboid
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CuboidTest {

    /** Blue's scorebox, as configured: the 3x3 slab platform on the tower. */
    private val blueScorebox = Cuboid(-85, 200, 1151, -83, 203, 1153)

    @Test
    fun `contains the whole scorebox platform`() {
        for (x in -85..-83) {
            for (z in 1151..1153) {
                assertTrue(blueScorebox.contains(x, 200, z), "($x,200,$z) should be inside")
            }
        }
    }

    @Test
    fun `excludes the quartz wall ring around the scorebox`() {
        assertFalse(blueScorebox.contains(-86, 201, 1152), "west wall")
        assertFalse(blueScorebox.contains(-82, 201, 1152), "east wall")
        assertFalse(blueScorebox.contains(-84, 201, 1150), "north wall")
        assertFalse(blueScorebox.contains(-84, 201, 1154), "south wall")
        assertFalse(blueScorebox.contains(-84, 199, 1152), "bedrock floor")
        assertFalse(blueScorebox.contains(-84, 204, 1152), "above the box")
    }

    @Test
    fun `reports the correct volume`() {
        assertEquals(3L * 4L * 3L, blueScorebox.volume)
    }

    @Test
    fun `rejects inverted corners instead of silently swapping them`() {
        // ConfigLoader normalises before constructing; anything that reaches
        // the constructor un-normalised is a bug worth failing loudly on.
        assertFailsWith<IllegalArgumentException> { Cuboid(5, 0, 0, 1, 0, 0) }
        assertFailsWith<IllegalArgumentException> { Cuboid(0, 5, 0, 0, 1, 0) }
        assertFailsWith<IllegalArgumentException> { Cuboid(0, 0, 5, 0, 0, 1) }
    }

    @Test
    fun `chunk keys cover every overlapped chunk`() {
        // The arena spans x -92..92 and z 1128..1176 by default.
        val arena = Cuboid(-92, 178, 1128, 92, 216, 1176)
        val keys = arena.chunkKeys().toSet()
        val expected = ((-92 shr 4)..(92 shr 4)).flatMap { cx ->
            ((1128 shr 4)..(1176 shr 4)).map { cz ->
                (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)
            }
        }.toSet()
        assertEquals(expected, keys)
    }
}
