plugins { alias(libs.plugins.android.library) }

android {
    namespace = "app.plait.forge.engine"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 31 }
    androidResources { noCompress += "onnx" }
}

dependencies {
    implementation("androidx.core:core:1.20.0")   // PathParser for the icon catalogue's SVG paths
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")   // runs the subject-cutout model (MIT). NOT newer: 1.32 starts a Microsoft telemetry client (device id, system info) at launch; 1.22 has none
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")   // JVM tests only: Android's org.json is stubbed
}
