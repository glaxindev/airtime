plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

// Test streams and the device report, in an activity of their own. Release builds can leave the module out.
android {
    namespace = "app.airtime.check"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        minSdk = 24
        buildConfigField("String", "TEST_SERVER", "\"${providers.gradleProperty("airtime.testServer").get()}\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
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
