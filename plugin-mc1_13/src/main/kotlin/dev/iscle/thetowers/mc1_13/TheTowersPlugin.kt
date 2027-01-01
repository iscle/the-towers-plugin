package dev.iscle.thetowers.mc1_13

import dev.iscle.thetowers.bootstrap.TowersPluginBase
import dev.iscle.thetowers.platform.TowersPlatform
import dev.iscle.thetowers.platform.mc1_13.Mc1_13Platform

class TheTowersPlugin : TowersPluginBase() {
    override fun createPlatform(): TowersPlatform = Mc1_13Platform(this)

    override val supportedVersions: IntRange get() = 13..99

    override val supportedVersionsLabel: String get() = "1.13 and newer"

    override val otherVariant: String get() = "the-towers-<version>-mc1.7.10-1.12.2.jar"
}
