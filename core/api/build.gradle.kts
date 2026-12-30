plugins {
    id("pocketsftp.kotlin.library")
    `java-test-fixtures`
}

kotlin {
    explicitApi()
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    testFixturesImplementation(libs.junit)
    testFixturesImplementation(libs.kotlinx.coroutines.test)
    testFixturesImplementation(project(":core:api"))
}
