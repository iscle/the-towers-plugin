package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.arena.ArenaService
import org.bukkit.World
import org.bukkit.entity.Boat
import org.bukkit.entity.Entity
import org.bukkit.entity.ExperienceOrb
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Item
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Minecart
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.TNTPrimed

/** Removes match litter from the managed regions. */
object ArenaCleanup {

    fun clearEntities(world: World, arena: ArenaService): Int {
        val regions = listOf(arena.arenaRegion, arena.lobbyRegion, arena.observerDeck)
        var removed = 0
        for (entity in world.entities) {
            if (entity is Player) continue
            if (!entity.isLitter()) continue
            if (regions.none { it.contains(entity.location) }) continue
            entity.remove()
            removed++
        }
        return removed
    }

    /**
     * Checked against interfaces rather than [org.bukkit.entity.EntityType]
     * constants, which get split and renamed between Minecraft releases.
     */
    private fun Entity.isLitter(): Boolean = when (this) {
        // Armour stands are deliberately absent: the type does not exist
        // before 1.8, and the modern platform's listener handles them.
        is Item, is Projectile, is TNTPrimed, is ExperienceOrb, is FallingBlock,
        is Boat, is Minecart, is ItemFrame,
        -> true

        else -> false
    }
}
