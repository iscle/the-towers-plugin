package dev.iscle.thetowers.platform.mc1_7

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
class Mc1_7Platform : TowersPlatform {

    override val name: String get() = "Minecraft 1.7.10-1.12.2"

    override val hasModernClient: Boolean get() = false

    override val blocks: BlockAdapter = Mc1_7BlockAdapter()
    override val items: ItemAdapter = Mc1_7ItemAdapter()
    override val players: PlayerAdapter = Mc1_7PlayerAdapter()
    override val sidebar: SidebarAdapter = Mc1_7SidebarAdapter()
    override val chunks: ChunkAdapter = Mc1_7ChunkAdapter()
    override val ui: UiAdapter = Mc1_7UiAdapter()

    override fun versionListeners(hooks: PlatformHooks): List<Listener> =
        listOf(Mc1_7Listeners(hooks))
}
