package dev.iscle.thetowers.platform.modern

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
class ModernPlatform(private val plugin: Plugin) : TowersPlatform {

    override val name: String get() = "modern (1.13+)"

    override val hasModernClient: Boolean get() = true

    override val blocks: BlockAdapter = ModernBlockAdapter()
    override val items: ItemAdapter = ModernItemAdapter()
    override val players: PlayerAdapter = ModernPlayerAdapter()
    override val sidebar: SidebarAdapter = ModernSidebarAdapter()
    override val ui: UiAdapter = ModernUiAdapter(plugin)

    override val chunks: ChunkAdapter = object : ChunkAdapter {
        override fun hold(chunk: Chunk) {
            chunk.addPluginChunkTicket(plugin)
        }

        override fun release(chunk: Chunk) {
            chunk.removePluginChunkTicket(plugin)
        }
    }

    override fun versionListeners(hooks: PlatformHooks): List<Listener> =
        listOf(ModernListeners(hooks))
}
