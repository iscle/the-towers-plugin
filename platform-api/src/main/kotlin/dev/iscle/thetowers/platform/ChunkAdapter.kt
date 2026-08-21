package dev.iscle.thetowers.platform

import org.bukkit.Chunk

/**
 * Keeping chunks loaded while the plugin scans them.
 *
 * Plugin chunk tickets arrived in 1.14; before that the only option is a plain
 * `load()` and hoping nothing unloads it in between.
 */
interface ChunkAdapter {
    fun hold(chunk: Chunk)
    fun release(chunk: Chunk)
}
