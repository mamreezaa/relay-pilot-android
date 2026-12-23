plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val serverUrl = providers.gradleProperty("serverUrl").getOrElse("http://localhost:8090")
// The network security config allows plain HTTP only to these two hosts.
require(Regex("""http://(localhost|127\.0\.0\.1)(:\d{1,5})?""").matches(serverUrl)) {
    "serverUrl is \"$serverUrl\", but it must be http://localhost or http://127.0.0.1, with or without a port, " +
        "for example http://localhost:9000"
}

android {
    namespace = "com.relaypilot.todo"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.relaypilot.todo"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
