package dev.iscle.thetowers.util

/** The Minecraft release as one number: 21 for "1.21.4-R0.1" and 26 for "26.4.1". */
fun minecraftRelease(bukkitVersion: String): Int? {
    val (major, minor) = Regex("""^(\d+)\.(\d+)""").find(bukkitVersion)?.destructured ?: return null
    return if (major == "1") minor.toInt() else major.toInt()
}
