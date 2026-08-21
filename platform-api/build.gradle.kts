dependencies {
    compileOnly(rootProject.extra["legacyApi"] as String)
    implementation(kotlin("stdlib"))
}
