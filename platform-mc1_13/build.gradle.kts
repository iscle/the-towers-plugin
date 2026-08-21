dependencies {
    api(project(":platform-api"))
    // 1.13+ era. Never loaded on a server older than that.
    compileOnly(rootProject.extra["mc1_13Api"] as String)
    implementation(kotlin("stdlib"))
}
