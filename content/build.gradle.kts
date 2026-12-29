plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

// The bundled content: designs, icon sets, emoji, wallpapers, the subject cut-out model, the AI prompt. No code. The engine reads it through
// the merged assets of whatever app includes this module, so an app that wants its own content just leaves this out (or adds its own files).
android {
    namespace = "app.plait.forge.content"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 31 }
    publishing { singleVariant("release") { withSourcesJar() } }
}

afterEvaluate {
    publishing {
        publications {
            register<MavenPublication>("release") {
                from(components["release"])
                groupId = "app.plait.forge"; artifactId = "forge-content"; version = "0.3.0"
                pom { name.set("Widget Forge content"); description.set("Designs, icon sets, emoji, wallpapers and the cut-out model for the Widget Forge engine"); licenses { license { name.set("Apache-2.0"); url.set("https://www.apache.org/licenses/LICENSE-2.0") } } }
            }
        }
    }
}
