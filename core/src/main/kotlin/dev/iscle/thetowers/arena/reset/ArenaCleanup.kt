package dev.iscle.thetowers.arena.reset

import org.bukkit.World
import org.bukkit.entity.Boat
import org.bukkit.entity.Entity
import org.bukkit.entity.ExperienceOrb
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Item
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Minecart
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.TNTPrimed

object ArenaCleanup {
    fun clearEntities(world: World) {
        world.entities.filter { it.isLeftover() }.forEach { it.remove() }
    }

    private fun Entity.isLeftover(): Boolean = when (this) {
        is Player -> false
        is Item, is Projectile, is TNTPrimed, is ExperienceOrb, is FallingBlock,
        is Boat, is Minecart, is ItemFrame, is LivingEntity,
        -> true

        else -> false
    }
}
