package dev.iscle.thetowers

import dev.iscle.thetowers.bootstrap.TowersPluginBase
import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.platform.modern.ModernPlatform

/**
 * The Towers for Minecraft 1.13 and newer.
 *
 * Block states, real spectator mode, titles and boss bars. See the
 * `platform-modern` module for what that changes.
 */
class TheTowersModernPlugin : TowersPluginBase() {

    override fun createPlatform(): TowersPlatform = ModernPlatform(this)

    override val supportedVersions: IntRange get() = 13..99

    override val otherVariant: String get() = "the-towers-legacy (for Minecraft 1.7.10 to 1.12.2)"
}
