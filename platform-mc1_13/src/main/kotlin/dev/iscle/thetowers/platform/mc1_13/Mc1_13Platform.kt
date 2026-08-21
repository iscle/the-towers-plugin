package dev.iscle.thetowers.platform.mc1_13

import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.ChunkAdapter
import dev.iscle.thetowers.platform.ItemAdapter
import dev.iscle.thetowers.platform.PlatformHooks
import dev.iscle.thetowers.platform.PlayerAdapter
import dev.iscle.thetowers.platform.SidebarAdapter
import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.platform.UiAdapter
import org.bukkit.Chunk
import org.bukkit.event.Listener
import org.bukkit.plugin.Plugin

/** Minecraft 1.13 and later. */
class Mc1_13Platform(private val plugin: Plugin) : TowersPlatform {

    override val name: String get() = "Minecraft 1.13+"

    override val hasModernClient: Boolean get() = true

    override val blocks: BlockAdapter = Mc1_13BlockAdapter()
    override val items: ItemAdapter = Mc1_13ItemAdapter()
    override val players: PlayerAdapter = Mc1_13PlayerAdapter()
    override val sidebar: SidebarAdapter = Mc1_13SidebarAdapter()
    override val ui: UiAdapter = Mc1_13UiAdapter(plugin)

    override val chunks: ChunkAdapter = object : ChunkAdapter {
        override fun hold(chunk: Chunk) {
            chunk.addPluginChunkTicket(plugin)
        }

        override fun release(chunk: Chunk) {
            chunk.removePluginChunkTicket(plugin)
        }
    }

    override fun versionListeners(hooks: PlatformHooks): List<Listener> =
        listOf(Mc1_13Listeners(hooks))
}
