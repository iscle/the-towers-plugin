package dev.iscle.thetowers.platform.mc1_7

import dev.iscle.thetowers.platform.PlayerAdapter
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

@Suppress("DEPRECATION")
class Mc1_7PlayerAdapter : PlayerAdapter {
    private val spectating = HashSet<java.util.UUID>()

    override fun maxHealth(player: Player): Double = player.maxHealth

    override fun applySpectator(player: Player, others: Collection<Player>) {
        spectating.add(player.uniqueId)
        player.gameMode = GameMode.ADVENTURE
        player.allowFlight = true
        player.isFlying = true
        player.addPotionEffect(
            PotionEffect(PotionEffectType.INVISIBILITY, Int.MAX_VALUE, 0, false),
        )
        others.forEach { it.hidePlayer(player) }
        player.spigot().setCollidesWithEntities(false)
    }

    override fun clearSpectator(player: Player, others: Collection<Player>) {
        spectating.remove(player.uniqueId)
        player.removePotionEffect(PotionEffectType.INVISIBILITY)
        player.allowFlight = false
        player.isFlying = false
        player.gameMode = GameMode.ADVENTURE
        others.forEach { it.showPlayer(player) }
        player.spigot().setCollidesWithEntities(true)
    }

    override fun isSpectating(player: Player): Boolean = player.uniqueId in spectating

    override fun forceRespawn(player: Player) {
        if (player.isDead) player.spigot().respawn()
    }

    // There is no off-hand before 1.9.
    override fun isMainHand(event: PlayerInteractEvent): Boolean = true
}
