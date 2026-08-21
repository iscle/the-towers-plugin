plugins {
    id("com.gradleup.shadow")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":platform-legacy"))
    implementation(project(":platform-modern"))
    compileOnly(rootProject.extra["legacyApi"] as String)
    implementation(kotlin("stdlib"))
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.shadowJar {
    archiveBaseName.set("the-towers")
    archiveClassifier.set("")
    destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))

    // sqlite-jdbc ships a native library for ~25 platform triples; keep only
    // the ones a Minecraft server realistically runs on.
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
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/maven/**", "META-INF/*.kotlin_module")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
