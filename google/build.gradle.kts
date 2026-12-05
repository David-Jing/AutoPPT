dependencies {
    api(project(":core"))
    implementation(libs.google.api.slides)
    implementation(libs.google.api.drive)
    implementation(libs.google.api.client)
    implementation(libs.google.oauth.client)
    implementation(libs.google.http.client)
    implementation(libs.google.http.client.gson)
    implementation(libs.jackson.databind)

    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.wiremock)
    testImplementation(libs.guice)
}
