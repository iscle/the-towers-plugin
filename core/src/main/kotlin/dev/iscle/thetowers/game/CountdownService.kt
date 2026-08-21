package dev.iscle.thetowers.game

import dev.iscle.thetowers.platform.UiAdapter
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.util.Scheduler
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask

/**
 * Pre-match countdown.
 *
 * Replaces the map's `/say 5 4 3 2 1` command-block chain and, unlike the
 * original, cancels the instant a team un-readies.
 */
class CountdownService(
    private val messages: Messages,
    private val ui: UiAdapter,
    private val sounds: SoundPlayer,
    private val scheduler: Scheduler,
) {
    private var task: BukkitTask? = null
    private var remaining: Int = 0
    private var total: Int = 0

    val isRunning: Boolean get() = task != null

    fun start(seconds: Int, onFinish: () -> Unit) {
        cancel(silent = true)
        total = seconds
        remaining = seconds
        messages.broadcast("countdown.started", "seconds" to seconds)

        task = scheduler.syncTimer(0L, 20L) {
            if (remaining <= 0) {
                cancel(silent = true)
                onFinish()
                return@syncTimer
            }
            tick(remaining)
            remaining--
        }
    }

    private fun tick(secondsLeft: Int) {
        val players: Collection<Player> = Bukkit.getOnlinePlayers().toList()
        ui.showProgress(
            players,
            messages.raw("bossbar.countdown", "seconds" to secondsLeft),
            secondsLeft.toDouble() / total.coerceAtLeast(1),
            UiAdapter.ProgressStyle.WARNING,
        )
        if (secondsLeft > 5) return
        val label = "§e§l$secondsLeft"
        for (player in players) {
            ui.title(player, label, "", 0, 20, 5)
            sounds.play(player, if (secondsLeft <= 1) 2.0f else 1.0f)
        }
    }

    fun cancel(silent: Boolean = false) {
        task?.cancel()
        task = null
        ui.hideProgress()
        if (!silent) messages.broadcast("countdown.cancelled")
    }
}

/**
 * Plays the countdown ping.
 *
 * [Sound] is an enum whose constants were renamed wholesale in 1.9, so the
 * name is resolved once by trying the known spellings rather than referencing
 * a constant that only exists on one side of that split.
 */
class SoundPlayer {

    private val sound: Sound? = CANDIDATES.firstNotNullOfOrNull { name ->
        runCatching { Sound.valueOf(name) }.getOrNull()
    }

    fun play(player: Player, pitch: Float) {
        val effect = sound ?: return
        player.playSound(player.location, effect, 1.0f, pitch)
    }

    private companion object {
        val CANDIDATES = listOf("BLOCK_NOTE_BLOCK_PLING", "BLOCK_NOTE_PLING", "NOTE_PLING")
    }
}
