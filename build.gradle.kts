import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    kotlin("jvm") version "2.3.21" apply false
    id("com.gradleup.shadow") version "9.6.1" apply false
}

// Minecraft 1.13 replaced numeric block ids, so there is one jar for each side of
// that change. The shared code is compiled against the oldest API.

val pluginVersion = "2.1.0"

group = "dev.iscle"
version = pluginVersion

val mc1_7Api = "org.spigotmc:spigot-api:1.7.10-R0.1-SNAPSHOT"
val mc1_13Api = "org.spigotmc:spigot-api:1.21.4-R0.1-SNAPSHOT"

extra["mc1_7Api"] = mc1_7Api
extra["mc1_13Api"] = mc1_13Api

data class Variant(
    val project: String,
    val jarSuffix: String,
    /** Minecraft versions to check the jar against. */
    val minecraftVersions: List<String>,
)

val variants = listOf(
    Variant(":plugin-mc1_7", "mc1.7.10-1.12.2", listOf("1.7.10", "1.8.8", "1.12.2")),
    Variant(":plugin-mc1_13", "mc1.13+", listOf("1.13.2", "1.16.5", "1.20.4", "1.21.1", "1.21.4", "1.21.11")),
)

fun jarNameFor(variant: Variant) = "the-towers-$pluginVersion-${variant.jarSuffix}.jar"

// Spigot no longer hosts the 1.7.10 API, and the mirror's POM has a missing
// parent, so that jar is fetched without its metadata.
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

    // 1.7.10 servers run on Java 8.
    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        jvmToolchain(21)
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8)
            freeCompilerArgs.add("-Xjdk-release=1.8")
        }
    }

    tasks.withType<JavaCompile>().configureEach { options.release.set(8) }
    tasks.withType<Test>().configureEach { useJUnitPlatform() }

    plugins.withId("com.gradleup.shadow") {
        tasks.named<ProcessResources>("processResources") {
            filesMatching("plugin.yml") { expand("version" to project.version) }
        }

        tasks.named<ShadowJar>("shadowJar") {
            destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
            val variant = rootProject.extra["variants"]
                .let { @Suppress("UNCHECKED_CAST") (it as List<Variant>) }
                .single { it.project == this@subprojects.path }
            archiveFileName.set(jarNameFor(variant))

            // sqlite-jdbc bundles around 25 platforms, so keep the common ones.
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

extra["variants"] = variants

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

repositories { towersRepositories() }

val apiJars = variants.flatMap { it.minecraftVersions }.associateWith { version ->
    val configuration = configurations.create("apiJar_${version.replace('.', '_')}") { asApiJar() }
    dependencies.add(configuration.name, "org.spigotmc:spigot-api:$version-R0.1-SNAPSHOT")
    configuration
}

// Compiling against the old API doesn't catch calls that were removed later, so
// check each finished jar against a range of the versions it supports.
val javap = project(":core").let { core ->
    core.extensions.getByType<JavaToolchainService>()
        .launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) }
        .map { it.metadata.installationPath.file("bin/javap").asFile.path }
}

val verifyApiCompatibility = tasks.register("verifyApiCompatibility") {
    group = "verification"
    description = "Checks each shipped jar only uses Bukkit API that exists on the versions it targets."
    dependsOn(variants.map { "${it.project}:shadowJar" })

    doLast {
        val libs = rootProject.layout.buildDirectory.dir("libs").get().asFile
        for (variant in variants) {
            val pluginJar = File(libs, jarNameFor(variant))
            require(pluginJar.isFile) { "missing plugin jar: $pluginJar" }
            for (version in variant.minecraftVersions) {
                val result = providers.exec {
                    commandLine(
                        "python3", "tools/verify-api.py",
                        apiJars.getValue(version).singleFile.path, "Minecraft $version", pluginJar.path,
                    )
                    environment("JAVAP", javap.get())
                    isIgnoreExitValue = true
                }
                logger.lifecycle(result.standardOutput.asText.get().trim())
                if (result.result.get().exitValue != 0) {
                    throw GradleException(
                        "API check failed against Minecraft $version\n" + result.standardError.asText.get(),
                    )
                }
            }
        }
    }
}

tasks.register("checkAll") {
    group = "verification"
    description = "Runs every module's checks plus the cross-version API verification."
    dependsOn(subprojects.map { "${it.path}:check" })
    dependsOn(verifyApiCompatibility)
}

// The jars go in the root build directory, which the subprojects don't clean.
tasks.register<Delete>("clean") {
    group = "build"
    delete(rootProject.layout.buildDirectory)
}
