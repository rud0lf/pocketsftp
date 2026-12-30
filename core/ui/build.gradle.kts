plugins {
    id("pocketsftp.android.compose")
}

android {
    namespace = "com.rud0lf.pocketsftp.core.ui"
}

dependencies {
    api(project(":core:api"))
    api(libs.androidx.compose.material.icons.extended)
}
