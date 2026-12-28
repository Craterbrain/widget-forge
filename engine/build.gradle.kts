plugins { alias(libs.plugins.android.library) }

android {
    namespace = "app.plait.forge.engine"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 31 }
    // the Remote Compose writer is an alpha library whose API lint marks as internal to it; the spinning widgets are its intended use
    lint { disable += "RestrictedApi" }
    androidResources { noCompress += "onnx" }
}

dependencies {
    implementation("androidx.core:core:1.20.0")   // PathParser for the icon catalogue's SVG paths
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")   // runs the subject-cutout model (MIT). NOT newer: 1.32 starts a Microsoft telemetry client (device id, system info) at launch; 1.22 has none
    implementation("androidx.compose.remote:remote-creation-android:1.0.0-alpha26")   // writes the documents Android 16 launchers play by themselves (a smooth spinning record); alpha, so pinned
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")   // JVM tests only: Android's org.json is stubbed
}
