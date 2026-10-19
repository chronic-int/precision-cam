plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
}

tasks.register("verifyFoundationConfiguration") {
    group = "verification"
    description = "Checks pinned dependencies, wrapper integrity settings and Android/core boundaries."
    doLast {
        val coreOnly = providers.gradleProperty("coreOnly").orNull
        check(coreOnly == null || coreOnly in setOf("true", "false")) { "coreOnly must be true or false" }
        val wrapper = java.util.Properties().apply {
            rootProject.file("gradle/wrapper/gradle-wrapper.properties").inputStream().use { load(it) }
        }
        check(wrapper.getProperty("distributionUrl") == "https://services.gradle.org/distributions/gradle-9.6.1-bin.zip")
        check(wrapper.getProperty("distributionSha256Sum") == "9c0f7faeeb306cb14e4279a3e084ca6b596894089a0638e68a07c945a32c9e14")
        allprojects.forEach { project ->
            project.configurations.forEach { configuration ->
                configuration.allDependencies.withType<ExternalModuleDependency>().forEach dependencyLoop@{ dependency ->
                    val version = dependency.version ?: return@dependencyLoop
                    check(!version.contains('+') && !version.contains("SNAPSHOT", ignoreCase = true) &&
                        !version.startsWith("latest.") && !version.contains('[') && !version.contains('(')) {
                        "Unpinned dependency: ${dependency.group}:${dependency.name}:$version"
                    }
                }
            }
        }
        project(":core:contracts").fileTree("src/main/kotlin").matching { include("**/*.kt") }.forEach { source ->
            check(!Regex("(?m)^import\\s+(android|androidx)\\.").containsMatchIn(source.readText())) {
                "Android dependency in platform-independent core: ${source.name}"
            }
        }
        findProject(":app")?.let { app ->
            val android = app.extensions.getByType<com.android.build.api.dsl.ApplicationExtension>()
            check(android.compileSdk == 37 && android.defaultConfig.minSdk == 23 && android.defaultConfig.targetSdk == 37)
            check(android.lint.warningsAsErrors)
            check(android.defaultConfig.applicationId == "com.precisioncam.app")
            check((android.defaultConfig.versionCode ?: 0) > 0 && !android.defaultConfig.versionName.isNullOrBlank())
            check(android.buildTypes.getByName("debug").versionNameSuffix == "-dev")
            val internalTesting = android.buildTypes.getByName("internalTesting")
            check(!internalTesting.isDebuggable && internalTesting.signingConfig == null)
            check(internalTesting.versionNameSuffix == "-internal")
        }
        logger.lifecycle("Foundation configuration verified (coreOnly=${coreOnly ?: "false"})")
    }
}
