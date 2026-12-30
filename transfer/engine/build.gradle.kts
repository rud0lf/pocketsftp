plugins {
    id("pocketsftp.kotlin.library")
}

dependencies {
    api(project(":core:api"))
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(testFixtures(project(":core:api")))
}
