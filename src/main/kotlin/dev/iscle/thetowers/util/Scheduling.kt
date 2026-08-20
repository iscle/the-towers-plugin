package dev.iscle.thetowers.util

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.Bukkit
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask

/**
 * Thin, typed wrappers around the Bukkit scheduler.
 *
 * Everything the plugin schedules goes through here so that tasks are easy to
 * find, and so that "am I on the main thread?" assertions live in one place.
 */
@SingleIn(AppScope::class)
@Inject
class Scheduler(private val plugin: Plugin) {

    val isPrimaryThread: Boolean get() = Bukkit.isPrimaryThread()

    fun sync(action: () -> Unit): BukkitTask =
        Bukkit.getScheduler().runTask(plugin, Runnable(action))

    fun syncLater(delayTicks: Long, action: () -> Unit): BukkitTask =
        Bukkit.getScheduler().runTaskLater(plugin, Runnable(action), delayTicks)

    fun syncTimer(delayTicks: Long, periodTicks: Long, action: () -> Unit): BukkitTask =
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable(action), delayTicks, periodTicks)

    fun async(action: () -> Unit): BukkitTask =
        Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable(action))

    /** Runs [action] on the main thread, immediately if we are already there. */
    fun ensureSync(action: () -> Unit) {
        if (isPrimaryThread) action() else sync(action)
    }

    fun requireSync() {
        check(isPrimaryThread) { "This call must happen on the server main thread" }
    }
}
