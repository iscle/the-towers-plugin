package dev.iscle.thetowers.platform

import org.bukkit.event.Listener

/** Everything that differs between Minecraft versions. */
interface TowersPlatform {
    val name: String

    val hasModernClient: Boolean

    val blocks: BlockAdapter
    val items: ItemAdapter
    val players: PlayerAdapter
    val sidebar: SidebarAdapter
    val chunks: ChunkAdapter
    val ui: UiAdapter

    fun versionListeners(hooks: PlatformHooks): List<Listener>
}
