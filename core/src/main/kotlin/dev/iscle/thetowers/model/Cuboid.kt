package dev.iscle.thetowers.model

import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block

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

    val centerX: Double get() = (minX + maxX) / 2.0

    fun contains(x: Int, y: Int, z: Int): Boolean =
        x in minX..maxX && y in minY..maxY && z in minZ..maxZ

    operator fun contains(location: Location): Boolean =
        contains(location.blockX, location.blockY, location.blockZ)

    operator fun contains(block: Block): Boolean = contains(block.x, block.y, block.z)

    fun clampToWorld(world: World): Cuboid = Cuboid(
        minX, minY.coerceAtLeast(0), minZ,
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
}
