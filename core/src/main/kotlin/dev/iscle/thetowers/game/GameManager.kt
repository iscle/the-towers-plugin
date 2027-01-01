package dev.iscle.thetowers.game

import dev.iscle.thetowers.arena.ArenaService
import dev.iscle.thetowers.arena.ItemSpawnerService
import dev.iscle.thetowers.arena.reset.MapResetCoordinator
import dev.iscle.thetowers.arena.reset.ResetStrategy
import dev.iscle.thetowers.config.TowersConfig
import dev.iscle.thetowers.model.GameState
import dev.iscle.thetowers.model.GameTeam
import dev.iscle.thetowers.model.MatchResult
import dev.iscle.thetowers.storage.MatchRepository
import dev.iscle.thetowers.storage.PlayerStatsRepository
import dev.iscle.thetowers.platform.UiAdapter
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.ui.SidebarService
import dev.iscle.thetowers.util.Scheduler
import dev.iscle.thetowers.util.fullReset
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitTask
import java.util.logging.Logger

/** Runs the match: LOBBY, COUNTDOWN, RUNNING, ENDING, RESETTING and back to LOBBY. */
class GameManager(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val teams: TeamService,
    private val scores: ScoreService,
    private val respawns: RespawnService,
    private val countdown: CountdownService,
    private val reset: MapResetCoordinator,
    private val itemSpawners: ItemSpawnerService,
    private val sidebar: SidebarService,
    private val ui: UiAdapter,
    private val messages: Messages,
    private val matchRepository: MatchRepository,
    private val statsRepository: PlayerStatsRepository,
    private val scheduler: Scheduler,
    private val logger: Logger,
) {
    private var tickTask: BukkitTask? = null
    private var endTask: BukkitTask? = null
    private var elapsedSeconds = 0
    private var matchRecordClosed = true
    private var lastMatchId = 0L

    /** Set after a reset when auto-restart is off. */
    private var waitingForAdmin = false

    val state: GameState get() = context.state

    fun enable() {
        teams.onReadyChanged = ::evaluateReadiness
        // Goes through the respawn delay so rejoining is no faster than dying.
        teams.onMidMatchJoin = { player, team -> respawns.scheduleDeploy(player, team) }
        tickTask = scheduler.syncTimer(20L, 20L, ::tick)
        openLobby()
    }

    fun disable() {
        stopMatchTasks()
        tickTask?.cancel()
        endTask?.cancel()
        reset.flush()
        reset.cancel()
        ui.dispose()
        sidebar.detachAll()
    }

    fun openLobby() {
        context.state = if (arena.isReady) GameState.LOBBY else GameState.IDLE
        context.matchId = -1L
        scores.reset()
        teams.clearReady()
        elapsedSeconds = 0
        itemSpawners.stop()
        ui.hideProgress()
        for (player in registry.players) {
            val session = registry.find(player) ?: continue
            session.resetMatchState()
            if (session.observer) teams.returnObserver(player) else teams.sendToLobby(player)
        }
    }

    fun onRosterChanged() = evaluateReadiness()

    private fun evaluateReadiness() {
        if (!config.match.autoStart || waitingForAdmin) return
        when (context.state) {
            GameState.LOBBY -> if (teams.bothTeamsReady()) startCountdown()
            GameState.COUNTDOWN -> if (!teams.bothTeamsReady()) {
                context.state = GameState.LOBBY
                countdown.cancel()
            }
            else -> Unit
        }
    }

    fun startCountdown(seconds: Int = config.match.countdownSeconds): Boolean {
        if (context.state != GameState.LOBBY) return false
        context.state = GameState.COUNTDOWN
        countdown.start(seconds) { startMatch() }
        return true
    }

    fun startMatch(): Boolean {
        if (context.state != GameState.LOBBY && context.state != GameState.COUNTDOWN) return false
        val world = arena.world ?: return false

        countdown.cancel(silent = true)
        scores.reset()
        elapsedSeconds = 0
        context.startedAt = System.currentTimeMillis()
        context.state = GameState.RUNNING
        matchRecordClosed = false
        waitingForAdmin = false

        val matchId = nextMatchId()
        context.matchId = matchId
        reset.onMatchStart(matchId)
        matchRepository.openMatch(matchId, context.startedAt)

        world.setStorm(false)
        world.isThundering = false

        for (team in GameTeam.entries) {
            for (player in registry.onlinePlayers(team)) {
                registry.find(player)?.resetMatchState()
                respawns.deploy(player, team)
            }
        }
        itemSpawners.start()

        messages.broadcast("match.started")
        val heading = messages.raw("titles.match-start")
        val subheading = messages.raw("titles.match-start-subtitle", "points" to config.match.targetPoints)
        for (player in registry.players) {
            ui.title(player, heading, subheading, 4, 40, 10)
        }
        sidebar.refresh(context.state)
        return true
    }

    /** Returns true if the player scored. */
    fun handleScoreboxEntry(player: Player, boxOwner: GameTeam): Boolean {
        if (!context.isLive) return false
        val session = registry.find(player) ?: return false
        val team = session.team ?: return false
        if (team == boxOwner) return false
        val now = System.currentTimeMillis()
        if (now - session.lastScoreAt < SCORE_DEBOUNCE_MS) return false
        session.lastScoreAt = now
        session.points++
        session.sidebarDirty = true

        val total = scores.award(team)
        messages.broadcast("match.scored", "player" to player.name, "team" to messages.teamName(team))
        sidebar.refresh(context.state)

        if (scores.hasWon(team)) {
            endMatch(team)
        } else {
            scheduler.sync {
                // Deferred because we're still inside a move event.
                if (player.isOnline && context.isLive) player.teleport(arena.towerSpawn(team))
            }
            logger.fine("${player.name} scored for ${team.id} ($total/${config.match.targetPoints})")
        }
        return true
    }

    fun handleKill(victim: Player, killer: Player?) {
        registry.find(victim)?.let {
            it.deaths++
            it.sidebarDirty = true
        }
        if (killer != null) {
            registry.find(killer)?.let {
                it.kills++
                it.sidebarDirty = true
            }
            messages.broadcast("match.killed", "victim" to victim.name, "killer" to killer.name)
        } else {
            messages.broadcast("match.died", "victim" to victim.name)
        }
    }

    fun endMatch(winner: GameTeam?) {
        if (context.state != GameState.RUNNING) return
        context.state = GameState.ENDING
        stopMatchTasks()
        closeMatchRecord(winner)

        if (winner != null) {
            messages.broadcast("match.won", "team" to messages.teamName(winner))
            val subtitle = messages.raw(
                "match.score-line",
                "red_score" to scores.points(GameTeam.RED),
                "blue_score" to scores.points(GameTeam.BLUE),
            )
            for (player in registry.players) {
                ui.title(player, messages.teamName(winner), subtitle, 4, 80, 20)
            }
        } else {
            messages.broadcast("match.draw")
        }

        startCelebration()
    }

    /** The original's reward for finishing a match: creative mode, TNT and a lighter. */
    private fun startCelebration() {
        val seconds = config.match.celebrationSeconds
        if (config.match.celebrationCreative) {
            for (player in registry.players) {
                val session = registry.find(player) ?: continue
                val wasDead = player.isDead
                if (session.observer) teams.revealObserver(player)
                player.fullReset(GameMode.CREATIVE)
                if (wasDead) session.team?.let { player.teleport(arena.towerSpawn(it)) }
                player.inventory.addItem(ItemStack(Material.TNT, 1), ItemStack(Material.FLINT_AND_STEEL, 1))
            }
        }
        if (seconds <= 0) {
            beginReset()
            return
        }
        ui.showProgress(
            registry.players,
            messages.raw("bossbar.celebration"),
            1.0,
            UiAdapter.ProgressStyle.DANGER,
        )
        endTask = scheduler.syncLater(seconds * 20L) { beginReset() }
    }

    fun beginReset(): Boolean {
        endTask?.cancel()
        endTask = null
        if (reset.isRunning) return false

        if (context.state == GameState.RUNNING) closeMatchRecord(winner = null)
        stopMatchTasks()
        context.state = GameState.RESETTING
        val matchId = context.matchId

        for (player in registry.players) {
            val session = registry.find(player) ?: continue
            if (session.observer) {
                teams.returnObserver(player)
                continue
            }
            player.fullReset(GameMode.ADVENTURE)
            player.teleport(arena.lobbySpawn)
        }
        messages.broadcast("reset.started")

        val started = reset.restore(matchId, object : ResetStrategy.Callbacks {
            override fun onProgress(percent: Int, step: String) {
                ui.showProgress(
                    registry.players,
                    messages.raw("bossbar.reset", "detail" to messages.raw("reset.steps.$step"), "percent" to percent),
                    percent / 100.0,
                    UiAdapter.ProgressStyle.DANGER,
                )
            }

            override fun onComplete(restoredUnits: Int, millis: Long) {
                ui.hideProgress()
                messages.broadcast(
                    "reset.finished",
                    "count" to restoredUnits,
                    "unit" to messages.raw("reset.units.${reset.activeStrategy().unit}"),
                    "millis" to millis,
                )
                waitingForAdmin = !config.match.autoRestart
                openLobby()
            }

            override fun onFailure(reason: String) {
                ui.hideProgress()
                logger.severe("Map reset failed: $reason")
                logger.severe(
                    "The map is NOT restored. Matches are blocked until an administrator " +
                        "fixes this and runs /towers reset.",
                )
                messages.broadcast("reset.failed", "reason" to reason)
                context.state = GameState.IDLE
            }
        })
        if (!started) context.state = GameState.IDLE
        return started
    }

    fun abort() {
        val previous = context.state
        if (previous == GameState.RUNNING || previous == GameState.COUNTDOWN) {
            messages.broadcast("match.aborted")
        }
        stopMatchTasks()
        endTask?.cancel()
        endTask = null

        when (previous) {
            GameState.RUNNING, GameState.ENDING -> beginReset()
            GameState.RESETTING -> Unit
            else -> openLobby()
        }
    }

    private fun stopMatchTasks() {
        countdown.cancel(silent = true)
        respawns.cancelAll()
        itemSpawners.stop()
    }

    private fun closeMatchRecord(winner: GameTeam?) {
        if (matchRecordClosed || context.matchId < 0) return
        matchRecordClosed = true
        val result = buildResult(winner)
        matchRepository.closeMatch(context.matchId, result)
        statsRepository.applyMatch(result)
        registry.clearRetained()
    }

    private fun buildResult(winner: GameTeam?) = MatchResult(
        startedAt = context.startedAt,
        endedAt = System.currentTimeMillis(),
        winner = winner,
        redPoints = scores.points(GameTeam.RED),
        bluePoints = scores.points(GameTeam.BLUE),
        participants = registry.participants.mapNotNull { session ->
            MatchResult.Participant(
                uuid = session.uuid,
                name = session.name,
                team = session.team ?: return@mapNotNull null,
                points = session.points,
                kills = session.kills,
                deaths = session.deaths,
            )
        },
    )

    private fun tick() {
        val world = arena.world ?: return
        // The map keeps setting the clock back, so it is always morning.
        world.fullTime = config.match.timeOfDay
        // At most a second of block changes can be lost in a crash.
        reset.flush()
        sidebar.refresh(context.state)
        if (context.state == GameState.LOBBY || context.state == GameState.COUNTDOWN) {
            teams.refreshReadyFlags()
        }
        if (!context.isLive) return

        elapsedSeconds++
        val limit = config.match.timeLimitSeconds
        if (limit in 1..elapsedSeconds) {
            endMatch(scores.leader())
            return
        }
        if (limit > 0) {
            val left = limit - elapsedSeconds
            val clock = "${left / 60}:${(left % 60).toString().padStart(2, '0')}"
            ui.showProgress(
                registry.players,
                messages.raw("bossbar.time-left", "time" to clock),
                left.toDouble() / limit,
                UiAdapter.ProgressStyle.NEUTRAL,
            )
        }
        cullOutOfBounds()
    }

    private fun cullOutOfBounds() {
        val world = arena.world ?: return
        val voidY = config.arena.voidY
        for (player in registry.onlineParticipants()) {
            val location = player.location
            if (location.world != world) continue
            if (location.y >= voidY || location.blockZ <= arena.lobbyRegion.maxZ) continue
            player.health = 0.0
        }
    }

    /** A timestamp, bumped if two matches start in the same millisecond. */
    private fun nextMatchId(): Long {
        var id = System.currentTimeMillis()
        if (id <= lastMatchId) id = lastMatchId + 1
        lastMatchId = id
        return id
    }

    private companion object {
        const val SCORE_DEBOUNCE_MS = 1500L
    }
}
