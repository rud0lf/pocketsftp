plugins {
    id("pocketsftp.android.library")
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.rud0lf.pocketsftp.data"
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    api(project(":core:api"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
}
