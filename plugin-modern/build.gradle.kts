plugins {
    id("com.gradleup.shadow")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":platform-modern"))
    // The bootstrap itself only uses API that exists everywhere; the modern
    // API is on the classpath because ModernPlatform needs it.
    compileOnly(rootProject.extra["modernApi"] as String)
    implementation(kotlin("stdlib"))
}

tasks.shadowJar {
    archiveBaseName.set("the-towers-modern")
}
