plugins { alias(libs.plugins.android.library) }

android {
    namespace = "app.plait.forge.engine"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 31 }
    androidResources { noCompress += "tflite" }   // the model is memory-mapped straight from the APK
}

dependencies {
    implementation("androidx.core:core:1.20.0")   // PathParser for the icon catalogue's SVG paths
    implementation("org.tensorflow:tensorflow-lite:2.16.1")   // runs the subject-cutout model (Apache-2.0)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")   // JVM tests only: Android's org.json is stubbed
}
