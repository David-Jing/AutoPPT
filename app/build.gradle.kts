plugins {
    application
}

// The one-time hymn migration, for the developer only (u5-hymns-and-sharing cicd-pipeline.md, "How
// the migration joins the build"). Its source sets see the app's classes; the app and its zip never
// see theirs, or their libraries.
val migration: SourceSet = sourceSets.create("migration") {
    compileClasspath += sourceSets["main"].output
    runtimeClasspath += sourceSets["main"].output
}
val migrationTest: SourceSet = sourceSets.create("migrationTest") {
    compileClasspath += sourceSets["main"].output + migration.output
    runtimeClasspath += sourceSets["main"].output + migration.output
}

// Extending, not adding main's resolved files, so each classpath holds one version of each library.
configurations {
    named("migrationImplementation") { extendsFrom(getByName("implementation")) }
    named("migrationRuntimeOnly") { extendsFrom(getByName("runtimeOnly")) }
    named("migrationTestImplementation") { extendsFrom(getByName("migrationImplementation")) }
    named("migrationTestRuntimeOnly") { extendsFrom(getByName("migrationRuntimeOnly")) }
}

dependencies {
    "migrationImplementation"(libs.poi.ooxml)
    "migrationImplementation"(libs.sqlite.jdbc)
    "migrationTestImplementation"(libs.junit.jupiter)
    "migrationTestImplementation"(libs.assertj)
    "migrationTestRuntimeOnly"(libs.junit.platform.launcher)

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

// Developer only: ./gradlew :app:migrateHymns -Parchive=<folder> -Pdatabase=<HymnDatabase.db>
// -Pout=<empty folder>. Relative paths are resolved against the project folder. Nothing depends on
// it.
// POI logs through the Log4j API with no provider here, which would print an "ERROR" line on every
// run. This silences Log4j's own status messages.
val quietLog4j = "log4j2.StatusLogger.level" to "OFF"

tasks.register<JavaExec>("migrateHymns") {
    systemProperty(quietLog4j.first, quietLog4j.second)
    group = "migration"
    description = "Writes proposed hymn files and a report from the past PPTs and the legacy database."
    mainClass.set("autoppt.app.migration.MigrateHymnsMain")
    classpath = migration.runtimeClasspath
    javaLauncher.set(javaToolchains.launcherFor(java.toolchain))
    // The SQLite driver creates a logger, so the app's log set-up runs; its file stays in the build
    // folder, never in the app's own log folder.
    systemProperty("autoppt.log.dir", layout.buildDirectory.dir("migration-logs").get().asFile.absolutePath)
    listOf("archive", "database", "out").forEach { name ->
        providers.gradleProperty(name).orNull?.let { path ->
            systemProperty("autoppt.migration.$name", rootProject.file(path).absolutePath)
        }
    }
}

val migrationTestTask = tasks.register<Test>("migrationTest") {
    group = "verification"
    description = "Runs the hymn migration's tests."
    testClassesDirs = migrationTest.output.classesDirs
    classpath = migrationTest.runtimeClasspath
    systemProperty(quietLog4j.first, quietLog4j.second)
}

tasks.named("check") {
    dependsOn(migrationTestTask)
}

tasks.withType<Test>().configureEach {
    // Tests log into the build folder, never into the user's app-data folder, and build no window.
    systemProperty("autoppt.log.dir", layout.buildDirectory.dir("test-logs").get().asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
}
