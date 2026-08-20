package dev.iscle.thetowers.game

import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.model.TowersPlayer
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.UUID

/**
 * Tracks the [TowersPlayer] session of every online player.
 *
 * Team rosters are kept as separate lists so "who is on Red" never costs a
 * full scan of the online players.
 */
@SingleIn(AppScope::class)
@Inject
class PlayerRegistry {

    private val sessions = HashMap<UUID, TowersPlayer>()
    private val rosters = GameTeam.entries.associateWith { ArrayList<TowersPlayer>(8) }
    private val observers = ArrayList<TowersPlayer>(4)

    val all: Collection<TowersPlayer> get() = sessions.values

    fun register(player: Player): TowersPlayer =
        sessions.getOrPut(player.uniqueId) { TowersPlayer(player.uniqueId, player.name) }
            .also { it.name = player.name }

    fun unregister(player: Player): TowersPlayer? {
        val session = sessions.remove(player.uniqueId) ?: return null
        rosters.values.forEach { it.remove(session) }
        observers.remove(session)
        return session
    }

    fun find(player: Player): TowersPlayer? = sessions[player.uniqueId]
    fun find(uuid: UUID): TowersPlayer? = sessions[uuid]

    fun require(player: Player): TowersPlayer = register(player)

    fun bukkit(session: TowersPlayer): Player? = Bukkit.getPlayer(session.uuid)

    // ----------------------------------------------------------------- rosters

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

    fun clearTeams() {
        rosters.values.forEach { it.clear() }
        observers.clear()
        sessions.values.forEach { it.resetToLobby() }
    }

    /** Online players of [team], skipping sessions whose player logged off. */
    fun onlinePlayers(team: GameTeam): List<Player> =
        rosters.getValue(team).mapNotNull { Bukkit.getPlayer(it.uuid) }

    fun onlineParticipants(): List<Player> =
        GameTeam.entries.flatMap { onlinePlayers(it) }

    /** The smaller of the two teams; ties resolve to Red. */
    fun smallestTeam(): GameTeam =
        if (size(GameTeam.BLUE) < size(GameTeam.RED)) GameTeam.BLUE else GameTeam.RED
}
