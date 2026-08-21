dependencies {
    api(project(":platform-api"))
    compileOnly(rootProject.extra["mc1_7Api"] as String)
    implementation(kotlin("stdlib"))

    testImplementation(kotlin("test"))
    testImplementation(rootProject.extra["mc1_7Api"] as String)
}
