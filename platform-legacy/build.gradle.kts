dependencies {
    api(project(":platform-api"))
    compileOnly(rootProject.extra["legacyApi"] as String)
    implementation(kotlin("stdlib"))
}

dependencies {
    testImplementation(kotlin("test"))
    testImplementation(rootProject.extra["legacyApi"] as String)
}
