package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.config.TowersConfig
import org.bukkit.plugin.Plugin
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.logging.Logger
import kotlin.io.path.name

/** Keeps an untouched copy of the map in `plugins/TheTowers/template`. */
class WorldTemplateService(
    private val config: TowersConfig,
    private val logger: Logger,
    plugin: Plugin,
) {
    val templateDir: File = File(File(plugin.dataFolder, "template"), config.worldName)

    private val completeMarker: File get() = File(templateDir, ".complete")

    val exists: Boolean get() = File(templateDir, "region").isDirectory && completeMarker.isFile

    fun capture(source: File): Boolean {
        if (!source.isDirectory) {
            logger.severe("Cannot capture template: '${source.absolutePath}' is not a directory")
            return false
        }
        // Copy to a staging folder first so a failure never leaves a broken template.
        val staging = File(templateDir.parentFile, "${templateDir.name}.staging")
        return runCatching {
            if (staging.exists()) staging.deleteRecursively()
            staging.mkdirs()
            copyTree(source.toPath(), staging.toPath())
            check(File(staging, "region").isDirectory) { "the copied world has no region folder" }
            File(staging, ".complete").writeText(System.currentTimeMillis().toString())

            if (templateDir.exists()) {
                val old = File(templateDir.parentFile, "${templateDir.name}.old")
                if (old.exists()) old.deleteRecursively()
                check(templateDir.renameTo(old)) { "could not move the previous template aside" }
                if (!staging.renameTo(templateDir)) {
                    old.renameTo(templateDir)
                    error("could not move the new template into place")
                }
                old.deleteRecursively()
            } else {
                check(staging.renameTo(templateDir)) { "could not move the new template into place" }
            }
            logger.info("Captured pristine world template at ${templateDir.absolutePath}")
            true
        }.getOrElse {
            logger.severe("Failed to capture world template: ${it.message}")
            staging.deleteRecursively()
            false
        }
    }

    fun restoreRegions(target: File, regions: Set<RegionKey>?): Int {
        check(exists) { "the pristine template is missing or incomplete" }
        var written = 0
        for (folder in REGION_FOLDERS) {
            val sourceDir = File(templateDir, folder)
            if (!sourceDir.isDirectory) continue
            val targetDir = File(target, folder)
            targetDir.mkdirs()

            val wanted = sourceDir.listFiles { file -> file.isFile && file.name.endsWith(".mca") }.orEmpty()
            for (file in wanted) {
                val key = RegionKey.parse(file.name) ?: continue
                if (regions != null && key !in regions) continue
                Files.copy(
                    file.toPath(),
                    File(targetDir, file.name).toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
                written++
            }

            val live = targetDir.listFiles { file -> file.isFile && file.name.endsWith(".mca") }.orEmpty()
            for (file in live) {
                val key = RegionKey.parse(file.name) ?: continue
                if (regions != null && key !in regions) continue
                // Regions created during the match aren't in the template.
                if (!File(sourceDir, file.name).exists()) {
                    file.delete()
                    written++
                }
            }
        }
        if (config.reset.swapRestoreLevelDat) {
            val levelDat = File(templateDir, "level.dat")
            if (levelDat.isFile) {
                Files.copy(
                    levelDat.toPath(),
                    File(target, "level.dat").toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
                written++
            }
        }
        return written
    }

    private fun copyTree(source: Path, target: Path) {
        val excludes = config.reset.templateExcludes
        Files.walk(source).use { stream ->
            stream.forEach { path ->
                val relative = source.relativize(path)
                if (relative.toString().isEmpty() || relative.any { it.name in excludes }) return@forEach
                val destination = target.resolve(relative.toString())
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination)
                } else {
                    Files.createDirectories(destination.parent)
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING)
                }
            }
        }
    }

    private companion object {
        val REGION_FOLDERS = listOf("region", "entities", "poi")
    }
}

/** Coordinates of an `r.<x>.<z>.mca` file. */
data class RegionKey(val x: Int, val z: Int) {
    val fileName: String get() = "r.$x.$z.mca"

    companion object {
        private val PATTERN = Regex("""r\.(-?\d+)\.(-?\d+)\.mca""")

        fun parse(fileName: String): RegionKey? {
            val match = PATTERN.matchEntire(fileName) ?: return null
            return RegionKey(match.groupValues[1].toInt(), match.groupValues[2].toInt())
        }

        fun ofBlock(x: Int, z: Int): RegionKey = RegionKey(x shr 9, z shr 9)
    }
}
