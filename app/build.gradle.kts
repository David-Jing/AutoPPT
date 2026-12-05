plugins {
    application
}

dependencies {
    implementation(project(":core"))
    implementation(project(":google"))
    implementation(project(":esv"))
    implementation(project(":library"))
    implementation(libs.guice)
    implementation(libs.flatlaf)
    implementation(libs.logback.classic)
    implementation(libs.jul.to.slf4j)
    implementation(libs.jackson.databind)

    testImplementation(testFixtures(project(":core")))
}

application {
    mainClass.set("autoppt.app.Main")
    // No heap dumps or core dumps on a crash: they could hold secrets (S7, NFR9.7a).
    applicationDefaultJvmArgs = listOf("-XX:-HeapDumpOnOutOfMemoryError", "-XX:-CreateCoredumpOnCrash")
}

tasks.named<JavaExec>("run") {
    jvmArgs("-XX:-HeapDumpOnOutOfMemoryError", "-XX:-CreateCoredumpOnCrash")
}

tasks.named<Test>("test") {
    // Tests log into the build folder, never into the user's app-data folder, and build no window.
    systemProperty("autoppt.log.dir", layout.buildDirectory.dir("test-logs").get().asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
}
