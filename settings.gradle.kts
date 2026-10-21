pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PrecisionCam"
include(":core:contracts")
// Allows contract tests on hosts without an Android SDK. Android remains the default.
if (providers.gradleProperty("coreOnly").orNull != "true") {
    include(":app")
    // Deliberately absent from the default/production dependency graph.
    if (providers.gradleProperty("includeNeuralLab").orNull == "true") include(":lab:neural")
    if (providers.gradleProperty("includeDenoiseLab").orNull == "true") include(":lab:denoise")
}
