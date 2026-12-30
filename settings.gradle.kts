pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PocketSFTP"
include(":app")
include(":core:api")
include(":core:ui")
include(":data")
include(":protocol:sftp")
include(":storage:media")
include(":storage:allfiles")
include(":transfer:engine")
include(":transfer:android")
include(":platform")
include(":feature:connect")
include(":feature:browser")
include(":feature:transfers")
include(":feature:settings")
