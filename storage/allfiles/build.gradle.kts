plugins {
    id("pocketsftp.android.library")
}

android {
    namespace = "com.rud0lf.pocketsftp.storage.allfiles"
}

dependencies {
    api(project(":core:api"))
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(testFixtures(project(":core:api")))
}
