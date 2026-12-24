import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.5.0"
}

repositories { mavenCentral() }

// Plain JVM 17 bytecode, no Android dependency, so the Android app can use it as is.
kotlin {
    explicitApi()
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}
tasks.withType<JavaCompile>().configureEach { options.release = 17 }

// The Java that Dafny makes from verification/Ledger.dfy. Tests only, never shipped.
sourceSets.test { java.srcDir(rootDir.resolve("verification/generated")) }

dependencies {
    testImplementation(kotlin("test"))
    testImplementation("org.dafny:DafnyRuntime:4.11.0")
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "failed"); showStandardStreams = true }
}
