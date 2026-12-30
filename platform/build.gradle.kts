plugins {
    id("pocketsftp.android.library")
}

android {
    namespace = "com.rud0lf.pocketsftp.platform"
}

dependencies {
    api(project(":core:api"))
    implementation(libs.androidx.core.ktx)
}
