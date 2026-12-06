dependencies {
    api(project(":core"))
    implementation(libs.jackson.databind)
    implementation(libs.jackson.yaml)
    implementation(libs.commons.compress)

    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.wiremock)
}
