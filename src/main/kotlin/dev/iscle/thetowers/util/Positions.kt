package dev.iscle.thetowers.util

import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block

/**
 * Packs a block position into a single `Long` so the block journal can use a
 * primitive-keyed map instead of allocating a `Location` per changed block.
 *
 * Layout: `[26 bits x][12 bits y][26 bits z]`, which covers the whole vanilla
 * world height and +/-33.5M blocks horizontally.
 */
object Positions {
    private const val X_BITS = 26
    private const val Z_BITS = 26
    private const val Y_BITS = 64 - X_BITS - Z_BITS // 12
    private const val Y_MASK = (1L shl Y_BITS) - 1
    private const val XZ_MASK = (1L shl X_BITS) - 1
    private const val Y_SHIFT = 0
    private const val Z_SHIFT = Y_BITS
    private const val X_SHIFT = Y_BITS + Z_BITS

    /** Offset applied to Y so negative build heights survive the packing. */
    private const val Y_OFFSET = 2048

    fun pack(x: Int, y: Int, z: Int): Long =
        ((x.toLong() and XZ_MASK) shl X_SHIFT) or
            ((z.toLong() and XZ_MASK) shl Z_SHIFT) or
            (((y + Y_OFFSET).toLong() and Y_MASK) shl Y_SHIFT)

    fun pack(block: Block): Long = pack(block.x, block.y, block.z)

    fun unpackX(packed: Long): Int = signExtend((packed shr X_SHIFT) and XZ_MASK, X_BITS)
    fun unpackZ(packed: Long): Int = signExtend((packed shr Z_SHIFT) and XZ_MASK, Z_BITS)
    fun unpackY(packed: Long): Int = ((packed shr Y_SHIFT) and Y_MASK).toInt() - Y_OFFSET

    fun toLocation(world: World, packed: Long): Location =
        Location(world, unpackX(packed).toDouble(), unpackY(packed).toDouble(), unpackZ(packed).toDouble())

    private fun signExtend(value: Long, bits: Int): Int {
        val shift = 64 - bits
        return ((value shl shift) shr shift).toInt()
    }
}
