plugins {
    id("com.gradleup.shadow")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":platform-mc1_7"))
    compileOnly(rootProject.extra["mc1_7Api"] as String)
    implementation(kotlin("stdlib"))
}
