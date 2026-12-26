import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.room3")
}

android {
    namespace = "dev.djabari.growingexpensetracker"
    compileSdk { version = release(37) { minorApiLevel = 2 } } // Compose 1.13 needs at least 37.1.

    defaultConfig {
        applicationId = "dev.djabari.growingexpensetracker"
        minSdk = 26 // The calculation core uses java.time, which Android has from API 26.
        targetSdk = 37
        versionCode = 1
        versionName = "1" // The release workflow only accepts the tag v1 for this.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Set by the release workflow. Without a key, a release build is unsigned and can't be installed.
    val keystore = System.getenv("KEYSTORE_FILE")
    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "release"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests.isIncludeAndroidResources = true } // Robolectric needs them.
}

// The schema of every database version is kept in git, so migrations can be tested.
room3 { schemaDirectory("$projectDir/schemas") }

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

dependencies {
    implementation(project(":calculation"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("androidx.room3:room3-runtime:3.0.3")
    ksp("androidx.room3:room3-compiler:3.0.3")

    // Robolectric runs the database tests on the JVM, without an emulator.
    testImplementation(kotlin("test-junit"))
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")

    // Screen tests, on an emulator.
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

tasks.withType<Test>().configureEach {
    testLogging { events("passed", "failed"); showStandardStreams = true }
}

// What the release contains, so a test can check that the app names all of it in its licenses.
androidComponents {
    onVariants(selector().withBuildType("release")) { release ->
        val groups = release.runtimeConfiguration.incoming.resolutionResult.rootComponent.map { root ->
            fun ResolvedComponentResult.all(seen: MutableSet<ResolvedComponentResult>): Set<ResolvedComponentResult> {
                if (seen.add(this)) dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { it.selected.all(seen) }
                return seen
            }
            root.all(mutableSetOf()).map { it.id }.filterIsInstance<ModuleComponentIdentifier>().map { it.group }.distinct().sorted().joinToString(",")
        }
        tasks.withType<Test>().configureEach { jvmArgumentProviders.add { listOf("-DreleaseGroups=${groups.get()}") } }
    }
}
