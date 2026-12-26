// Versions are set once here. The Android plugin brings an older Kotlin of its own;
// listing Kotlin next to it makes both modules use this version.
plugins {
    id("com.android.application") version "9.5.3" apply false
    kotlin("jvm") version "2.5.0" apply false
    kotlin("plugin.compose") version "2.5.0" apply false
    kotlin("plugin.serialization") version "2.5.0" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
    id("androidx.room3") version "3.0.3" apply false
    id("com.google.dagger.hilt.android") version "2.61" apply false
}
