dependencies {
    api(project(":platform-api"))
    // 1.13+ era. Never loaded on a server older than that.
    compileOnly(rootProject.extra["modernApi"] as String)
    implementation(kotlin("stdlib"))
}
