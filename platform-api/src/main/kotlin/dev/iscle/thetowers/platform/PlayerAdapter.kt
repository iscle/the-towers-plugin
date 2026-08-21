package dev.iscle.thetowers.platform

import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent

/** Player state whose API moved between versions. */
interface PlayerAdapter {

    /** `Player.getMaxHealth()` was replaced by the attribute API in 1.9. */
    fun maxHealth(player: Player): Double

    /**
     * Puts the player into the closest thing this server has to spectator mode.
     *
     * 1.8 introduced `GameMode.SPECTATOR`. On 1.7.10 there is none, so the
     * legacy implementation reproduces what the original map did: adventure
     * mode, permanent invisibility, flight, and hidden from everyone else.
     */
    fun applySpectator(player: Player, others: Collection<Player>)

    /** Undoes [applySpectator]. */
    fun clearSpectator(player: Player, others: Collection<Player>)

    /** Whether this player is currently in a spectating state. */
    fun isSpectating(player: Player): Boolean

    /** Forces a respawn so a dead player can be teleported out of a world. */
    fun forceRespawn(player: Player)

    /**
     * Whether an interact event came from the main hand.
     *
     * Off-hands arrived in 1.9, so every event is a main-hand event before that
     * and this is always true on legacy.
     */
    fun isMainHand(event: PlayerInteractEvent): Boolean
}
