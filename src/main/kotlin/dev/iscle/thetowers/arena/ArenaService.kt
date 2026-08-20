package dev.iscle.thetowers.arena

import dev.iscle.thetowers.config.BlockPos
import dev.iscle.thetowers.config.SimpleLocation
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.Cuboid
import dev.iscle.thetowers.model.GameTeam
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.block.Block
import java.io.File

/**
 * Single source of truth for "where is what" on the map.
 *
 * Resolves the arena world once and exposes every configured location/region
 * as ready-to-use Bukkit objects. Region lookups here run on the movement hot
 * path, so they stay allocation-free.
 */
@SingleIn(AppScope::class)
@Inject
class ArenaService(private val config: TowersConfig) {

    /** The arena world, or `null` when it is not loaded (plugin then idles). */
    var world: World? = null
        private set

    val isReady: Boolean get() = world != null

    fun resolveWorld(): World? {
        world = Bukkit.getWorld(config.worldName)
        return world
    }

    /**
     * Loads the map from disk if no world manager already did.
     *
     * Saves operators from having to install Multiverse just to get a second
     * world; if the folder is not there, nothing is created - a silently
     * generated empty world would be far more confusing than an error.
     */
    fun loadWorldFromDisk(): World? {
        val folder = File(Bukkit.getWorldContainer(), config.worldName)
        if (!File(folder, "level.dat").isFile) return null
        world = Bukkit.createWorld(WorldCreator(config.worldName))
        return world
    }

    /**
     * Drops the cached reference while the world is unloaded during a swap.
     *
     * Everything that touches the map goes through [world], so clearing it is
     * what stops the rest of the plugin from operating on a dead World handle
     * for the duration of the file copy.
     */
    fun markWorldUnloaded() {
        world = null
    }

    fun requireWorld(): World = world ?: error("The Towers world '${config.worldName}' is not loaded")

    // --------------------------------------------------------------- locations

    val lobbySpawn: Location get() = config.locations.lobbySpawn.toLocation()
    val hub: Location get() = config.locations.hub.toLocation()
    val mapPreview: Location get() = config.locations.mapPreview.toLocation()
    val observerSpawn: Location get() = config.locations.observerSpawn.toLocation()
    val observerExit: Location get() = config.locations.observerExit.toLocation()

    fun readyRoom(team: GameTeam): Location = config.locations.readyRoom.getValue(team).toLocation()
    fun respawnRoom(team: GameTeam): Location = config.locations.respawnRoom.getValue(team).toLocation()
    fun towerSpawn(team: GameTeam): Location = config.locations.towerSpawn.getValue(team).toLocation()

    // ----------------------------------------------------------------- regions

    val arenaRegion: Cuboid get() = config.regions.arena
    val lobbyRegion: Cuboid get() = config.regions.lobby
    val observerDeck: Cuboid get() = config.regions.observerDeck

    fun scorebox(team: GameTeam): Cuboid = config.regions.scorebox.getValue(team)
    fun tower(team: GameTeam): Cuboid = config.regions.tower.getValue(team)
    fun spawnChamber(team: GameTeam): Cuboid = config.regions.spawnChamber.getValue(team)

    /** The team whose scorebox contains [x],[y],[z], or `null`. */
    fun scoreboxOwnerAt(x: Int, y: Int, z: Int): GameTeam? {
        for (team in GameTeam.entries) {
            if (scorebox(team).contains(x, y, z)) return team
        }
        return null
    }

    /** The team whose tower shell contains [x],[y],[z], or `null`. */
    fun towerOwnerAt(x: Int, y: Int, z: Int): GameTeam? {
        for (team in GameTeam.entries) {
            if (tower(team).contains(x, y, z)) return team
        }
        return null
    }

    fun spawnChamberOwnerAt(x: Int, y: Int, z: Int): GameTeam? {
        for (team in GameTeam.entries) {
            if (spawnChamber(team).contains(x, y, z)) return team
        }
        return null
    }

    fun isInArena(location: Location): Boolean =
        location.world == world && arenaRegion.contains(location)

    fun isInLobby(location: Location): Boolean =
        location.world == world && lobbyRegion.contains(location)

    /**
     * Whether the plugin owns this block, i.e. whether a change to it must be
     * journalled and rolled back.
     *
     * Covers the lobby and the observer deck as well as the arena: the
     * post-win TNT celebration happens wherever the players are, and a lobby
     * crater is just as much damage as an arena one.
     */
    fun isManaged(x: Int, y: Int, z: Int): Boolean =
        arenaRegion.contains(x, y, z) ||
            lobbyRegion.contains(x, y, z) ||
            observerDeck.contains(x, y, z)

    fun isManaged(block: Block): Boolean = block.world == world && isManaged(block.x, block.y, block.z)

    // -------------------------------------------------------------------- pads

    fun blockAt(pos: BlockPos): Block? = world?.getBlockAt(pos.x, pos.y, pos.z)

    fun matchesPad(block: Block, pos: BlockPos): Boolean =
        block.x == pos.x && block.y == pos.y && block.z == pos.z && block.world == world

    private fun SimpleLocation.toLocation(): Location =
        Location(requireWorld(), x, y, z, yaw, pitch)
}
