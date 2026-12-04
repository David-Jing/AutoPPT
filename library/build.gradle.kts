dependencies {
    api(project(":core"))
    implementation(libs.jackson.databind)
    implementation(libs.jackson.yaml)

    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.wiremock)
}
