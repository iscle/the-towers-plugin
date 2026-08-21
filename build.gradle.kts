import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    kotlin("jvm") version "2.3.21" apply false
    id("com.gradleup.shadow") version "9.6.1" apply false
}

// ---------------------------------------------------------------------------
//  The Towers is built once and runs on Minecraft 1.7.10 through 1.21.
//
//  That range spans the 1.13 "flattening", so there is no single Bukkit API a
//  plugin can compile against. Instead:
//
//    platform-api      contracts, compiled against the oldest API
//    core              gameplay, compiled against the oldest API
//    platform-legacy   1.7.10 - 1.12.2  (numeric block ids, no spectator mode)
//    platform-modern   1.13+            (BlockData, boss bars, titles)
//    plugin            picks one at runtime and shades everything together
//
//  Compiling core against the oldest API is the enforcement mechanism: a
//  modern-only call simply will not compile there.
// ---------------------------------------------------------------------------

val legacyApi = "org.spigotmc:spigot-api:1.7.10-R0.1-SNAPSHOT"
val modernApi = "org.spigotmc:spigot-api:1.21.4-R0.1-SNAPSHOT"

extra["legacyApi"] = legacyApi
extra["modernApi"] = modernApi

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")

    group = "dev.iscle"
    version = "2.0.0"

    repositories {
        // Checked first, so `BuildTools.jar --rev 1.7.10` output wins if you
        // have built the API yourself.
        mavenLocal {
            content { includeVersionByRegex("org\\.spigotmc", "spigot-api", "1\\.7\\..*") }
        }
        mavenCentral()
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")

        // The 1.7.10 API is no longer served by the official repositories.
        // This mirror still carries the jar, but its POM points at a parent
        // that was never published - so the jar is fetched as a bare artifact
        // with no metadata at all, which is all a compileOnly dependency
        // needs.
        ivy {
            url = uri("https://maven.elmakers.com/repository/")
            patternLayout {
                artifact("[organisation]/[module]/[revision]/[module]-[revision].[ext]")
                setM2compatible(true)
            }
            metadataSources { artifact() }
            content { includeVersionByRegex("org\\.spigotmc", "spigot-api", "1\\.7\\..*") }
        }
    }

    // Java 8 is the floor: it is what 1.7.10 servers realistically run on, and
    // Kotlin cannot target anything older.
    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        jvmToolchain(21)
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8)
            freeCompilerArgs.add("-Xjdk-release=1.8")
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.release.set(8)
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }
}

// ---------------------------------------------------------------------------
//  Cross-version verification
//
//  Compiling `core` against the 1.7.10 API proves it never calls anything a
//  1.7.10 server lacks. Nothing proves the reverse - a method that existed in
//  1.7.10 and was later removed would compile fine and then fail at runtime on
//  a modern server - so every Bukkit symbol the version-agnostic modules
//  reference is checked against both APIs.
// ---------------------------------------------------------------------------
fun Configuration.asApiJar() {
    isTransitive = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, Usage.JAVA_API))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category::class.java, Category.LIBRARY))
        attribute(
            LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE,
            objects.named(LibraryElements::class.java, LibraryElements.JAR),
        )
        attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 8)
    }
}

val legacyApiFiles: Configuration by configurations.creating { asApiJar() }
val modernApiFiles: Configuration by configurations.creating { asApiJar() }

repositories {
    mavenLocal { content { includeVersionByRegex("org\\.spigotmc", "spigot-api", "1\\.7\\..*") } }
    mavenCentral()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    ivy {
        url = uri("https://maven.elmakers.com/repository/")
        patternLayout {
            artifact("[organisation]/[module]/[revision]/[module]-[revision].[ext]")
            setM2compatible(true)
        }
        metadataSources { artifact() }
        content { includeVersionByRegex("org\\.spigotmc", "spigot-api", "1\\.7\\..*") }
    }
}

dependencies {
    legacyApiFiles(legacyApi)
    modernApiFiles(modernApi)
}

val versionAgnosticClasses = listOf(
    "core/build/classes/kotlin/main",
    "platform-api/build/classes/kotlin/main",
    "plugin/build/classes/kotlin/main",
)

val verifyApiCompatibility by tasks.registering {
    group = "verification"
    description = "Checks that the version-agnostic modules only use Bukkit API present in 1.7.10 AND 1.21."
    dependsOn(":core:classes", ":platform-api:classes", ":plugin:classes")

    doLast {
        fun check(jar: File, label: String) {
            val result = providers.exec {
                commandLine(
                    listOf("python3", "tools/verify-api.py", jar.absolutePath, label) + versionAgnosticClasses,
                )
                isIgnoreExitValue = true
            }
            logger.lifecycle(result.standardOutput.asText.get().trim())
            if (result.result.get().exitValue != 0) {
                throw GradleException("API compatibility check failed against $label")
            }
        }
        check(legacyApiFiles.singleFile, "Minecraft 1.7.10")
        check(modernApiFiles.singleFile, "Minecraft 1.21.4")
    }
}

tasks.register("checkAll") {
    group = "verification"
    dependsOn(subprojects.map { "${it.path}:check" })
    dependsOn(verifyApiCompatibility)
}
