package dev.iscle.thetowers.game

import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.model.TowersPlayer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.UUID

/**
 * Tracks the [TowersPlayer] session of every online player.
 *
 * Team rosters are kept as separate lists so "who is on Red" never costs a
 * full scan of the online players.
 */
class PlayerRegistry {

    private val sessions = HashMap<UUID, TowersPlayer>()
    private val rosters = GameTeam.entries.associateWith { ArrayList<TowersPlayer>(8) }
    private val observers = ArrayList<TowersPlayer>(4)

    /** Sessions of players who dropped out of a live match. */
    private val retained = HashMap<UUID, TowersPlayer>()

    val all: Collection<TowersPlayer> get() = sessions.values

    fun register(player: Player): TowersPlayer =
        sessions.getOrPut(player.uniqueId) { TowersPlayer(player.uniqueId, player.name) }
            .also { it.name = player.name }

    /**
     * @param retain keep the session aside so a reconnect can resume it. The
     *   player still leaves the roster, so team sizes stay honest while they
     *   are away.
     */
    fun unregister(player: Player, retain: Boolean = false): TowersPlayer? {
        val session = sessions.remove(player.uniqueId) ?: return null
        rosters.values.forEach { it.remove(session) }
        observers.remove(session)
        if (retain && session.team != null) retained[session.uuid] = session
        return session
    }

    /**
     * Restores a session kept by [unregister], if there is one.
     *
     * The original map stored team membership in the vanilla scoreboard, so a
     * player who crashed mid-match could log back in and carry on. Losing your
     * place in the game to a dropped connection is not a reasonable thing to
     * inherit from a rewrite.
     */
    fun reclaim(player: Player): TowersPlayer? {
        val session = retained.remove(player.uniqueId) ?: return null
        session.name = player.name
        sessions[session.uuid] = session
        session.team?.let { rosters.getValue(it).add(session) }
        return session
    }

    fun hasRetained(player: Player): Boolean = player.uniqueId in retained

    fun clearRetained() = retained.clear()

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
        retained.clear()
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
