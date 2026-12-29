plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

// Screens for testing playback and importing on both apps. The designed screens replace them in Phases 4 and 5.
android {
    namespace = "app.airtime.check"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 24 }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Bundled clips. Make them with shared/test-streams/generate.mjs.
    sourceSets.getByName("main").assets.directories.add("../../shared/test-streams/bundle")
}

dependencies {
    api(project(":core-design"))
    implementation(project(":core-library"))
    implementation(project(":core-player"))
    api(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.media3.ui)
    implementation(libs.media3.ui.compose)
}
