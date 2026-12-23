plugins { alias(libs.plugins.android.application) }
android {
    namespace = "com.precisioncam.denoiselab"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.precisioncam.denoiselab"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.2.3-denoise-lab-dev"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        buildConfigField("boolean", "CPU_ONLY", "true")
        buildConfigField("boolean", "EXPERIMENTAL_BUILD", "true")
    }
    signingConfigs.getByName("debug") { enableV1Signing = true; enableV2Signing = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { buildConfig = true }
    lint { warningsAsErrors = true }
}
dependencies {
    implementation("com.google.ai.edge.litert:litert:2.3.0") { exclude(group = "com.google.android.play", module = "ai-delivery") }
    androidTestImplementation(libs.android.test.runner)
    androidTestImplementation(libs.android.test.junit)
}
val verifyCpuOnly = tasks.register("verifyCpuOnly") {
    doLast {
        check(android.defaultConfig.minSdk == 24 && android.defaultConfig.applicationId == "com.precisioncam.denoiselab")
        val files = fileTree("src/main/assets/denoise").matching { include("*.tflite") }.files
        check(files.size == 1 && files.single().name == "dncnn.tflite")
    }
}
androidComponents.onVariants { variant ->
    val fields = requireNotNull(variant.buildConfigFields)
    val checkFlags = tasks.register("verify${variant.name.replaceFirstChar { it.uppercase() }}CpuFlags") {
        doLast {
            check(fields.get()["CPU_ONLY"]?.value.toString() == "true")
            check(fields.get()["EXPERIMENTAL_BUILD"]?.value.toString() == "true")
        }
    }
    verifyCpuOnly.configure { dependsOn(checkFlags) }
}
