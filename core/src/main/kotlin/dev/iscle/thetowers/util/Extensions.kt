package dev.iscle.thetowers.util

import dev.iscle.thetowers.platform.PlayerAdapter
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect

/**
 * Wipes every trace of the previous game phase from a player.
 *
 * Only touches API that exists all the way back to 1.7.10; anything newer
 * (the attribute system, off-hands, freezing) goes through [PlayerAdapter].
 */
fun Player.fullReset(gameMode: GameMode, players: PlayerAdapter) {
    activePotionEffects.toList().forEach { removePotionEffect(it.type) }
    inventory.clear()
    inventory.setArmorContents(arrayOfNulls(4))
    this.gameMode = gameMode
    health = players.maxHealth(this)
    foodLevel = 20
    saturation = 20f
    exhaustion = 0f
    fireTicks = 0
    fallDistance = 0f
    level = 0
    exp = 0f
    totalExperience = 0
    allowFlight = gameMode == GameMode.CREATIVE
    isFlying = false
    velocity = velocity.zero()
}

fun Player.applyEffects(effects: Iterable<PotionEffect>) {
    effects.forEach { addPotionEffect(it) }
}

fun Player.giveOrDrop(item: ItemStack) {
    val leftovers = inventory.addItem(item)
    leftovers.values.forEach { world.dropItemNaturally(location, it) }
}
