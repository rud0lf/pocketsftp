plugins {
    id("pocketsftp.android.library")
}

android {
    namespace = "com.rud0lf.pocketsftp.transfer.android"
}

dependencies {
    api(project(":core:api"))
    implementation(project(":transfer:engine"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
