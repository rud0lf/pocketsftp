plugins {
    id("pocketsftp.android.library")
}

android {
    namespace = "com.rud0lf.pocketsftp.protocol.sftp"
}

dependencies {
    api(project(":core:api"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.sshj)
    implementation(libs.bcprov)
    implementation(libs.bcpkix)
    implementation(libs.slf4j.api)
    testImplementation(testFixtures(project(":core:api")))
}
