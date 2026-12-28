plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val previewVersionCode = providers.gradleProperty("precisionVersionCode").map { value ->
    value.toIntOrNull()?.also { require(it in 1..2_100_000_000) { "Invalid precisionVersionCode" } }
        ?: error("precisionVersionCode must be a positive integer")
}.getOrElse(8)
val previewVersionName = providers.gradleProperty("precisionVersionName").getOrElse("0.2.3-p2")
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
        buildConfigField("boolean", "EXPERIMENTAL_BUILD", "false")
        buildConfigField("String", "MEDIA_ALBUM", "\"Precision Cam\"")
    }
    buildTypes {
        getByName("debug") { versionNameSuffix = "-dev" }
        create("lab") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".lab"
            versionNameSuffix = "-lab-dev"
            buildConfigField("boolean", "EXPERIMENTAL_BUILD", "true")
            buildConfigField("String", "MEDIA_ALBUM", "\"Precision Cam Lab\"")
            matchingFallbacks += listOf("debug")
            // ART barely optimises debuggable code, which would understate a phone's real speed.
            // -PlabMeasuredSpeed=true builds the same laboratory app for trials on a physical phone.
            if (providers.gradleProperty("labMeasuredSpeed").orNull == "true") {
                isDebuggable = false
                // What people download: only the library code the app uses. A smaller file reaches the phone sooner
                // and leaves Android and Play Protect less to go through. Names stay readable, there is nothing to hide.
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "download-rules.pro")
            }
        }
        // Owner-approved coexistence identity. Never replaces the retained P1.12 Lab.
        create("labP23") {
            initWith(getByName("lab"))
            isDebuggable = true
            applicationIdSuffix = ".lab.p23"
            versionNameSuffix = "-lab-p23-dev"
            buildConfigField("String", "MEDIA_ALBUM", "\"Precision Cam P2.3 Lab\"")
            matchingFallbacks += listOf("lab", "debug")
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
    buildFeatures { compose = true; buildConfig = true }
    lint { warningsAsErrors = true }
    testBuildType = providers.gradleProperty("cameraTestBuildType").getOrElse("debug").also {
        require(it in setOf("debug", "lab", "labP23")) { "Only camera debug/laboratory instrumentation is supported" }
    }
}

val verifyInternalTestingVersion = tasks.register("verifyInternalTestingVersion") {
    doLast {
        check(providers.gradleProperty("precisionVersionCode").isPresent && previewVersionCode > 8) {
            "Controlled testing requires an explicitly allocated precisionVersionCode greater than 8; signing is a separate owner-controlled step"
        }
    }
}
tasks.matching { it.name == "preInternalTestingBuild" }.configureEach {
    dependsOn(verifyInternalTestingVersion)
}

tasks.register("verifyNoInferenceInCamera") {
    group = "verification"
    doLast {
        for (variant in listOf("debug", "lab", "labP23")) {
            val artifacts = configurations.getByName("${variant}RuntimeClasspath").resolvedConfiguration.resolvedArtifacts
            check(artifacts.none { it.moduleVersion.id.group.startsWith("com.google.ai.edge.litert") || it.moduleVersion.id.group == "org.tensorflow" }) {
                "Inference runtime must remain outside the camera APKs"
            }
        }
        logger.lifecycle("Camera debug/lab dependency graphs contain no LiteRT/TensorFlow runtime")
    }
}

// AGP9 exposes merged BuildConfig fields through the Variant API, not the old DSL getters.
androidComponents.onVariants { variant ->
    val fields = requireNotNull(variant.buildConfigFields) { "BuildConfig must remain enabled" }
    val expected = if (variant.buildType in setOf("lab", "labP23")) "true" else "false"
    val verify = tasks.register("verify${variant.name.replaceFirstChar { it.uppercase() }}ExperimentalFlag") {
        doLast { check(fields.get()["EXPERIMENTAL_BUILD"]?.value.toString() == expected) { "Incorrect experimental flag for ${variant.name}" } }
    }
    tasks.named("verifyNoInferenceInCamera") { dependsOn(verify) }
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
    implementation(libs.zxing.core)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.camera.video)
    implementation(libs.camera.extensions)
    androidTestImplementation(libs.android.test.runner)
    androidTestImplementation(libs.android.test.junit)
}
