dependencies {
    api(project(":platform-api"))
    // Deliberately the *oldest* API: anything newer must go through
    // platform-api, and compiling against 1.7.10 is what enforces that.
    compileOnly(rootProject.extra["legacyApi"] as String)
    implementation(kotlin("stdlib"))
    implementation("org.xerial:sqlite-jdbc:3.45.3.0")

    testImplementation(kotlin("test"))
    testImplementation(rootProject.extra["legacyApi"] as String)
}
