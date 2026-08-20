package dev.iscle.thetowers.arena.reset

import dev.iscle.thetowers.config.TowersConfig
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import org.bukkit.plugin.Plugin
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.logging.Logger
import kotlin.io.path.name

/**
 * Keeps a pristine copy of the map on disk and puts pieces of it back.
 *
 * This is what makes a reset provably identical to the original: the bytes
 * that get written back are the same bytes the map author shipped, not a
 * reconstruction of them.
 */
@SingleIn(AppScope::class)
@Inject
class WorldTemplateService(
    private val config: TowersConfig,
    private val logger: Logger,
    plugin: Plugin,
) {
    /** `plugins/TheTowers/template/<worldName>/` */
    val templateDir: File = File(File(plugin.dataFolder, "template"), config.worldName)

    /** Marker written last, so a half-finished capture is never mistaken for a good one. */
    private val completeMarker: File get() = File(templateDir, ".complete")

    val exists: Boolean get() = File(templateDir, "region").isDirectory && completeMarker.isFile

    /**
     * Copies the live world folder into the template.
     *
     * Must only be run while the map is pristine, which is why it happens on
     * first enable and otherwise only on explicit admin request.
     */
    fun capture(source: File): Boolean {
        if (!source.isDirectory) {
            logger.severe("Cannot capture template: '${source.absolutePath}' is not a directory")
            return false
        }
        // Built in a staging directory and swapped in only once complete: a
        // failure halfway through must never leave the plugin with no
        // template, because restoreRegions() would then read "no template
        // file" as "this region should not exist" and delete the live map.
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

    /**
     * Copies region files back over the live world.
     *
     * @param target        the live world folder (must be unloaded)
     * @param regions       region-file coordinates to restore, or null for all
     * @return how many files were written
     */
    fun restoreRegions(target: File, regions: Set<RegionKey>?): Int {
        // Refusing here is what stops a broken template from wiping the map.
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

            // A region the match created from scratch has no template
            // counterpart; deleting it is what "restore" means for it.
            val live = targetDir.listFiles { file -> file.isFile && file.name.endsWith(".mca") }.orEmpty()
            for (file in live) {
                val key = RegionKey.parse(file.name) ?: continue
                if (regions != null && key !in regions) continue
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
        /** All three per-chunk stores a modern server writes. */
        val REGION_FOLDERS = listOf("region", "entities", "poi")
    }
}

/** Coordinates of one `r.X.Z.mca` file. */
data class RegionKey(val x: Int, val z: Int) {
    val fileName: String get() = "r.$x.$z.mca"

    companion object {
        private val PATTERN = Regex("""r\.(-?\d+)\.(-?\d+)\.mca""")

        fun parse(fileName: String): RegionKey? {
            val match = PATTERN.matchEntire(fileName) ?: return null
            return RegionKey(match.groupValues[1].toInt(), match.groupValues[2].toInt())
        }

        /** The region file that owns the given block coordinates. */
        fun ofBlock(x: Int, z: Int): RegionKey = RegionKey(x shr 9, z shr 9)
    }
}
