package dev.iscle.thetowers.platform.mc1_13

import dev.iscle.thetowers.platform.PlayerAdapter
import org.bukkit.GameMode
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot

/** Player state on 1.13+, where real spectator mode and the attribute API exist. */
class Mc1_13PlayerAdapter : PlayerAdapter {

    override fun maxHealth(player: Player): Double =
        player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0

    override fun applySpectator(player: Player, others: Collection<Player>) {
        player.gameMode = GameMode.SPECTATOR
    }

    override fun clearSpectator(player: Player, others: Collection<Player>) {
        player.gameMode = GameMode.ADVENTURE
        player.allowFlight = false
        player.isFlying = false
    }

    override fun isSpectating(player: Player): Boolean = player.gameMode == GameMode.SPECTATOR

    @Suppress("DEPRECATION")
    override fun forceRespawn(player: Player) {
        if (player.isDead) player.spigot().respawn()
    }

    override fun isMainHand(event: PlayerInteractEvent): Boolean = event.hand == EquipmentSlot.HAND
}
