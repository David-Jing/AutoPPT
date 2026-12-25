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
    // The text box warning parses Markdown as the layout does (U4 Step 15, TextWarning).
    implementation(libs.commonmark)

    testImplementation(testFixtures(project(":core")))
}

application {
    mainClass.set("autoppt.app.Main")
    // No heap dumps or core dumps on a crash: they could hold secrets (S7, NFR9.7a).
    applicationDefaultJvmArgs = listOf("-XX:-HeapDumpOnOutOfMemoryError", "-XX:-CreateCoredumpOnCrash")
}

tasks.named<JavaExec>("run") {
    jvmArgs("-XX:-HeapDumpOnOutOfMemoryError", "-XX:-CreateCoredumpOnCrash")
    // Developer only (docs/layout-calibration.md): -PdevConfigDir=<folder> makes the app read its
    // configuration files from that folder, resolved against the project folder. Set on this task
    // alone, never in applicationDefaultJvmArgs, so the packaged app's launch options never hold it.
    providers.gradleProperty("devConfigDir").orNull?.let { folder ->
        systemProperty("autoppt.dev.configDir", rootProject.file(folder).absolutePath)
    }
    // Developer only (U3 spike S2, Q15): -Ps2Rows adds the S2 Announcements and Spiritual Wisdom
    // rows after the typed passage row. Set on this task alone, like devConfigDir.
    if (providers.gradleProperty("s2Rows").isPresent) {
        systemProperty("autoppt.dev.s2Rows", "true")
    }
}

tasks.named<Test>("test") {
    // Tests log into the build folder, never into the user's app-data folder, and build no window.
    systemProperty("autoppt.log.dir", layout.buildDirectory.dir("test-logs").get().asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
}
