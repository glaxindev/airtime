plugins { alias(libs.plugins.android.library); alias(libs.plugins.kotlin.compose) }

android {
    namespace = "app.airtime.design"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    api(libs.compose.foundation)
    api(libs.coil.compose)
    implementation(libs.activity.compose)
    implementation(libs.androidx.core)
}
