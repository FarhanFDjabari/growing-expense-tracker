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
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "dev.djabari.growingexpensetracker" // Only of the code. Android knows the app by the applicationId.
    compileSdk { version = release(37) { minorApiLevel = 2 } } // Compose 1.13 needs at least 37.1.

    defaultConfig {
        applicationId = "dev.djabari.expensetracker" // Also in both shortcuts.xml. Up to 3.6 it was dev.djabari.growingexpensetracker.
        minSdk = 26 // The calculation core uses java.time, which Android has from API 26.
        targetSdk = 37
        versionCode = 13
        versionName = "3.7" // The release workflow only accepts the tag v3.7 for this.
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

    // Leaves out what the app doesn't use of its libraries, which is most of them.
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }

    // A build for testing is an app of its own, so it can be next to the released one, which has another key.
    buildTypes.getByName("debug") { applicationIdSuffix = ".dev" }
    // What a release will be, to try on a phone before there is one: as small, but next to the released app.
    buildTypes.create("preview") {
        initWith(buildTypes.getByName("release"))
        applicationIdSuffix = ".dev"
        signingConfig = signingConfigs.getByName("debug")
    }
    sourceSets.getByName("preview") { res.directories += "src/debug/res" }

    buildFeatures { compose = true }

    // Not the translations of libraries into languages the app itself doesn't have.
    bundle.language.enableSplit = false // The user can choose another one than the phone has.
    androidResources.localeFilters += listOf("en", "in")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests.isIncludeAndroidResources = true } // Robolectric needs them.
}

// The schema of every database version is kept in git, so migrations can be tested.
room3 { schemaDirectory("$projectDir/schemas") }

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

// Hilt reads the Kotlin classes it generates code for, and its own copy of the library for that doesn't know Kotlin 2.5 yet.
configurations.configureEach {
    if (name.startsWith("hiltAnnotationProcessor") || name.startsWith("ksp")) resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0")
}

dependencies {
    implementation(project(":calculation"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.navigation3:navigation3-runtime:1.2.2")
    implementation("androidx.navigation3:navigation3-ui:1.2.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("androidx.room3:room3-runtime:3.0.3")
    implementation("androidx.exifinterface:exifinterface:1.4.2") // Which way up a photo is, for Android 8.
    ksp("androidx.room3:room3-compiler:3.0.3")
    implementation("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-compiler:2.61")
    implementation("com.google.android.gms:play-services-auth:22.0.0") // Asks the user for access to Google Drive.
    // What an assistant such as Gemini can do in this app, on Android 16 and newer. See APP_FUNCTIONS.md.
    implementation("androidx.appfunctions:appfunctions:1.0.0")
    ksp("androidx.appfunctions:appfunctions-compiler:1.0.0")
    // Gemini Nano. It reports its use to Google, so nothing of it may start before the user turns it on. See Nano.kt.
    implementation("com.google.mlkit:genai-prompt:1.0.0")
    // Reads the text of a receipt on the phone. Google Play services has the model, so the app stays small. It reports its
    // use to Google as well, and only starts with the first receipt. See RECEIPTS.md.
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.2")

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
