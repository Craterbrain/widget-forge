plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "app.plait.forge"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "app.plait.forge"
        minSdk = 31
        targetSdk = 36
        versionCode = 10
        versionName = "0.1.9"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }   // phones (a Pixel is arm64) and the emulator; the model runtime is large per ABI
    }
    buildFeatures { compose = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(project(":engine"))
    implementation("app.plait:design")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation("com.android.tools.build:apksig:8.13.0")   // signs the icon pack on the phone (Apache-2.0, from the Android build tools)
}
