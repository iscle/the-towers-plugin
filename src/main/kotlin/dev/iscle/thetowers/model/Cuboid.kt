package dev.iscle.thetowers.model

import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.util.BoundingBox

/**
 * An axis-aligned, world-agnostic block region.
 *
 * Instances are immutable and cheap to test against, which matters because the
 * movement listener queries several of them for every player movement tick.
 */
data class Cuboid(
    val minX: Int,
    val minY: Int,
    val minZ: Int,
    val maxX: Int,
    val maxY: Int,
    val maxZ: Int,
) {
    init {
        require(minX <= maxX && minY <= maxY && minZ <= maxZ) { "Cuboid corners are not normalised" }
    }

    val sizeX: Int get() = maxX - minX + 1
    val sizeY: Int get() = maxY - minY + 1
    val sizeZ: Int get() = maxZ - minZ + 1

    /** Number of blocks in this region. */
    val volume: Long get() = sizeX.toLong() * sizeY.toLong() * sizeZ.toLong()

    fun contains(x: Int, y: Int, z: Int): Boolean =
        x in minX..maxX && y in minY..maxY && z in minZ..maxZ

    operator fun contains(location: Location): Boolean =
        contains(location.blockX, location.blockY, location.blockZ)

    operator fun contains(block: Block): Boolean = contains(block.x, block.y, block.z)

    operator fun contains(entity: Entity): Boolean = contains(entity.location)

    fun expand(amount: Int): Cuboid = Cuboid(
        minX - amount, minY - amount, minZ - amount,
        maxX + amount, maxY + amount, maxZ + amount,
    )

    fun toBoundingBox(): BoundingBox =
        BoundingBox(
            minX.toDouble(), minY.toDouble(), minZ.toDouble(),
            (maxX + 1).toDouble(), (maxY + 1).toDouble(), (maxZ + 1).toDouble(),
        )

    /** Chunk coordinates (packed as `x shl 32 or z`) that this region overlaps. */
    fun chunkKeys(): LongArray {
        val cx0 = minX shr 4
        val cx1 = maxX shr 4
        val cz0 = minZ shr 4
        val cz1 = maxZ shr 4
        val out = LongArray((cx1 - cx0 + 1) * (cz1 - cz0 + 1))
        var i = 0
        for (cx in cx0..cx1) {
            for (cz in cz0..cz1) {
                out[i++] = (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)
            }
        }
        return out
    }

    /** Clamps this region to the buildable height range of [world]. */
    fun clampToWorld(world: World): Cuboid = Cuboid(
        minX, minY.coerceAtLeast(world.minHeight), minZ,
        maxX, maxY.coerceAtMost(world.maxHeight - 1), maxZ,
    )

    inline fun forEachPosition(action: (x: Int, y: Int, z: Int) -> Unit) {
        for (y in minY..maxY) {
            for (x in minX..maxX) {
                for (z in minZ..maxZ) {
                    action(x, y, z)
                }
            }
        }
    }

    override fun toString(): String = "($minX,$minY,$minZ)-($maxX,$maxY,$maxZ)"

    companion object {
        fun of(a: Location, b: Location): Cuboid = Cuboid(
            minOf(a.blockX, b.blockX), minOf(a.blockY, b.blockY), minOf(a.blockZ, b.blockZ),
            maxOf(a.blockX, b.blockX), maxOf(a.blockY, b.blockY), maxOf(a.blockZ, b.blockZ),
        )
    }
}
