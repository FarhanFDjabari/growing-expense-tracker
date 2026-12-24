import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("plugin.compose")
}

android {
    namespace = "com.farhanfdjabari.growingexpensetracker"
    compileSdk { version = release(37) { minorApiLevel = 2 } } // Compose 1.13 needs at least 37.1.

    defaultConfig {
        applicationId = "com.farhanfdjabari.growingexpensetracker"
        minSdk = 26 // The calculation core uses java.time, which Android has from API 26.
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

dependencies {
    implementation(project(":calculation"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
}
