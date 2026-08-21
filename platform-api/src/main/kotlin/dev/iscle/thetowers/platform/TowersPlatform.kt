package dev.iscle.thetowers.platform

import org.bukkit.event.Listener

/**
 * Everything The Towers needs that Minecraft changed between 1.7.10 and 1.21.
 *
 * The gameplay in `core` is written against this interface and compiled
 * against the *oldest* supported Bukkit API, so a call that only exists on
 * modern servers cannot leak into it by accident. One implementation is
 * chosen at startup from the server version and nothing else in the plugin
 * ever branches on it.
 */
interface TowersPlatform {

    /** Human-readable name for logs, e.g. "legacy (1.7-1.12)". */
    val name: String

    /** True when the server supports real spectator mode, titles and boss bars. */
    val hasModernClient: Boolean

    val blocks: BlockAdapter
    val items: ItemAdapter
    val players: PlayerAdapter
    val sidebar: SidebarAdapter
    val chunks: ChunkAdapter
    val ui: UiAdapter

    /**
     * Listeners for events that only exist on this platform.
     *
     * `EntityPickupItemEvent` and `BlockExplodeEvent` do not exist on 1.7.10;
     * `PlayerPickupItemEvent` does not exist on 1.21. Each implementation
     * registers whichever of those its API actually has.
     */
    fun versionListeners(hooks: PlatformHooks): List<Listener>
}
