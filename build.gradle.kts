// Top-level build file where you can add configuration options common to all sub-projects/modules.

// AGP 9.5 compiles with its own built-in Kotlin 2.2.10 (9.6 moves to 2.4), too old to read libraries built with
// Kotlin 2.4 (the error "metadata version is 2.4.0"). Declaring a newer Kotlin Gradle plugin here
// makes AGP use it. Keep the version equal to `kotlin` in gradle/libs.versions.toml.
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.10")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}