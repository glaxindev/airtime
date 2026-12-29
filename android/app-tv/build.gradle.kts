plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

fun property(name: String) = providers.gradleProperty("airtime.$name").get()

android {
    namespace = "app.airtime.tv"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = property("applicationId")
        minSdk = 24
        targetSdk = 37
        versionCode = property("versionCode").toInt()
        versionName = property("versionName")
        buildConfigField("String", "TEST_SERVER", "\"${property("testServer")}\"")
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Phase 1 only: lets the proof be installed by hand. Real signing arrives in Phase 7.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // The playback proof plays bundled clips. Make them with shared/test-streams/generate.mjs.
    sourceSets.getByName("main").assets.directories.add("../../shared/test-streams/bundle")
    androidResources { noCompress += listOf("ts", "mkv", "mp4", "webm") }
}

dependencies {
    implementation(project(":core-player"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.tv.material)
    implementation(libs.media3.ui)
    implementation(libs.media3.ui.compose)
}
