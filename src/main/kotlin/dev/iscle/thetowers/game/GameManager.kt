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
import dev.iscle.thetowers.ui.BossBarService
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.ui.SidebarService
import dev.iscle.thetowers.util.Scheduler
import dev.iscle.thetowers.util.fullReset
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.boss.BarColor
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitTask
import java.time.Duration
import java.util.logging.Logger

/**
 * The match state machine, and the plugin's only writer of [MatchContext].
 *
 * Lifecycle: LOBBY -> COUNTDOWN -> RUNNING -> ENDING -> RESETTING -> LOBBY.
 */
@SingleIn(AppScope::class)
@Inject
class GameManager(
    private val config: TowersConfig,
    private val context: MatchContext,
    private val arena: ArenaService,
    private val registry: PlayerRegistry,
    private val teams: TeamService,
    private val scores: ScoreService,
    private val respawns: RespawnService,
    private val countdown: CountdownService,
    private val loadouts: LoadoutService,
    private val reset: MapResetCoordinator,
    private val itemSpawners: ItemSpawnerService,
    private val sidebar: SidebarService,
    private val bossBar: BossBarService,
    private val messages: Messages,
    private val matchRepository: MatchRepository,
    private val statsRepository: PlayerStatsRepository,
    private val scheduler: Scheduler,
    private val logger: Logger,
) {
    private var tickTask: BukkitTask? = null
    private var endTask: BukkitTask? = null
    private var elapsedSeconds: Int = 0

    val state: GameState get() = context.state

    // ------------------------------------------------------------- lifecycle

    fun enable() {
        teams.onReadyChanged = ::evaluateReadiness
        // Deliberately the delayed path: an instant deploy would make
        // leave-and-rejoin faster than dying.
        teams.onMidMatchJoin = { player, team -> respawns.scheduleDeploy(player, team) }
        tickTask = scheduler.syncTimer(20L, 20L, ::tick)
        openLobby()
    }

    fun disable() {
        countdown.cancel(silent = true)
        respawns.cancelAll()
        itemSpawners.stop()
        tickTask?.cancel()
        endTask?.cancel()
        reset.flush()
        // Also brings the world back if a swap was mid-flight.
        reset.cancel()
        bossBar.dispose()
        sidebar.detachAll()
    }

    /** Puts the map back in "waiting for players" mode. */
    fun openLobby() {
        context.state = if (arena.isReady) GameState.LOBBY else GameState.IDLE
        context.matchId = -1L
        scores.reset()
        teams.clearReady()
        elapsedSeconds = 0
        itemSpawners.stop()
        bossBar.hide()
        for (player in Bukkit.getOnlinePlayers()) {
            val session = registry.find(player) ?: continue
            session.resetMatchState()
            // Observers keep their role, but a world swap moved them out of
            // the deck, so they have to be put back.
            if (session.observer) teams.returnObserver(player) else teams.sendToLobby(player)
        }
    }

    // --------------------------------------------------------------- countdown

    /** Called when a roster changes in a way that can affect readiness. */
    fun onRosterChanged() = evaluateReadiness()

    /** Starts the countdown when both teams are ready and [config] allows it. */
    private fun evaluateReadiness() {
        if (!config.match.autoStart) return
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

    // ------------------------------------------------------------------ match

    fun startMatch(): Boolean {
        if (context.state != GameState.LOBBY && context.state != GameState.COUNTDOWN) return false
        val world = arena.world ?: return false

        countdown.cancel(silent = true)
        scores.reset()
        elapsedSeconds = 0
        context.startedAt = System.currentTimeMillis()
        context.state = GameState.RUNNING
        matchRecordClosed = false

        // The id is minted locally so the journal has one from tick zero; the
        // row itself is written asynchronously.
        val matchId = nextMatchId()
        context.matchId = matchId
        reset.onMatchStart(matchId)
        matchRepository.openMatch(matchId, context.startedAt)

        world.time = config.match.timeOfDay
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
        messages.all().showTitle(
            Title.title(
                messages.raw("titles.match-start"),
                messages.raw("titles.match-start-subtitle", "points" to config.match.targetPoints),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500)),
            ),
        )
        sidebar.refresh(context.state)
        return true
    }

    /**
     * Called by the movement listener when [player] is inside a scorebox.
     *
     * Returns true when the visit actually counted.
     */
    fun handleScoreboxEntry(player: Player, boxOwner: GameTeam): Boolean {
        if (!context.isLive) return false
        val session = registry.find(player) ?: return false
        val team = session.team ?: return false
        // You score in the *enemy's* scorebox, never your own.
        if (team == boxOwner) return false
        val now = System.currentTimeMillis()
        if (now - session.lastScoreAt < SCORE_DEBOUNCE_MS) return false
        session.lastScoreAt = now
        session.points++
        session.sidebarDirty = true

        val total = scores.award(team)
        messages.broadcast("match.scored", "player" to Component.text(player.name), "team" to team.component)
        messages.all().playSound(
            Sound.sound(Key.key("entity.player.levelup"), Sound.Source.MASTER, 1f, 1.2f),
        )
        sidebar.refresh(context.state)

        if (scores.hasWon(team)) {
            endMatch(team)
        } else {
            // Back to your own tower, exactly like the original map did.
            // Deferred a tick: this runs inside a move/teleport event.
            scheduler.sync {
                if (player.isOnline && context.isLive) respawns.deploy(player, team)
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
        killer?.let { registry.find(it)?.apply { kills++; sidebarDirty = true } }
        val victimComponent = Component.text(victim.name)
        if (killer != null) {
            messages.broadcast("match.killed", "victim" to victimComponent, "killer" to Component.text(killer.name))
        } else {
            messages.broadcast("match.died", "victim" to victimComponent)
        }
    }

    // -------------------------------------------------------------------- end

    fun endMatch(winner: GameTeam?) {
        if (context.state != GameState.RUNNING) return
        context.state = GameState.ENDING
        countdown.cancel(silent = true)
        respawns.cancelAll()
        itemSpawners.stop()

        closeMatchRecord(winner)

        if (winner != null) {
            messages.broadcast("match.won", "team" to winner.component)
            messages.all().showTitle(
                Title.title(
                    winner.component,
                    messages.raw("match.score-line",
                        "red_score" to scores.points(GameTeam.RED),
                        "blue_score" to scores.points(GameTeam.BLUE)),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(4), Duration.ofSeconds(1)),
                ),
            )
        } else {
            messages.broadcast("match.draw")
        }

        startCelebration()
    }

    /** The original map's post-win reward: creative mode, TNT and a lighter. */
    private fun startCelebration() {
        val seconds = config.match.celebrationSeconds
        if (config.match.celebrationCreative) {
            for (player in registry.onlineParticipants()) {
                player.fullReset(GameMode.CREATIVE)
                player.inventory.addItem(ItemStack(Material.TNT, 1), ItemStack(Material.FLINT_AND_STEEL, 1))
            }
        }
        if (seconds <= 0) {
            beginReset()
            return
        }
        bossBar.show(messages.legacy("bossbar.celebration"), 1.0, BarColor.RED)
        endTask = scheduler.syncLater(seconds * 20L) { beginReset() }
    }

    // ------------------------------------------------------------------ reset

    /** Rolls the map back and, if configured, re-opens the lobby afterwards. */
    fun beginReset(): Boolean {
        endTask?.cancel()
        endTask = null
        if (reset.isRunning) return false

        // Reachable directly from /towers reset, so a live match still has to
        // be written to the database before its state is thrown away.
        if (context.state == GameState.RUNNING) closeMatchRecord(winner = null)

        // /towers reset can reach here without going through endMatch(), so
        // the spawners have to be stopped here too.
        itemSpawners.stop()
        countdown.cancel(silent = true)
        respawns.cancelAll()

        context.state = GameState.RESETTING
        val matchId = context.matchId

        // Get everyone out of the arena before blocks start moving under them.
        for (player in Bukkit.getOnlinePlayers()) {
            val session = registry.find(player) ?: continue
            if (session.observer) continue
            player.fullReset(GameMode.ADVENTURE)
            player.teleport(arena.lobbySpawn)
        }
        messages.broadcast("reset.started")

        val started = reset.restore(matchId, object : ResetStrategy.Callbacks {
            override fun onProgress(percent: Int, detail: String) {
                bossBar.show(
                    messages.legacy("bossbar.reset", "detail" to detail, "percent" to percent),
                    percent / 100.0,
                    BarColor.RED,
                )
            }

            override fun onComplete(restoredUnits: Int, millis: Long) {
                bossBar.hide()
                messages.broadcast(
                    "reset.finished",
                    "count" to restoredUnits,
                    "unit" to reset.activeStrategy().unit,
                    "millis" to millis,
                )
                if (config.match.autoRestart) openLobby() else context.state = GameState.LOBBY
            }

            override fun onFailure(reason: String) {
                bossBar.hide()
                logger.severe("Map reset failed: $reason")
                logger.severe(
                    "The map is NOT restored. Matches are blocked until an administrator " +
                        "fixes this and runs /towers reset.",
                )
                messages.broadcast("reset.failed", "reason" to reason)
                // IDLE refuses joins and match starts, so nobody plays on a
                // half-restored map.
                context.state = GameState.IDLE
            }
        })
        if (!started) context.state = GameState.IDLE
        return started
    }

    /** Admin abort: stop whatever is running and roll the map back. */
    fun abort() {
        val previous = context.state
        if (previous == GameState.RUNNING || previous == GameState.COUNTDOWN) {
            messages.broadcast("match.aborted")
        }
        countdown.cancel(silent = true)
        respawns.cancelAll()
        itemSpawners.stop()
        endTask?.cancel()
        endTask = null

        when (previous) {
            // endMatch() already wrote the result during ENDING; rewriting it
            // here would replace a real win with a draw.
            GameState.RUNNING, GameState.ENDING -> {
                context.state = GameState.ENDING
                beginReset()
            }

            GameState.RESETTING -> Unit
            else -> openLobby()
        }
    }

    /** Writes the match and its stats exactly once, whatever ended it. */
    private fun closeMatchRecord(winner: GameTeam?) {
        if (matchRecordClosed || context.matchId < 0) return
        matchRecordClosed = true
        val result = buildResult(winner)
        matchRepository.closeMatch(context.matchId, result)
        statsRepository.applyMatch(result)
    }

    private var matchRecordClosed: Boolean = true

    private fun buildResult(winner: GameTeam?) = MatchResult(
        startedAt = context.startedAt,
        endedAt = System.currentTimeMillis(),
        winner = winner,
        redPoints = scores.points(GameTeam.RED),
        bluePoints = scores.points(GameTeam.BLUE),
        participants = GameTeam.entries.flatMap { team ->
            registry.roster(team).map { session ->
                MatchResult.Participant(
                    uuid = session.uuid,
                    name = session.name,
                    team = team,
                    points = session.points,
                    kills = session.kills,
                    deaths = session.deaths,
                )
            }
        },
    )

    // ---------------------------------------------------------------- ticking

    /** One-second housekeeping tick; deliberately the plugin's only timer. */
    private fun tick() {
        // The world is briefly unloaded during a swap; nothing may touch the
        // map until it is back.
        if (!arena.isReady) return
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
            bossBar.show(
                messages.legacy("bossbar.time-left", "time" to clock),
                left.toDouble() / limit,
                BarColor.BLUE,
            )
        }
        cullOutOfBounds()
    }

    /** Kills anything that fell out of the sky arena instead of letting it tick. */
    private fun cullOutOfBounds() {
        val world = arena.world ?: return
        val voidY = config.arena.voidY
        for (player in registry.onlineParticipants()) {
            val location: Location = player.location
            if (location.world != world) continue
            if (location.y >= voidY || location.blockZ <= arena.lobbyRegion.maxZ) continue
            // setHealth rather than damage(): spawn protection grants
            // Resistance 127, which would absorb any amount of damage.
            player.health = 0.0
        }
    }

    /**
     * Millisecond timestamps make ids unique and monotonic across restarts;
     * the loop guards against two matches starting inside the same
     * millisecond.
     */
    private fun nextMatchId(): Long {
        var id = System.currentTimeMillis()
        if (id <= lastMatchId) id = lastMatchId + 1
        lastMatchId = id
        return id
    }

    private var lastMatchId: Long = 0L

    private companion object {
        /** Stops a player straddling the scorebox edge from double-scoring. */
        const val SCORE_DEBOUNCE_MS = 1500L
    }
}
