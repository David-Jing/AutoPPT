plugins {
    alias(libs.plugins.spotless) apply false
}

// The generated `libs` accessor resolves against the receiver project, so it is not
// available inside `subprojects {}`. Look the root catalog up once and use it by name.
val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

fun catalogVersion(alias: String): String = catalog.findVersion(alias).get().requiredVersion

fun catalogLibrary(alias: String) = catalog.findLibrary(alias).get()

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "java-test-fixtures")
    apply(plugin = "jacoco")
    apply(plugin = "com.diffplug.spotless")

    // The version comes from gradle.properties (u7-packaging code-generation, Step 7).
    group = "autoppt"

    extensions.configure<JavaPluginExtension> {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(21))
        }
    }

    repositories {
        mavenCentral()
    }

    // Every configuration is locked; refresh with `./gradlew dependencies --write-locks`.
    dependencyLocking {
        lockAllConfigurations()
    }

    // One Guava everywhere, at least the version with the CompactHashMap deserialization fix.
    dependencies {
        constraints {
            "implementation"(catalogLibrary("guava"))
        }
    }

    extensions.configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        java {
            target("src/**/*.java")
            googleJavaFormat(catalogVersion("google-java-format"))
        }
    }

    extensions.configure<JacocoPluginExtension> {
        toolVersion = catalogVersion("jacoco")
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(21)
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform {
            // `./gradlew test -PincludeTags=u2` runs only tests tagged u2.
            val tags = providers.gradleProperty("includeTags").orNull
            if (!tags.isNullOrBlank()) {
                includeTags(*tags.split(",").map { it.trim() }.toTypedArray())
            }
        }
        failOnNoDiscoveredTests = false
        finalizedBy(tasks.named("jacocoTestReport"))
    }

    tasks.withType<JacocoReport>().configureEach {
        reports {
            xml.required.set(true)
            html.required.set(true)
        }
    }

    dependencies {
        "testFixturesApi"(catalogLibrary("junit-jupiter"))
        "testFixturesApi"(catalogLibrary("assertj"))
        "testImplementation"(catalogLibrary("junit-jupiter"))
        "testImplementation"(catalogLibrary("assertj"))
        "testImplementation"(catalogLibrary("wiremock"))
        "testRuntimeOnly"(catalogLibrary("junit-platform-launcher"))
    }
}
