package dev.iscle.thetowers.platform

import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent

interface PlayerAdapter {
    fun maxHealth(player: Player): Double

    /** Spectator mode, or invisibility and flight where it doesn't exist. */
    fun applySpectator(player: Player, others: Collection<Player>)

    fun clearSpectator(player: Player, others: Collection<Player>)

    fun isSpectating(player: Player): Boolean

    fun forceRespawn(player: Player)

    fun isMainHand(event: PlayerInteractEvent): Boolean
}
