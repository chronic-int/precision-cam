plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val previewVersionCode = providers.gradleProperty("precisionVersionCode").map { value ->
    value.toIntOrNull()?.also { require(it in 1..2_100_000_000) { "Invalid precisionVersionCode" } }
        ?: error("precisionVersionCode must be a positive integer")
}.getOrElse(4)
val previewVersionName = providers.gradleProperty("precisionVersionName").getOrElse("0.1.10-p1")
require(Regex("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[A-Za-z0-9.-]+)?").matches(previewVersionName)) {
    "precisionVersionName must be a filename-safe semantic preview version"
}

android {
    namespace = "com.precisioncam.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.precisioncam.app"
        minSdk = 23
        targetSdk = 37
        versionCode = previewVersionCode
        versionName = previewVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        getByName("debug") { versionNameSuffix = "-dev" }
        create("internalTesting") {
            initWith(getByName("release"))
            isDebuggable = false
            isMinifyEnabled = false
            versionNameSuffix = "-internal"
            // An unsigned candidate, signed separately with an owner-supplied stable key.
            // Never inherit the ephemeral debug identity or load secrets during CI builds.
            signingConfig = null
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    lint { warningsAsErrors = true }
}

val verifyInternalTestingVersion = tasks.register("verifyInternalTestingVersion") {
    doLast {
        check(providers.gradleProperty("precisionVersionCode").isPresent && previewVersionCode > 3) {
            "Controlled testing requires an explicitly allocated precisionVersionCode greater than 3; signing is a separate owner-controlled step"
        }
    }
}
tasks.matching { it.name == "preInternalTestingBuild" }.configureEach {
    dependsOn(verifyInternalTestingVersion)
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.coroutines.android)
    implementation(libs.exifinterface)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    androidTestImplementation(libs.android.test.runner)
    androidTestImplementation(libs.android.test.junit)
}
