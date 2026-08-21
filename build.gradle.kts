import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    kotlin("jvm") version "2.3.21" apply false
    id("com.gradleup.shadow") version "9.6.1" apply false
}

// ---------------------------------------------------------------------------
//  The Towers ships one jar per Minecraft era.
//
//  1.13 - the "flattening" - replaced numeric block ids with block states, so
//  there is no single Bukkit API a plugin can compile against. Rather than
//  branch at runtime, each jar contains exactly one platform implementation:
//
//    platform-api      contracts, compiled against the oldest API
//    core              gameplay + resources, compiled against the oldest API
//    platform-legacy   1.7.10 - 1.12.2  (numeric ids, no spectator mode)
//    platform-modern   1.13+            (BlockData, boss bars, titles)
//    plugin-legacy     -> the-towers-legacy-<version>.jar
//    plugin-modern     -> the-towers-modern-<version>.jar
//
//  Compiling core against the oldest API is the enforcement mechanism: a
//  modern-only call simply will not compile there.
// ---------------------------------------------------------------------------

val pluginVersion = "2.0.0"

group = "dev.iscle"
version = pluginVersion

val legacyApi = "org.spigotmc:spigot-api:1.7.10-R0.1-SNAPSHOT"
val modernApi = "org.spigotmc:spigot-api:1.21.4-R0.1-SNAPSHOT"

extra["legacyApi"] = legacyApi
extra["modernApi"] = modernApi

/**
 * The 1.7.10 API is no longer served by the official repositories, and the
 * surviving mirror's POM points at a parent that was never published - so the
 * jar is fetched as a bare artifact with no metadata, which is all a
 * compileOnly dependency needs. `mavenLocal()` is checked first, so a
 * `BuildTools.jar --rev 1.7.10` install takes precedence.
 */
fun RepositoryHandler.towersRepositories() {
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

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")

    group = rootProject.group
    version = rootProject.version

    repositories { towersRepositories() }

    // Java 8 is the floor: it is what 1.7.10 servers realistically run on, and
    // Kotlin cannot target anything older.
    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        jvmToolchain(21)
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8)
            freeCompilerArgs.add("-Xjdk-release=1.8")
        }
    }

    tasks.withType<JavaCompile>().configureEach { options.release.set(8) }
    tasks.withType<Test>().configureEach { useJUnitPlatform() }

    // Shared packaging for the two shipping jars.
    plugins.withId("com.gradleup.shadow") {
        tasks.named<ProcessResources>("processResources") {
            filesMatching("plugin.yml") { expand("version" to project.version) }
        }

        tasks.named<ShadowJar>("shadowJar") {
            archiveClassifier.set("")
            destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))

            // sqlite-jdbc ships a native library for ~25 platform triples;
            // keep only the ones a Minecraft server realistically runs on.
            val keptNatives = listOf(
                "org/sqlite/native/Linux/x86_64/",
                "org/sqlite/native/Linux/aarch64/",
                "org/sqlite/native/Linux-Musl/x86_64/",
                "org/sqlite/native/Linux-Musl/aarch64/",
                "org/sqlite/native/Mac/x86_64/",
                "org/sqlite/native/Mac/aarch64/",
                "org/sqlite/native/Windows/x86_64/",
                "org/sqlite/native/Windows/aarch64/",
            )
            exclude { element ->
                val path = element.relativePath.pathString
                path.startsWith("org/sqlite/native/") &&
                    !element.isDirectory &&
                    keptNatives.none { path.startsWith(it) }
            }

            val shadeBase = "dev.iscle.thetowers.libs"
            relocate("kotlin", "$shadeBase.kotlin")
            relocate("org.intellij", "$shadeBase.intellij")
            relocate("org.jetbrains.annotations", "$shadeBase.jetbrains.annotations")
            mergeServiceFiles()
            exclude(
                "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA",
                "META-INF/maven/**", "META-INF/*.kotlin_module",
            )
        }

        tasks.named("build") { dependsOn(tasks.named("shadowJar")) }
    }
}

// ---------------------------------------------------------------------------
//  Cross-version verification
//
//  Compiling `core` against the 1.7.10 API proves it never calls anything a
//  1.7.10 server lacks. Nothing proves the reverse - a method that existed in
//  1.7.10 and was later removed would compile fine and then fail at runtime on
//  a modern server - and `core` ships in *both* jars, so every Bukkit symbol
//  it references is checked against both APIs.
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

val legacyApiFiles: Configuration = configurations.create("legacyApiFiles") { asApiJar() }
val modernApiFiles: Configuration = configurations.create("modernApiFiles") { asApiJar() }

repositories { towersRepositories() }

dependencies {
    legacyApiFiles(legacyApi)
    modernApiFiles(modernApi)
}

/**
 * Checks the *shipped jars*, not just the class directories.
 *
 * Each jar is inspected against the API of the era it targets, which covers
 * everything it contains - core, the bundled platform and the bootstrap - in
 * one pass. Since `core` ships in both jars, this also proves it satisfies
 * both APIs.
 */
val verifyApiCompatibility = tasks.register("verifyApiCompatibility") {
    group = "verification"
    description = "Checks each shipped jar only uses Bukkit API that exists on the versions it targets."
    dependsOn(":plugin-legacy:shadowJar", ":plugin-modern:shadowJar")

    doLast {
        fun check(apiJar: File, label: String, pluginJar: File) {
            require(pluginJar.isFile) { "missing plugin jar: $pluginJar" }
            val result = providers.exec {
                commandLine(
                    "python3", "tools/verify-api.py",
                    apiJar.absolutePath, label, pluginJar.absolutePath,
                )
                isIgnoreExitValue = true
            }
            logger.lifecycle(result.standardOutput.asText.get().trim())
            if (result.result.get().exitValue != 0) {
                throw GradleException("API compatibility check failed against $label")
            }
        }
        val libs = rootProject.layout.buildDirectory.dir("libs").get().asFile
        check(legacyApiFiles.singleFile, "Minecraft 1.7.10", File(libs, "the-towers-legacy-$version.jar"))
        check(modernApiFiles.singleFile, "Minecraft 1.21.4", File(libs, "the-towers-modern-$version.jar"))
    }
}

tasks.register("checkAll") {
    group = "verification"
    description = "Runs every module's checks plus the cross-version API verification."
    dependsOn(subprojects.map { "${it.path}:check" })
    dependsOn(verifyApiCompatibility)
}
