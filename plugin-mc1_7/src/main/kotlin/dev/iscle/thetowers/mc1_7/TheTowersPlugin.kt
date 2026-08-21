package dev.iscle.thetowers.mc1_7

import dev.iscle.thetowers.bootstrap.TowersPluginBase
import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.platform.mc1_7.Mc1_7Platform

/**
 * The Towers for Minecraft 1.7.10 through 1.12.2.
 *
 * Numeric block ids, no spectator mode, no titles or boss bars. See the
 * `platform-mc1_7` module for what that changes.
 */
class TheTowersPlugin : TowersPluginBase() {

    override fun createPlatform(): TowersPlatform = Mc1_7Platform()

    override val supportedVersions: IntRange get() = 7..12

    override val supportedVersionsLabel: String get() = "1.7.10 - 1.12.2"

    override val otherVariant: String get() = "the-towers-<version>-mc1.13+.jar"
}
