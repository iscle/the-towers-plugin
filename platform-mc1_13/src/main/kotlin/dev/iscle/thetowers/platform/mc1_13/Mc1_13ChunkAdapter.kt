package dev.iscle.thetowers.platform.mc1_13

import dev.iscle.thetowers.platform.ChunkAdapter
import org.bukkit.Chunk

class Mc1_13ChunkAdapter : ChunkAdapter {
    private val held = HashSet<Pair<Int, Int>>()

    override fun hold(chunk: Chunk) {
        // Leave chunks alone that an admin already keeps loaded.
        if (chunk.isForceLoaded) return
        chunk.isForceLoaded = true
        held += chunk.x to chunk.z
    }

    override fun release(chunk: Chunk) {
        if (held.remove(chunk.x to chunk.z)) chunk.isForceLoaded = false
    }
}
