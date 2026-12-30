import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt.android) apply false
}

abstract class CheckModuleBoundariesTask : DefaultTask() {
    @get:Input
    abstract val violations: ListProperty<String>

    @TaskAction
    fun verify() {
        val found = violations.get()
        if (found.isNotEmpty()) {
            throw GradleException(
                "Module dependency boundary violations detected:\n" +
                    found.joinToString("\n") { " - $it" }
            )
        }
    }
}

val boundaryViolationsProvider = providers.provider {
    val adapterPrefixes = listOf(":data", ":protocol:", ":storage:", ":transfer:", ":platform")
    val pureKotlinModules = setOf(":core:api", ":transfer:engine")
    val found = mutableListOf<String>()

    allprojects.forEach { p ->
        val path = p.path
        val isFeature = path.startsWith(":feature:")
        val isPureKotlin = path in pureKotlinModules

        if (isPureKotlin && (p.plugins.hasPlugin("com.android.library") || p.plugins.hasPlugin("com.android.application"))) {
            found += "$path must remain pure Kotlin/JVM (must not apply an Android plugin)"
        }

        p.configurations.forEach { cfg ->
            val cfgName = cfg.name
            val projectDeps = cfg.dependencies.withType(ProjectDependency::class.java)
            projectDeps.forEach { dep ->
                val target = dep.path

                if (isFeature && target.startsWith(":feature:") && target != path) {
                    found += "$path ($cfgName) must not depend on feature module $target"
                }
                if (isFeature && adapterPrefixes.any { target == it || target.startsWith(it) }) {
                    found += "$path ($cfgName) must not depend on adapter module $target"
                }
                if (isPureKotlin && target != ":core:api") {
                    found += "$path ($cfgName) must not depend on non-contract module $target"
                }
                if (path == ":app" && cfgName.contains("picker", ignoreCase = true) && target == ":storage:allfiles") {
                    found += ":app ($cfgName) must not include :storage:allfiles in the picker flavor"
                }
            }
        }
    }
    found.distinct().sorted()
}

tasks.register<CheckModuleBoundariesTask>("checkModuleBoundaries") {
    group = "verification"
    description = "Enforces PocketSFTP module dependency and pure-Kotlin boundary rules."
    violations.set(boundaryViolationsProvider)
}
