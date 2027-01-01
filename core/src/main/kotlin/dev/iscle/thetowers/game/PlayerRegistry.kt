package dev.iscle.thetowers.game

import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.model.TowersPlayer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.UUID

/** Sessions and team rosters of the online players. */
class PlayerRegistry {
    private val sessions = HashMap<UUID, TowersPlayer>()
    private val rosters = GameTeam.entries.associateWith { ArrayList<TowersPlayer>(8) }
    private val observers = ArrayList<TowersPlayer>(4)

    /** Players who disconnected during a match. */
    private val retained = HashMap<UUID, TowersPlayer>()

    val all: Collection<TowersPlayer> get() = sessions.values

    /** Everyone in the game, including the lobby and the observers. */
    val players: List<Player> get() = sessions.values.mapNotNull(::bukkit)

    /** Everyone who played in the current match, including those who disconnected. */
    val participants: List<TowersPlayer> get() = rosters.values.flatten() + retained.values

    fun register(player: Player): TowersPlayer =
        sessions.getOrPut(player.uniqueId) { TowersPlayer(player.uniqueId, player.name) }
            .also { it.name = player.name }

    fun unregister(player: Player, retain: Boolean = false): TowersPlayer? {
        val session = sessions.remove(player.uniqueId) ?: return null
        rosters.values.forEach { it.remove(session) }
        observers.remove(session)
        if (retain && session.team != null) retained[session.uuid] = session
        return session
    }

    /** Gives a player who disconnected during a match their session back. */
    fun reclaim(player: Player): TowersPlayer? {
        val session = retained.remove(player.uniqueId) ?: return null
        session.name = player.name
        sessions[session.uuid] = session
        session.team?.let { rosters.getValue(it).add(session) }
        return session
    }

    fun clearRetained() = retained.clear()

    fun find(player: Player): TowersPlayer? = sessions[player.uniqueId]
    fun find(uuid: UUID): TowersPlayer? = sessions[uuid]

    fun bukkit(session: TowersPlayer): Player? = Bukkit.getPlayer(session.uuid)

    fun roster(team: GameTeam): List<TowersPlayer> = rosters.getValue(team)

    fun observerList(): List<TowersPlayer> = observers

    fun size(team: GameTeam): Int = rosters.getValue(team).size

    fun setTeam(session: TowersPlayer, team: GameTeam?) {
        rosters.values.forEach { it.remove(session) }
        observers.remove(session)
        session.team = team
        session.observer = false
        if (team != null) rosters.getValue(team).add(session)
    }

    fun setObserver(session: TowersPlayer) {
        rosters.values.forEach { it.remove(session) }
        session.team = null
        session.observer = true
        if (session !in observers) observers.add(session)
    }

    fun onlinePlayers(team: GameTeam): List<Player> =
        rosters.getValue(team).mapNotNull { Bukkit.getPlayer(it.uuid) }

    fun onlineParticipants(): List<Player> =
        GameTeam.entries.flatMap { onlinePlayers(it) }

    fun smallestTeam(): GameTeam =
        if (size(GameTeam.BLUE) < size(GameTeam.RED)) GameTeam.BLUE else GameTeam.RED
}
