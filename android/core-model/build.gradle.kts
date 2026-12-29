plugins { id("org.jetbrains.kotlin.jvm") }

kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}

// The web app's tests read the same files, so both apps must agree.
tasks.test {
    val fixtures = rootDir.resolve("../shared/fixtures")
    inputs.dir(fixtures)
    systemProperty("fixtures", fixtures.path)
}
