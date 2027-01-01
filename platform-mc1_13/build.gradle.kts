dependencies {
    api(project(":platform-api"))
    compileOnly(rootProject.extra["mc1_13Api"] as String)
    implementation(kotlin("stdlib"))
}
