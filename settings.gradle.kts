pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "the-towers"

include("platform-api")
include("core")
include("platform-mc1_7")
include("platform-mc1_13")
include("plugin-mc1_7")
include("plugin-mc1_13")
