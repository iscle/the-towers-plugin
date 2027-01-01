plugins {
    id("com.gradleup.shadow")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":platform-mc1_13"))
    compileOnly(rootProject.extra["mc1_13Api"] as String)
    implementation(kotlin("stdlib"))
}
