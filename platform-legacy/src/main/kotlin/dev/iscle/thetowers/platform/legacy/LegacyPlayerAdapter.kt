package dev.iscle.thetowers.platform.legacy

import dev.iscle.thetowers.platform.PlayerAdapter
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

/**
 * Player state on 1.7.10.
 *
 * The interesting one is spectating: `GameMode.SPECTATOR` did not exist until
 * 1.8, so observers get exactly what the original map gave them - adventure
 * mode, permanent invisibility and flight - plus being hidden from everyone
 * else, which the command blocks could not do.
 */
@Suppress("DEPRECATION")
class LegacyPlayerAdapter : PlayerAdapter {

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
        // 1.7.10 has no spectator collision rules, so hide them outright.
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

    /** Off-hands arrived in 1.9, so every interaction is a main-hand one here. */
    override fun isMainHand(event: PlayerInteractEvent): Boolean = true
}
