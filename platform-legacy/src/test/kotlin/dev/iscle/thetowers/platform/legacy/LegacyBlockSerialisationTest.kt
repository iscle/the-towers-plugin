package dev.iscle.thetowers.platform.legacy

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The serialised form goes into the crash-recovery journal, so a round trip
 * has to be exact - a mangled entry silently restores the wrong block.
 */
class LegacyBlockSerialisationTest {

    private val adapter = LegacyBlockAdapter()

    @Test
    fun `round trips an id and data pair`() {
        for (id in listOf(0, 1, 35, 155, 4095)) {
            for (data in listOf<Byte>(0, 1, 7, 15)) {
                val snapshot = adapter.deserialize("$id:$data")
                    ?: error("failed to parse $id:$data")
                assertEquals("$id:$data", adapter.serialize(snapshot))
            }
        }
    }

    @Test
    fun `rejects malformed entries instead of guessing`() {
        assertNull(adapter.deserialize("minecraft:stone[facing=north]"))
        assertNull(adapter.deserialize("35"))
        assertNull(adapter.deserialize(""))
        assertNull(adapter.deserialize("a:b"))
    }

    @Test
    fun `a plain deserialised snapshot carries no tile entity`() {
        val snapshot = adapter.deserialize("1:0") ?: error("parse failed")
        assertEquals(false, snapshot.hasTileEntity)
    }
}
