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
        val measuredSpeed = providers.gradleProperty("labMeasuredSpeed").orNull
        check(measuredSpeed == null || measuredSpeed in setOf("true", "false")) { "labMeasuredSpeed must be true or false" }
        check(coreOnly == null || coreOnly in setOf("true", "false")) { "coreOnly must be true or false" }
        val neuralLab = providers.gradleProperty("includeNeuralLab").orNull
        check(neuralLab == null || neuralLab in setOf("true", "false")) { "includeNeuralLab must be true or false" }
        check(coreOnly != "true" || neuralLab != "true") { "The Android lab cannot be verified in core-only mode" }
        val denoiseLab = providers.gradleProperty("includeDenoiseLab").orNull
        check(denoiseLab == null || denoiseLab in setOf("true", "false")) { "includeDenoiseLab must be true or false" }
        check(coreOnly != "true" || denoiseLab != "true") { "The denoiser lab is Android-only" }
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
            val lab = android.buildTypes.getByName("lab")
            check(lab.applicationIdSuffix == ".lab" && lab.versionNameSuffix == "-lab-dev" && lab.isDebuggable == (measuredSpeed != "true"))
            val labP23 = android.buildTypes.getByName("labP23")
            check(labP23.applicationIdSuffix == ".lab.p23" && labP23.versionNameSuffix == "-lab-p23-dev" && labP23.isDebuggable)
            check(labP23.signingConfig?.name == lab.signingConfig?.name)
            val internalTesting = android.buildTypes.getByName("internalTesting")
            check(!internalTesting.isDebuggable && internalTesting.signingConfig == null)
            check(internalTesting.versionNameSuffix == "-internal")
        }
        findProject(":lab:neural")?.let { lab ->
            check(neuralLab == "true")
            val android = lab.extensions.getByType<com.android.build.api.dsl.ApplicationExtension>()
            check(android.defaultConfig.minSdk == 24 && android.defaultConfig.targetSdk == 37)
            check(android.defaultConfig.applicationId == "com.precisioncam.neurallab")
            check(android.lint.warningsAsErrors)
        }
        findProject(":lab:denoise")?.let { lab ->
            check(denoiseLab == "true")
            val android = lab.extensions.getByType<com.android.build.api.dsl.ApplicationExtension>()
            check(android.defaultConfig.minSdk == 24 && android.defaultConfig.targetSdk == 37)
            check(android.defaultConfig.applicationId == "com.precisioncam.denoiselab" && android.lint.warningsAsErrors)
        }
        logger.lifecycle("Foundation configuration verified (coreOnly=${coreOnly ?: "false"})")
    }
}

tasks.register("verifyExperimentalIsolation") {
    group = "verification"
    description = "Resolve camera APK dependencies and reject inference runtime leakage. Requires Android configuration."
    if (providers.gradleProperty("coreOnly").orNull != "true") dependsOn(":app:verifyNoInferenceInCamera")
    if (providers.gradleProperty("includeNeuralLab").orNull == "true") dependsOn(":lab:neural:verifyCpuOnly")
    if (providers.gradleProperty("includeDenoiseLab").orNull == "true") dependsOn(":lab:denoise:verifyCpuOnly")
    doLast { check(findProject(":app") != null) { "Android isolation cannot be verified in core-only mode" } }
}
