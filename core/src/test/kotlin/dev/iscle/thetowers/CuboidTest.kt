package dev.iscle.thetowers

import dev.iscle.thetowers.model.Cuboid
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CuboidTest {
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
    fun `rejects inverted corners instead of silently swapping them`() {
        assertFailsWith<IllegalArgumentException> { Cuboid(5, 0, 0, 1, 0, 0) }
        assertFailsWith<IllegalArgumentException> { Cuboid(0, 5, 0, 0, 1, 0) }
        assertFailsWith<IllegalArgumentException> { Cuboid(0, 0, 5, 0, 0, 1) }
    }
}
