plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.precisioncam.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.precisioncam.app"
        minSdk = 23
        targetSdk = 37
        versionCode = 1
        versionName = "0.0.1-p0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    lint { warningsAsErrors = true }
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
}
