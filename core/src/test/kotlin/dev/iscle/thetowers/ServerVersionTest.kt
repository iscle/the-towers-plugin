package dev.iscle.thetowers

import dev.iscle.thetowers.util.minecraftRelease
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerVersionTest {
    @Test
    fun `reads the release from 1_x versions`() {
        assertEquals(7, minecraftRelease("1.7.10-R0.1-SNAPSHOT"))
        assertEquals(21, minecraftRelease("1.21.11-R0.1-SNAPSHOT"))
    }

    @Test
    fun `reads the release from year-based versions`() {
        assertEquals(26, minecraftRelease("26.1.2.build.74-stable"))
        assertEquals(26, minecraftRelease("26.4-R0.1-SNAPSHOT"))
    }

    @Test
    fun `rejects anything else`() {
        assertNull(minecraftRelease("unknown"))
    }
}
