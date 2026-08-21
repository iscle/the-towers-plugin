package dev.iscle.thetowers.platform.legacy

import dev.iscle.thetowers.platform.ChunkAdapter
import org.bukkit.Chunk

/**
 * Plugin chunk tickets arrived in 1.14.
 *
 * Before that the only lever is a plain load, so the plugin loads the chunk
 * and simply does not unload it again until it is finished with it.
 */
class LegacyChunkAdapter : ChunkAdapter {

    override fun hold(chunk: Chunk) {
        if (!chunk.isLoaded) chunk.load(true)
    }

    override fun release(chunk: Chunk) {
        // Nothing to release: the server's own unload rules take over again.
    }
}
