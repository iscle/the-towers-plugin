package dev.iscle.thetowers.platform.mc1_7

import dev.iscle.thetowers.platform.ChunkAdapter
import org.bukkit.Chunk

class Mc1_7ChunkAdapter : ChunkAdapter {
    override fun hold(chunk: Chunk) {
        if (!chunk.isLoaded) chunk.load(true)
    }

    override fun release(chunk: Chunk) {
    }
}
