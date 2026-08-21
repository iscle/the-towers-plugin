package dev.iscle.thetowers.platform.legacy

import dev.iscle.thetowers.platform.BlockAdapter
import dev.iscle.thetowers.platform.ChunkAdapter
import dev.iscle.thetowers.platform.ItemAdapter
import dev.iscle.thetowers.platform.PlatformHooks
import dev.iscle.thetowers.platform.PlayerAdapter
import dev.iscle.thetowers.platform.SidebarAdapter
import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.platform.UiAdapter
import org.bukkit.event.Listener

/** Minecraft 1.7.10 through 1.12.2: numeric block ids, no spectator mode. */
class LegacyPlatform : TowersPlatform {

    override val name: String get() = "legacy (1.7-1.12)"

    override val hasModernClient: Boolean get() = false

    override val blocks: BlockAdapter = LegacyBlockAdapter()
    override val items: ItemAdapter = LegacyItemAdapter()
    override val players: PlayerAdapter = LegacyPlayerAdapter()
    override val sidebar: SidebarAdapter = LegacySidebarAdapter()
    override val chunks: ChunkAdapter = LegacyChunkAdapter()
    override val ui: UiAdapter = LegacyUiAdapter()

    override fun versionListeners(hooks: PlatformHooks): List<Listener> =
        listOf(LegacyListeners(hooks))
}
