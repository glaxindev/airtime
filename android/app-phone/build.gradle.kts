plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

fun property(name: String) = providers.gradleProperty("airtime.$name").get()

android {
    namespace = "app.airtime.phone"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = property("applicationId")
        minSdk = 24
        targetSdk = 37
        versionCode = property("versionCode").toInt()
        versionName = property("versionName")
        // Off for Google Play, because the public list is not checked there.
        buildConfigField("boolean", "INCLUDE_FREE_CHANNELS", property("includeFreeChannels"))
        buildConfigField("String", "TEST_SERVER", "\"${property("testServer")}\"")
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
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
    implementation(project(":check"))
}
