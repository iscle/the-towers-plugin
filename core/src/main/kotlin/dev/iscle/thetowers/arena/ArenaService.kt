package dev.iscle.thetowers.arena

import dev.iscle.thetowers.config.BlockPos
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
    fun spawnChamber(team: GameTeam): Cuboid = config.regions.spawnChamber.getValue(team)

    fun scoreboxOwnerAt(x: Int, y: Int, z: Int): GameTeam? {
        for (team in GameTeam.entries) {
            if (scorebox(team).contains(x, y, z)) return team
        }
        return null
    }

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

    fun isManaged(x: Int, y: Int, z: Int): Boolean =
        arenaRegion.contains(x, y, z) ||
            lobbyRegion.contains(x, y, z) ||
            observerDeck.contains(x, y, z)

    fun isManaged(block: Block): Boolean = block.world == world && isManaged(block.x, block.y, block.z)

    fun blockAt(pos: BlockPos): Block? = world?.getBlockAt(pos.x, pos.y, pos.z)

    fun matchesPad(block: Block, pos: BlockPos): Boolean =
        block.x == pos.x && block.y == pos.y && block.z == pos.z && block.world == world

    private fun SimpleLocation.toLocation(): Location =
        Location(requireWorld(), x, y, z, yaw, pitch)
}
