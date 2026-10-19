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
}
