package dev.iscle.thetowers.game

import dev.iscle.thetowers.ui.BossBarService
import dev.iscle.thetowers.ui.Messages
import dev.iscle.thetowers.util.Scheduler
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.title.Title
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.boss.BarColor
import org.bukkit.scheduler.BukkitTask
import java.time.Duration

/**
 * Pre-match countdown.
 *
 * Replaces the map's `/say 5 4 3 2 1` command-block chain with a title, a
 * boss bar and a rising ping - and, unlike the original, it can be cancelled
 * the instant a team un-readies.
 */
@SingleIn(AppScope::class)
@Inject
class CountdownService(
    private val messages: Messages,
    private val bossBar: BossBarService,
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
        bossBar.show(
            messages.legacy("bossbar.countdown", "seconds" to secondsLeft),
            secondsLeft.toDouble() / total.coerceAtLeast(1),
            BarColor.YELLOW,
        )
        if (secondsLeft > 5) return
        val audience = messages.all()
        audience.showTitle(
            Title.title(
                Component.text(secondsLeft.toString(), NamedTextColor.YELLOW),
                Component.empty(),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(200)),
            ),
        )
        audience.playSound(
            Sound.sound(
                Key.key("block.note_block.pling"),
                Sound.Source.MASTER,
                1f,
                if (secondsLeft <= 1) 2f else 1f,
            ),
        )
    }

    fun cancel(silent: Boolean = false) {
        task?.cancel()
        task = null
        bossBar.hide()
        if (!silent) messages.broadcast("countdown.cancelled")
    }
}
