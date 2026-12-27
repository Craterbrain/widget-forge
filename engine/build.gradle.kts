plugins { alias(libs.plugins.android.library) }

android {
    namespace = "app.plait.forge.engine"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 31 }
}

dependencies {
    implementation("androidx.core:core:1.20.0")   // PathParser for the icon catalogue's SVG paths
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")   // JVM tests only: Android's org.json is stubbed
}
