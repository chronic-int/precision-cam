plugins { alias(libs.plugins.android.application) }

android {
    namespace = "com.precisioncam.neurallab"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.precisioncam.neurallab"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.12-cpu-lab-dev"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        buildConfigField("boolean", "EXPERIMENTAL_BUILD", "true")
        buildConfigField("boolean", "CPU_ONLY", "true")
    }
    signingConfigs.getByName("debug") { enableV1Signing = true; enableV2Signing = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { buildConfig = true }
    lint { warningsAsErrors = true }
}

dependencies {
    // The inspected 2.3.0 AAR requires API24. No app/core project depends on this module.
    implementation("com.google.ai.edge.litert:litert:2.3.0") {
        // Only hash-verified local controls. No Play model delivery/download component.
        exclude(group = "com.google.android.play", module = "ai-delivery")
    }
    androidTestImplementation(libs.android.test.runner)
    androidTestImplementation(libs.android.test.junit)
}

val verifyCpuOnly = tasks.register("verifyCpuOnly") { group = "verification" }
androidComponents.onVariants { variant ->
    val fields = requireNotNull(variant.buildConfigFields) { "BuildConfig must remain enabled" }
    val checkFlags = tasks.register("verify${variant.name.replaceFirstChar { it.uppercase() }}CpuFlags") {
        doLast {
            check(fields.get()["CPU_ONLY"]?.value.toString() == "true")
            check(fields.get()["EXPERIMENTAL_BUILD"]?.value.toString() == "true")
        }
    }
    verifyCpuOnly.configure { dependsOn(checkFlags) }
}
