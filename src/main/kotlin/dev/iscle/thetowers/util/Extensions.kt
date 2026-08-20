package dev.iscle.thetowers.util

import org.bukkit.GameMode
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect

/** Wipes every trace of the previous game phase from a player. */
fun Player.fullReset(gameMode: GameMode) {
    activePotionEffects.toList().forEach { removePotionEffect(it.type) }
    inventory.clear()
    inventory.setArmorContents(arrayOfNulls(4))
    inventory.setItemInOffHand(null)
    this.gameMode = gameMode
    val maxHealth = getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
    health = maxHealth
    foodLevel = 20
    saturation = 20f
    exhaustion = 0f
    fireTicks = 0
    freezeTicks = 0
    fallDistance = 0f
    level = 0
    exp = 0f
    totalExperience = 0
    isGliding = false
    allowFlight = gameMode == GameMode.CREATIVE || gameMode == GameMode.SPECTATOR
    isFlying = allowFlight && gameMode == GameMode.SPECTATOR
    velocity = velocity.zero()
}

fun Player.applyEffects(effects: Iterable<PotionEffect>) {
    effects.forEach { addPotionEffect(it) }
}

fun Player.giveOrDrop(item: ItemStack) {
    val leftovers = inventory.addItem(item)
    leftovers.values.forEach { world.dropItemNaturally(location, it) }
}
