dependencies {
    api(project(":core"))
    implementation(libs.jackson.databind)

    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.wiremock)
}
