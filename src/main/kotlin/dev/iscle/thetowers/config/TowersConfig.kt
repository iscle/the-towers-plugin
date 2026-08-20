package dev.iscle.thetowers.config

import dev.iscle.thetowers.model.Cuboid
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.model.ResetStrategyType
import org.bukkit.Material
import org.bukkit.potion.PotionEffect

/** Fully typed, immutable snapshot of `config.yml`. */
data class TowersConfig(
    val worldName: String,
    val autoLoadWorld: Boolean,
    val match: Match,
    val respawn: Respawn,
    val lobby: Lobby,
    val arena: Arena,
    val reset: Reset,
    val protection: Protection,
    val legacy: Legacy,
    val databaseFile: String,
    val locations: Locations,
    val regions: Regions,
    val pads: Pads,
) {
    data class Match(
        val targetPoints: Int,
        val minPlayersPerTeam: Int,
        val countdownSeconds: Int,
        val timeLimitSeconds: Int,
        val timeOfDay: Long,
        val celebrationSeconds: Int,
        val celebrationCreative: Boolean,
        val friendlyFire: Boolean,
        val autoStart: Boolean,
        val autoRestart: Boolean,
    )

    data class Respawn(
        val delaySeconds: Int,
        val effects: List<PotionEffect>,
        val foodItem: Material,
        val foodAmount: Int,
        val teamArmor: Boolean,
    )

    data class Lobby(
        val foodItem: Material,
        val foodAmount: Int,
        val giveRuleBook: Boolean,
    )

    data class Arena(
        val itemSpawners: List<ItemSpawner>,
        val itemDespawnSeconds: Int,
        val voidY: Int,
    )

    data class ItemSpawner(
        val item: Material,
        val amount: Int,
        val intervalSeconds: Int,
        val x: Double,
        val y: Double,
        val z: Double,
    )

    data class Reset(
        val strategy: ResetStrategyType,
        val fallbackWorld: String,
        val swapOnlyDirtyRegions: Boolean,
        val swapRestoreLevelDat: Boolean,
        val blocksPerTick: Int,
        val restoreContainers: Boolean,
        val clearEntities: Boolean,
        val crashSafeJournal: Boolean,
        val templateExcludes: Set<String>,
    )

    data class Protection(
        val protectTowers: Boolean,
        val protectContainers: Boolean,
        val protectObserverDeck: Boolean,
        val blacklistedBlocks: Set<Material>,
    )

    data class Legacy(
        val autoPurgeOnEnable: Boolean,
        val purgeScoreboard: Boolean,
        val controlRooms: List<Cuboid>,
        val machinery: Set<Material>,
        val scoreboardObjectives: List<String>,
    )

    data class Locations(
        val lobbySpawn: SimpleLocation,
        val hub: SimpleLocation,
        val mapPreview: SimpleLocation,
        val observerSpawn: SimpleLocation,
        val observerExit: SimpleLocation,
        val readyRoom: Map<GameTeam, SimpleLocation>,
        val respawnRoom: Map<GameTeam, SimpleLocation>,
        val towerSpawn: Map<GameTeam, SimpleLocation>,
    )

    data class Regions(
        val arena: Cuboid,
        val lobby: Cuboid,
        val observerDeck: Cuboid,
        val scorebox: Map<GameTeam, Cuboid>,
        val tower: Map<GameTeam, Cuboid>,
        val spawnChamber: Map<GameTeam, Cuboid>,
    )

    data class Pads(
        val joinTeam: Map<GameTeam, BlockPos>,
        val leaveTeam: Map<GameTeam, BlockPos>,
        val ready: Map<GameTeam, BlockPos>,
        val joinObserver: BlockPos,
        val leaveObserver: BlockPos,
        val ruleBook: BlockPos,
        val respawnFunnel: Map<GameTeam, BlockPos>,
    )
}

/** World-less location, resolved against the arena world at use time. */
data class SimpleLocation(
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
)

data class BlockPos(val x: Int, val y: Int, val z: Int)
