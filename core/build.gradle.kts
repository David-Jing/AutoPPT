// core depends on no other module (ADR-001) and uses only jakarta.inject annotations for DI.
dependencies {
    api(libs.jakarta.inject)
    api(libs.slf4j.api)
    implementation(libs.jackson.databind)
    implementation(libs.jackson.yaml)
    implementation(libs.commonmark)
}

val fontDir = layout.projectDirectory.dir("src/main/resources/fonts")

// Only the bundled TeX Gyre Adventor files and their licence may be in the fonts folder: no other
// font may ship with the app.
val checkBundledFonts = tasks.register("checkBundledFonts") {
    group = "verification"
    description = "Fails when the bundled fonts folder holds anything but TeX Gyre Adventor and its licence."
    val dir = fontDir
    inputs.dir(dir)
    doLast {
        val allowed =
            setOf(
                "texgyreadventor-regular.otf",
                "texgyreadventor-bold.otf",
                "GUST-FONT-LICENSE.txt",
            )
        val found = dir.asFile.listFiles()?.map { it.name }?.toSet() ?: emptySet()
        println("Bundled font files: ${found.sorted()}")
        val extra = found - allowed
        val missing = allowed - found
        if (extra.isNotEmpty() || missing.isNotEmpty()) {
            throw GradleException("Bundled fonts mismatch. Unexpected: $extra, missing: $missing")
        }
    }
}

tasks.named("check") { dependsOn(checkBundledFonts) }

tasks.withType<JacocoCoverageVerification>().configureEach {
    violationRules {
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.named("check") { dependsOn(tasks.named("jacocoTestCoverageVerification")) }
