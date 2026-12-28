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
}

// Developer only: ./gradlew :app:checkTemplate -PtemplateId=<id> [-PdevConfigDir=<folder>]. Nothing
// depends on it, and the packaged app's launch options never name it.
tasks.register<JavaExec>("checkTemplate") {
    group = "verification"
    description = "Compares the slide template (-PtemplateId=<id>) with the configuration."
    mainClass.set("autoppt.app.check.CheckTemplateMain")
    classpath = sourceSets["main"].runtimeClasspath
    javaLauncher.set(javaToolchains.launcherFor(java.toolchain))
    jvmArgs("-XX:-HeapDumpOnOutOfMemoryError", "-XX:-CreateCoredumpOnCrash")
    // Its own log file, so it never writes into the app's while the app is open.
    systemProperty("autoppt.log.fileName", "check-template")
    providers.gradleProperty("templateId").orNull?.let { id ->
        systemProperty("autoppt.check.templateId", id)
    }
    providers.gradleProperty("devConfigDir").orNull?.let { folder ->
        systemProperty("autoppt.dev.configDir", rootProject.file(folder).absolutePath)
    }
}

tasks.named<Test>("test") {
    // Tests log into the build folder, never into the user's app-data folder, and build no window.
    systemProperty("autoppt.log.dir", layout.buildDirectory.dir("test-logs").get().asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
}
