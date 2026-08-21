package dev.iscle.thetowers

import dev.iscle.thetowers.bootstrap.TowersPluginBase
import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.platform.legacy.LegacyPlatform

/**
 * The Towers for Minecraft 1.7.10 through 1.12.2.
 *
 * Numeric block ids, no spectator mode, no titles or boss bars. See the
 * `platform-legacy` module for what that changes.
 */
class TheTowersLegacyPlugin : TowersPluginBase() {

    override fun createPlatform(): TowersPlatform = LegacyPlatform()

    override val supportedVersions: IntRange get() = 7..12

    override val otherVariant: String get() = "the-towers-modern (for Minecraft 1.13 and newer)"
}
