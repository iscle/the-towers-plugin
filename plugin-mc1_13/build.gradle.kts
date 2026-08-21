plugins {
    id("com.gradleup.shadow")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":platform-mc1_13"))
    // The bootstrap itself only uses API that exists everywhere; the 1.13+ API
    // is on the classpath because Mc1_13Platform needs it.
    compileOnly(rootProject.extra["mc1_13Api"] as String)
    implementation(kotlin("stdlib"))
}
