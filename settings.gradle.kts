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

// Version-agnostic contracts every module agrees on.
include("platform-api")
// All of the gameplay, plus config.yml and messages.yml. Compiled against the
// *oldest* supported API so that it physically cannot reach for something a
// 1.7.10 server does not have.
include("core")
// One implementation of platform-api per Minecraft era. Named after the
// version each one starts at: mc1_7 covers 1.7.10 - 1.12.2, mc1_13 covers
// 1.13 and everything after it.
include("platform-mc1_7")
include("platform-mc1_13")
// One shaded jar per era. Each contains exactly one platform, so there is no
// runtime branching and no dead code in either.
include("plugin-mc1_7")
include("plugin-mc1_13")
