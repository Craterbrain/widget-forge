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
        versionCode = 16
        versionName = "0.2.5"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }   // phones (a Pixel is arm64) and the emulator; the model runtime is large per ABI
    }
    buildFeatures { compose = true }
    // Releases are signed when the build is given a keystore (the release workflow does); locally the release build is left unsigned.
    val keystorePath = System.getenv("FORGE_KEYSTORE")
    signingConfigs {
        if (keystorePath != null) create("release") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("FORGE_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("FORGE_KEY_ALIAS") ?: "forge"
            keyPassword = System.getenv("FORGE_KEY_PASSWORD") ?: System.getenv("FORGE_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(project(":engine"))
    implementation(project(":content"))   // the bundled designs, icon sets, emoji, wallpapers and cut-out model
    implementation("app.plait:design")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation("com.android.tools.build:apksig:8.13.0")   // signs the icon pack on the phone (Apache-2.0, from the Android build tools)
}
