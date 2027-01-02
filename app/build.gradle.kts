plugins {
    application
    alias(libs.plugins.license.report)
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

// The app reads its version from autoppt/app/version.properties, filled in here from the one
// version in gradle.properties (u7-packaging code-generation, Step 7). `-Pversion=<x.y.z>` changes
// it for one build or run.
val appVersion = project.version.toString()

val versionResources = layout.buildDirectory.dir("generated/version-resources")
val versionFile = tasks.register<WriteProperties>("versionFile") {
    destinationFile.set(versionResources.map { it.file("autoppt/app/version.properties") })
    property("version", appVersion)
}
sourceSets.named("main") {
    resources.srcDir(versionResources)
}
tasks.named("processResources") {
    dependsOn(versionFile)
}

// The licence list and check (u7-packaging code-generation, Step 8; NFR16.1, NFR16.2). Only the
// libraries the app runs with are checked; AutoPPT's own modules are left out. Every library must
// declare at least one licence in src/release/allowed-licences.json, after the plugin's standard
// renaming of licence names. The list, licences.txt, goes into each release zip.
licenseReport {
    configurations = arrayOf("runtimeClasspath")
    allowedLicensesFile = layout.projectDirectory.file("src/release/allowed-licences.json").asFile
    filters = arrayOf<com.github.jk1.license.filter.DependencyFilter>(
        com.github.jk1.license.filter.LicenseBundleNormalizer(),
    )
    renderers = arrayOf<com.github.jk1.license.render.ReportRenderer>(
        com.github.jk1.license.render.TextReportRenderer("licences.txt"),
    )
}

// The plugin's tasks keep the Gradle project, which the configuration cache cannot store, so a
// build that runs them goes without that cache.
listOf("generateLicenseReport", "checkLicensePreparation", "checkLicense").forEach { name ->
    tasks.named(name) {
        notCompatibleWithConfigurationCache("the licence report plugin keeps the Gradle project")
    }
}

tasks.named("check") {
    dependsOn("checkLicense")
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
    // AppInfoTest checks the app reads the build's version (u7-packaging, Step 7).
    systemProperty("autoppt.test.buildVersion", appVersion)
}

// The release zip for this computer: ./gradlew :app:packageRelease (u7-packaging code-generation,
// Step 9; NFR4.1, NFR4.2, NFR15.1). Not part of `build`. It makes the app with jpackage from the
// Java 21 toolchain, with licences.txt inside the app (Contents/app/ on a Mac, app\ on Windows),
// signs and checks the Mac app (the free ad-hoc signature), adds this computer's README.txt beside
// it, and zips the one AutoPPT folder into build/release/. The bundled Java runtime keeps its own
// legal notices inside the app. The computer names match core's Platform.
val releaseOsName = providers.systemProperty("os.name").get()
val releaseOsArch = providers.systemProperty("os.arch").get()
val releaseX64 = releaseOsArch == "amd64" || releaseOsArch == "x86_64"
val releaseOnMac = releaseOsName.startsWith("Mac")
val releasePlatform: String? = when {
    releaseOsName.startsWith("Windows") && releaseX64 -> "windows-x64"
    releaseOnMac && releaseOsArch == "aarch64" -> "macos-arm64"
    releaseOnMac && releaseX64 -> "macos-x64"
    else -> null
}

if (releasePlatform == null) {
    tasks.register("packageRelease") {
        group = "distribution"
        description = "Makes this computer's release zip."
        val message = "A release zip can only be made on Windows x64 or a Mac, not on $releaseOsName $releaseOsArch."
        doFirst { throw GradleException(message) }
    }
} else {
    val releaseDir = layout.buildDirectory.dir("release")
    val imageDir = layout.buildDirectory.dir("release/image")
    val appFolder = layout.buildDirectory.dir("release/image/AutoPPT")
    val zipName = "AutoPPT-$appVersion-$releasePlatform.zip"
    val jdkHome = javaToolchains.launcherFor(java.toolchain).map { it.metadata.installationPath }

    val releaseClean = tasks.register<Delete>("releaseClean") {
        delete(releaseDir)
    }

    // jpackage's input: the app's libraries plus licences.txt, which so ends up inside the app.
    val inputDir = layout.buildDirectory.dir("release/input")
    val releaseInput = tasks.register<Copy>("releaseInput") {
        dependsOn(releaseClean, tasks.named("installDist"), tasks.named("generateLicenseReport"))
        into(inputDir)
        from(layout.buildDirectory.dir("install/app/lib"))
        from(layout.buildDirectory.file("reports/dependency-license/licences.txt"))
    }

    // On Windows jpackage makes image/AutoPPT/AutoPPT.exe; on a Mac, image/AutoPPT/AutoPPT.app.
    val releaseImage = tasks.register<Exec>("releaseImage") {
        dependsOn(releaseInput)
        val jpackage = jdkHome.get().file(if (releaseOnMac) "bin/jpackage" else "bin/jpackage.exe")
        commandLine(
            jpackage.asFile.absolutePath,
            "--type", "app-image",
            "--name", "AutoPPT",
            "--app-version", appVersion,
            "--input", inputDir.get().asFile.absolutePath,
            "--main-jar", tasks.jar.get().archiveFileName.get(),
            "--main-class", "autoppt.app.Main",
            // No heap dumps or core dumps on a crash, as applicationDefaultJvmArgs (S7, NFR9.7a).
            "--java-options", "-XX:-HeapDumpOnOutOfMemoryError",
            "--java-options", "-XX:-CreateCoredumpOnCrash",
            "--dest", (if (releaseOnMac) appFolder else imageDir).get().asFile.absolutePath,
        )
    }

    var beforeFiles: TaskProvider<*> = releaseImage
    if (releaseOnMac) {
        val macApp = appFolder.get().file("AutoPPT.app").asFile.absolutePath
        val releaseSign = tasks.register<Exec>("releaseSign") {
            dependsOn(releaseImage)
            commandLine("codesign", "--force", "--deep", "--sign", "-", macApp)
        }
        // Fails the task when the signature does not hold (NFR4.2).
        beforeFiles = tasks.register<Exec>("releaseVerify") {
            dependsOn(releaseSign)
            commandLine("codesign", "--verify", "--deep", "--strict", macApp)
        }
    }

    // The file beside the app goes to its own folder first: a Copy into the folder jpackage wrote
    // would have Gradle clear that folder, app included, before copying.
    val extraDir = layout.buildDirectory.dir("release/extra")
    val releaseFiles = tasks.register<Copy>("releaseFiles") {
        dependsOn(beforeFiles)
        into(extraDir)
        from("src/release/guides/$releasePlatform.txt") {
            rename(".*", "README.txt")
        }
    }

    val releaseZip = if (releaseOnMac) {
        // ditto keeps the Mac app's links and its signature as they are, and leaves out the Mac's
        // extended file attributes, which would show as "._" files on other computers.
        val noAttributes = arrayOf("--norsrc", "--noextattr", "--noqtn")
        val releaseMerge = tasks.register<Exec>("releaseMerge") {
            dependsOn(releaseFiles)
            commandLine(
                "ditto", *noAttributes,
                extraDir.get().asFile.absolutePath,
                appFolder.get().asFile.absolutePath,
            )
        }
        tasks.register<Exec>("releaseZip") {
            dependsOn(releaseMerge)
            commandLine(
                "ditto", "-c", "-k", "--keepParent", *noAttributes,
                appFolder.get().asFile.absolutePath,
                releaseDir.get().file(zipName).asFile.absolutePath,
            )
        }
    } else {
        tasks.register<Zip>("releaseZip") {
            dependsOn(releaseFiles)
            from(imageDir)
            from(extraDir) {
                into("AutoPPT")
            }
            destinationDirectory.set(releaseDir)
            archiveFileName.set(zipName)
        }
    }

    tasks.register("packageRelease") {
        group = "distribution"
        description = "Makes this computer's release zip in build/release."
        dependsOn(releaseZip)
    }
}
