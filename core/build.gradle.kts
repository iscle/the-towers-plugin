dependencies {
    api(project(":platform-api"))
    // The oldest API, so that anything newer has to go through platform-api.
    compileOnly(rootProject.extra["mc1_7Api"] as String)
    implementation(kotlin("stdlib"))
    implementation("org.xerial:sqlite-jdbc:3.45.3.0")

    testImplementation(kotlin("test"))
    testImplementation(rootProject.extra["mc1_7Api"] as String)
}
