plugins {
    id("com.gradleup.shadow")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":platform-legacy"))
    compileOnly(rootProject.extra["legacyApi"] as String)
    implementation(kotlin("stdlib"))
}

tasks.shadowJar {
    archiveBaseName.set("the-towers-legacy")
}
