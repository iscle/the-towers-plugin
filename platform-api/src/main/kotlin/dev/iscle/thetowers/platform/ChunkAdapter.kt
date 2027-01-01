package dev.iscle.thetowers.platform

import org.bukkit.Chunk

/** Keeps chunks loaded while the plugin scans them. */
interface ChunkAdapter {
    fun hold(chunk: Chunk)
    fun release(chunk: Chunk)
}
