package dev.iscle.thetowers.config

import dev.iscle.thetowers.model.Cuboid
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.model.ResetStrategyType
import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.logging.Logger

/**
 * Turns the raw `config.yml` into a [TowersConfig].
 *
 * Anything malformed is reported once with the offending path and then falls
 * back to the shipped default, so a typo can never take the whole plugin down.
 */
class ConfigLoader(private val logger: Logger) {

    fun load(config: FileConfiguration): TowersConfig {
        val locations = loadLocations(config.section("locations"))
        val regions = loadRegions(config.section("regions"))
        val pads = loadPads(config.section("pads"))
        return TowersConfig(
            worldName = config.getString("world", "The Towers")!!,
            autoLoadWorld = config.getBoolean("auto-load-world", true),
            match = loadMatch(config.section("match")),
            respawn = loadRespawn(config.section("respawn")),
            lobby = loadLobby(config.section("lobby")),
            arena = loadArena(config.section("arena")),
            reset = loadReset(config.section("reset")),
            protection = loadProtection(config.section("protection")),
            legacy = loadLegacy(config.section("legacy")),
            databaseFile = config.getString("database.file", "towers.db")!!,
            locations = locations,
            regions = regions,
            pads = pads,
        )
    }

    // ---------------------------------------------------------------- sections

    private fun loadMatch(s: ConfigurationSection) = TowersConfig.Match(
        targetPoints = s.getInt("target-points", 10).coerceAtLeast(1),
        minPlayersPerTeam = s.getInt("min-players-per-team", 1).coerceAtLeast(1),
        countdownSeconds = s.getInt("countdown-seconds", 10).coerceIn(1, 300),
        timeLimitSeconds = s.getInt("time-limit-seconds", 0).coerceAtLeast(0),
        timeOfDay = s.getLong("time-of-day", 900L),
        celebrationSeconds = s.getInt("celebration-seconds", 20).coerceAtLeast(0),
        celebrationCreative = s.getBoolean("celebration-creative", true),
        friendlyFire = s.getBoolean("friendly-fire", false),
        autoStart = s.getBoolean("auto-start", true),
        autoRestart = s.getBoolean("auto-restart", true),
    )

    private fun loadRespawn(s: ConfigurationSection) = TowersConfig.Respawn(
        delaySeconds = s.getInt("delay-seconds", 3).coerceIn(0, 60),
        effects = loadEffects(s.getMapList("effects")),
        foodItem = material(s.getString("food-item"), Material.BAKED_POTATO, "respawn.food-item"),
        foodAmount = s.getInt("food-amount", 8).coerceIn(0, 64),
        teamArmor = s.getBoolean("team-armor", true),
    )

    private fun loadLobby(s: ConfigurationSection) = TowersConfig.Lobby(
        foodItem = material(s.getString("food-item"), Material.BAKED_POTATO, "lobby.food-item"),
        foodAmount = s.getInt("food-amount", 64).coerceIn(0, 64),
        giveRuleBook = s.getBoolean("give-rule-book", true),
    )

    private fun loadArena(s: ConfigurationSection) = TowersConfig.Arena(
        itemSpawners = s.getMapList("item-spawners").mapNotNull { raw ->
            @Suppress("UNCHECKED_CAST")
            val map = raw as Map<Any?, Any?>
            val item = material(map["item"]?.toString(), Material.AIR, "arena.item-spawners.item")
            if (item == Material.AIR) return@mapNotNull null
            TowersConfig.ItemSpawner(
                item = item,
                amount = (map["amount"] as? Number)?.toInt() ?: 1,
                intervalSeconds = (map["interval-seconds"] as? Number)?.toInt() ?: 5,
                x = (map["x"] as? Number)?.toDouble() ?: 0.0,
                y = (map["y"] as? Number)?.toDouble() ?: 0.0,
                z = (map["z"] as? Number)?.toDouble() ?: 0.0,
            )
        },
        itemDespawnSeconds = s.getInt("item-despawn-seconds", 120).coerceAtLeast(0),
        voidY = s.getInt("void-y", 150),
    )

    private fun loadReset(s: ConfigurationSection) = TowersConfig.Reset(
        strategy = resetStrategy(s.getString("strategy")),
        fallbackWorld = s.getString("fallback-world", "")!!,
        swapOnlyDirtyRegions = s.getBoolean("swap-only-dirty-regions", true),
        swapRestoreLevelDat = s.getBoolean("swap-restore-level-dat", true),
        templateExcludes = s.getStringList("template-excludes").toSet(),
        blocksPerTick = s.getInt("blocks-per-tick", 4000).coerceIn(64, 200_000),
        restoreContainers = s.getBoolean("restore-containers", true),
        clearEntities = s.getBoolean("clear-entities", true),
        crashSafeJournal = s.getBoolean("crash-safe-journal", true),
    )

    private fun resetStrategy(raw: String?): ResetStrategyType {
        if (raw == null) return ResetStrategyType.AUTO
        return ResetStrategyType.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: run {
            logger.warning("Unknown reset.strategy '$raw'; using AUTO")
            ResetStrategyType.AUTO
        }
    }

    private fun loadProtection(s: ConfigurationSection) = TowersConfig.Protection(
        protectTowers = s.getBoolean("protect-towers", true),
        protectContainers = s.getBoolean("protect-containers", true),
        protectObserverDeck = s.getBoolean("protect-observer-deck", true),
        blacklistedBlocks = s.getStringList("blacklisted-blocks")
            .mapNotNull { Aliases.material(it) ?: warnMaterial(it, "protection.blacklisted-blocks") }
            .toSet(),
    )

    private fun loadLegacy(s: ConfigurationSection) = TowersConfig.Legacy(
        autoPurgeOnEnable = s.getBoolean("auto-purge-on-enable", false),
        purgeScoreboard = s.getBoolean("purge-scoreboard", true),
        controlRooms = s.getMapList("control-rooms").mapNotNull { raw ->
            @Suppress("UNCHECKED_CAST")
            val map = raw as Map<Any?, Any?>
            val min = map["min"] as? Map<*, *> ?: return@mapNotNull null
            val max = map["max"] as? Map<*, *> ?: return@mapNotNull null
            fun Map<*, *>.axis(key: String) = (this[key] as? Number)?.toInt() ?: 0
            Cuboid(
                minOf(min.axis("x"), max.axis("x")),
                minOf(min.axis("y"), max.axis("y")),
                minOf(min.axis("z"), max.axis("z")),
                maxOf(min.axis("x"), max.axis("x")),
                maxOf(min.axis("y"), max.axis("y")),
                maxOf(min.axis("z"), max.axis("z")),
            )
        },
        machinery = s.getStringList("machinery")
            .mapNotNull { Aliases.material(it) ?: warnMaterial(it, "legacy.machinery") }
            .toSet(),
        scoreboardObjectives = s.getStringList("scoreboard-objectives"),
    )

    private fun loadLocations(s: ConfigurationSection) = TowersConfig.Locations(
        lobbySpawn = location(s.section("lobby-spawn")),
        hub = location(s.section("hub")),
        mapPreview = location(s.section("map-preview")),
        observerSpawn = location(s.section("observer-spawn")),
        observerExit = location(s.section("observer-exit")),
        readyRoom = perTeam(s.section("ready-room")) { location(it) },
        respawnRoom = perTeam(s.section("respawn-room")) { location(it) },
        towerSpawn = perTeam(s.section("tower-spawn")) { location(it) },
    )

    private fun loadRegions(s: ConfigurationSection) = TowersConfig.Regions(
        arena = cuboid(s.section("arena")),
        lobby = cuboid(s.section("lobby")),
        observerDeck = cuboid(s.section("observer-deck")),
        scorebox = perTeam(s.section("scorebox")) { cuboid(it) },
        tower = perTeam(s.section("tower")) { cuboid(it) },
        spawnChamber = perTeam(s.section("spawn-chamber")) { cuboid(it) },
    )

    private fun loadPads(s: ConfigurationSection) = TowersConfig.Pads(
        joinTeam = perTeam(s.section("join-team")) { blockPos(it) },
        leaveTeam = perTeam(s.section("leave-team")) { blockPos(it) },
        ready = perTeam(s.section("ready")) { blockPos(it) },
        joinObserver = blockPos(s.section("join-observer")),
        leaveObserver = blockPos(s.section("leave-observer")),
        ruleBook = blockPos(s.section("rule-book")),
        respawnFunnel = perTeam(s.section("respawn-funnel")) { blockPos(it) },
    )

    // ------------------------------------------------------------------ atoms

    private fun <T> perTeam(s: ConfigurationSection, mapper: (ConfigurationSection) -> T): Map<GameTeam, T> =
        GameTeam.entries.associateWith { team -> mapper(s.section(team.id.uppercase())) }

    private fun location(s: ConfigurationSection) = SimpleLocation(
        x = s.getDouble("x"),
        y = s.getDouble("y"),
        z = s.getDouble("z"),
        yaw = s.getDouble("yaw").toFloat(),
        pitch = s.getDouble("pitch").toFloat(),
    )

    private fun blockPos(s: ConfigurationSection) = BlockPos(s.getInt("x"), s.getInt("y"), s.getInt("z"))

    private fun cuboid(s: ConfigurationSection): Cuboid {
        val min = s.section("min")
        val max = s.section("max")
        return Cuboid(
            minOf(min.getInt("x"), max.getInt("x")),
            minOf(min.getInt("y"), max.getInt("y")),
            minOf(min.getInt("z"), max.getInt("z")),
            maxOf(min.getInt("x"), max.getInt("x")),
            maxOf(min.getInt("y"), max.getInt("y")),
            maxOf(min.getInt("z"), max.getInt("z")),
        )
    }

    private fun loadEffects(raw: List<Map<*, *>>): List<PotionEffect> = raw.mapNotNull { map ->
        val name = map["type"]?.toString() ?: return@mapNotNull null
        val type = potionEffectType(name) ?: run {
            logger.warning("Unknown potion effect '$name' in respawn.effects; skipping")
            return@mapNotNull null
        }
        val seconds = (map["seconds"] as? Number)?.toInt() ?: 5
        val amplifier = (map["amplifier"] as? Number)?.toInt() ?: 0
        // The four-argument constructor is the widest one 1.7.10 offers; the
        // particle and icon flags it lacks are cosmetic.
        PotionEffect(type, seconds * 20, amplifier, false)
    }

    private fun potionEffectType(name: String): PotionEffectType? = Aliases.potionEffect(name)

    private fun material(raw: String?, fallback: Material, path: String): Material {
        if (raw == null) return fallback
        return Aliases.material(raw) ?: run {
            logger.warning("Unknown material '$raw' at '$path'; using ${fallback.name}")
            fallback
        }
    }

    /**
     * A material that is simply absent on this server version is skipped
     * quietly - a 1.7.10 server has no barrier block, and saying so on every
     * startup would be noise rather than information.
     */
    private fun warnMaterial(raw: String, path: String): Material? {
        if (!Aliases.isOptional(raw)) logger.warning("Unknown material '$raw' at '$path'; ignoring")
        return null
    }

    /** Never null: a missing section is treated as "all defaults". */
    private fun ConfigurationSection.section(path: String): ConfigurationSection =
        getConfigurationSection(path) ?: createSection(path)
}
