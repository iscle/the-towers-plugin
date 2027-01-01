package dev.iscle.thetowers.arena

import dev.iscle.thetowers.config.SimpleLocation
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.Cuboid
import dev.iscle.thetowers.model.GameTeam
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.block.Block
import java.io.File
import kotlin.math.abs

class ArenaService(private val config: TowersConfig) {
    /** Null while the world isn't loaded, including during a world swap. */
    var world: World? = null
        private set

    val isReady: Boolean get() = world != null

    fun resolveWorld(): World? {
        world = Bukkit.getWorld(config.worldName)
        return world
    }

    fun loadWorldFromDisk(): World? {
        val folder = File(Bukkit.getWorldContainer(), config.worldName)
        // createWorld would generate an empty world if the folder isn't there.
        if (!File(folder, "level.dat").isFile) return null
        world = Bukkit.createWorld(WorldCreator(config.worldName))
        return world
    }

    fun markWorldUnloaded() {
        world = null
    }

    fun requireWorld(): World = world ?: error("The Towers world '${config.worldName}' is not loaded")

    val lobbySpawn: Location get() = config.locations.lobbySpawn.toLocation()
    val hub: Location get() = config.locations.hub.toLocation()
    val mapPreview: Location get() = config.locations.mapPreview.toLocation()
    val observerSpawn: Location get() = config.locations.observerSpawn.toLocation()
    val observerExit: Location get() = config.locations.observerExit.toLocation()

    fun readyRoom(team: GameTeam): Location = config.locations.readyRoom.getValue(team).toLocation()
    fun respawnRoom(team: GameTeam): Location = config.locations.respawnRoom.getValue(team).toLocation()
    fun towerSpawn(team: GameTeam): Location = config.locations.towerSpawn.getValue(team).toLocation()

    val arenaRegion: Cuboid get() = config.regions.arena
    val lobbyRegion: Cuboid get() = config.regions.lobby
    val observerDeck: Cuboid get() = config.regions.observerDeck

    fun scorebox(team: GameTeam): Cuboid = config.regions.scorebox.getValue(team)
    fun tower(team: GameTeam): Cuboid = config.regions.tower.getValue(team)

    /** The quartz box around a scorebox, including its floor. */
    fun scoreboxWalls(team: GameTeam): Cuboid = scorebox(team).let {
        Cuboid(it.minX - 1, it.minY - 1, it.minZ - 1, it.maxX + 1, it.maxY, it.maxZ + 1)
    }

    fun scoreboxOwnerAt(x: Int, y: Int, z: Int): GameTeam? =
        GameTeam.entries.firstOrNull { scorebox(it).contains(x, y, z) }

    /** The spawn is the part of the tower below the scorebox. */
    fun isInSpawn(team: GameTeam, block: Block): Boolean =
        tower(team).contains(block) && block.y < scoreboxWalls(team).minY

    fun isInLobby(location: Location): Boolean =
        location.world == world && lobbyRegion.contains(location)

    /** The team whose half of the map this is, or null on the centre line. */
    fun sideAt(x: Int): GameTeam? {
        val red = abs(x - tower(GameTeam.RED).centerX)
        val blue = abs(x - tower(GameTeam.BLUE).centerX)
        return if (red < blue) GameTeam.RED else if (blue < red) GameTeam.BLUE else null
    }

    private fun SimpleLocation.toLocation(): Location =
        Location(requireWorld(), x, y, z, yaw, pitch)
}
