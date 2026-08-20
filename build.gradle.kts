plugins {
    kotlin("jvm") version "2.3.21"
    // Compile-time dependency injection: the whole object graph is validated
    // by the Kotlin compiler, so a missing binding is a build failure rather
    // than a server crash on startup.
    id("dev.zacsweers.metro") version "1.4.2"
    id("com.gradleup.shadow") version "9.6.1"
}

group = "dev.iscle"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://oss.sonatype.org/content/repositories/snapshots")
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:1.21.4-R0.1-SNAPSHOT")
    // Spigot/Paper 1.17+ already export SLF4J; shading it would clash.
    compileOnly("org.slf4j:slf4j-api:2.0.16")

    implementation("org.jetbrains.kotlin:kotlin-stdlib")
    implementation("net.kyori:adventure-platform-bukkit:4.3.4")
    implementation("net.kyori:adventure-text-minimessage:4.17.0")
    implementation("com.zaxxer:HikariCP:6.2.1") {
        exclude(group = "org.slf4j")
    }
    implementation("org.xerial:sqlite-jdbc:3.47.1.0")

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(21)
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.shadowJar {
    archiveClassifier.set("")
    minimize {
        exclude(dependency("org.xerial:sqlite-jdbc:.*"))
        exclude(dependency("com.zaxxer:HikariCP:.*"))
        exclude(dependency("net.kyori:.*:.*"))
        exclude(dependency("dev.zacsweers.metro:.*:.*"))
    }

    // sqlite-jdbc ships a native library for ~25 platform triples; keep only
    // the ones a Minecraft server realistically runs on. This is the single
    // biggest contributor to the jar size.
    val keptNatives = listOf(
        "org/sqlite/native/Linux/x86_64/**",
        "org/sqlite/native/Linux/aarch64/**",
        "org/sqlite/native/Linux-Musl/x86_64/**",
        "org/sqlite/native/Linux-Musl/aarch64/**",
        "org/sqlite/native/Mac/x86_64/**",
        "org/sqlite/native/Mac/aarch64/**",
        "org/sqlite/native/Windows/x86_64/**",
        "org/sqlite/native/Windows/aarch64/**",
    )
    exclude { element ->
        val path = element.relativePath.pathString
        path.startsWith("org/sqlite/native/") &&
            !element.isDirectory &&
            keptNatives.none { pattern ->
                val prefix = pattern.removeSuffix("**")
                path.startsWith(prefix)
            }
    }

    val shadeBase = "dev.iscle.thetowers.libs"
    relocate("net.kyori", "$shadeBase.kyori")
    relocate("dev.zacsweers.metro", "$shadeBase.metro")
    relocate("com.zaxxer.hikari", "$shadeBase.hikari")
    relocate("kotlin", "$shadeBase.kotlin")
    relocate("org.intellij", "$shadeBase.intellij")
    relocate("org.jetbrains.annotations", "$shadeBase.jetbrains.annotations")
    mergeServiceFiles()
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/maven/**")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.test {
    useJUnitPlatform()
}
