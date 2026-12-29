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
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = property("versionCode").toInt()
        versionName = property("versionName")
        // Off for Google Play, because the public list is not checked there.
        buildConfigField("boolean", "INCLUDE_FREE_CHANNELS", property("includeFreeChannels"))
        // Lets tests open a source from the mock provider. Off in store builds.
        buildConfigField("String", "TEST_SERVER", if (property("includeChecks").toBoolean()) "\"${property("testServer")}\"" else "\"\"")
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Until Phase 7: lets test builds be installed by hand. Real signing arrives in Phase 7.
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
    androidResources { noCompress += listOf("ts", "mkv", "mp4", "webm") }
}

dependencies {
    implementation(project(":core-design"))
    implementation(project(":core-library"))
    implementation(project(":core-player"))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.paging.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.media3.ui.compose)
    implementation(libs.profileinstaller)
    implementation(libs.ktor.server.cio)
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    // Test streams and the hidden device report. Left out of store builds.
    if (property("includeChecks").toBoolean()) implementation(project(":check"))
}
