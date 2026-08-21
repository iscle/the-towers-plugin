package dev.iscle.thetowers

import dev.iscle.thetowers.util.Positions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * The block journal keys every entry by a packed `Long`. A collision or a
 * sign-extension bug there would silently restore the wrong block, so the
 * round-trip is worth pinning down.
 */
class PositionsTest {

    @Test
    fun `round trips the coordinates used by the map`() {
        val samples = listOf(
            Triple(0, 0, 0),
            Triple(-84, 192, 1152),
            Triple(84, 201, 1152),
            Triple(-87, 183, 1135),
            Triple(87, 209, 1169),
            Triple(0, 64, 1024),
        )
        for ((x, y, z) in samples) {
            val packed = Positions.pack(x, y, z)
            assertEquals(x, Positions.unpackX(packed), "x for ($x,$y,$z)")
            assertEquals(y, Positions.unpackY(packed), "y for ($x,$y,$z)")
            assertEquals(z, Positions.unpackZ(packed), "z for ($x,$y,$z)")
        }
    }

    @Test
    fun `round trips the full vanilla build height`() {
        for (y in -64..319) {
            val packed = Positions.pack(-1, y, -1)
            assertEquals(y, Positions.unpackY(packed))
            assertEquals(-1, Positions.unpackX(packed))
            assertEquals(-1, Positions.unpackZ(packed))
        }
    }

    @Test
    fun `round trips coordinates far from the origin in every quadrant`() {
        val far = listOf(-29_999_984, -1_000_000, -1, 0, 1, 1_000_000, 29_999_984)
        for (x in far) {
            for (z in far) {
                val packed = Positions.pack(x, 70, z)
                assertEquals(x, Positions.unpackX(packed), "x=$x z=$z")
                assertEquals(z, Positions.unpackZ(packed), "x=$x z=$z")
                assertEquals(70, Positions.unpackY(packed), "x=$x z=$z")
            }
        }
    }

    @Test
    fun `distinct positions pack to distinct keys`() {
        val seen = HashSet<Long>()
        for (x in -3..3) {
            for (y in -2..2) {
                for (z in -3..3) {
                    val packed = Positions.pack(x, y, z)
                    assert(seen.add(packed)) { "collision at ($x,$y,$z)" }
                }
            }
        }
    }

    @Test
    fun `neighbouring axes do not alias`() {
        assertNotEquals(Positions.pack(1, 0, 0), Positions.pack(0, 1, 0))
        assertNotEquals(Positions.pack(0, 0, 1), Positions.pack(0, 1, 0))
        assertNotEquals(Positions.pack(-1, 0, 0), Positions.pack(0, 0, -1))
    }
}
