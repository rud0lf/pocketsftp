plugins {
    id("pocketsftp.android.library")
}

android {
    namespace = "com.rud0lf.pocketsftp.storage.media"
}

dependencies {
    api(project(":core:api"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(testFixtures(project(":core:api")))
}
