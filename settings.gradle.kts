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
// All of the gameplay. Compiled against the *oldest* supported API so that it
// physically cannot reach for something a 1.7.10 server does not have.
include("core")
// One implementation of platform-api per Minecraft era.
include("platform-legacy")
include("platform-modern")
// Bootstrap: picks an implementation at runtime and assembles the jar.
include("plugin")
