plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val previewVersionCode = providers.gradleProperty("precisionVersionCode").map { value ->
    value.toIntOrNull()?.also { require(it in 1..2_100_000_000) { "Invalid precisionVersionCode" } }
        ?: error("precisionVersionCode must be a positive integer")
}.getOrElse(1)
val previewVersionName = providers.gradleProperty("precisionVersionName").getOrElse("0.0.1-p0")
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
    }
    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("debug") {
            versionNameSuffix = "-dev"
            signingConfig = signingConfigs.getByName("debugConfig")
        }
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
    buildFeatures { compose = true }
    lint { warningsAsErrors = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

val verifyInternalTestingVersion = tasks.register("verifyInternalTestingVersion") {
    doLast {
        check(providers.gradleProperty("precisionVersionCode").isPresent && previewVersionCode > 1) {
            "Controlled testing requires an explicitly allocated precisionVersionCode greater than 1; signing is a separate owner-controlled step"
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
    implementation(libs.compose.material.icons.extended)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.video)
    implementation(libs.camera.view)
    implementation(libs.camera.extensions)
    implementation(libs.exifinterface)
    implementation(libs.coroutines.android)
    implementation(libs.concurrent.futures.ktx)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
