import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

fun property(name: String) = providers.gradleProperty("airtime.$name").get()

val checks = property("includeChecks").toBoolean()
/** The release key, from keystore.properties or from the environment. Neither is ever in Git. See docs/RELEASE.md. */
val keys = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
fun key(name: String, variable: String): String? = keys.getProperty(name) ?: providers.environmentVariable(variable).orNull?.ifBlank { null }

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
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }
    signingConfigs {
        key("storeFile", "AIRTIME_KEYSTORE")?.let { file ->
            create("release") {
                storeFile = rootProject.file(file)
                storePassword = key("storePassword", "AIRTIME_KEYSTORE_PASSWORD")
                keyAlias = key("keyAlias", "AIRTIME_KEY_ALIAS")
                keyPassword = key("keyPassword", "AIRTIME_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        // Lets tests open a source from the pretend provider. Empty in releases.
        val server = "\"${property("testServer")}\""
        debug { buildConfigField("String", "TEST_SERVER", server) }
        release {
            buildConfigField("String", "TEST_SERVER", if (checks) server else "\"\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug").also { logger.warn("No release key: this release build is signed with the debug key and is for testing only. See docs/RELEASE.md.") }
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
    // Test streams and the device report. Never in a real release.
    if (checks) implementation(project(":check")) else debugImplementation(project(":check"))
}
