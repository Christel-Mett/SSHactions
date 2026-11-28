// Top-level build file where you can add configuration options common to all sub-projects/modules.

// AGP 9 bringt eine ältere Kotlin-Version mit. Diese Zeile hebt das eingebaute Kotlin
// auf die Version aus libs.versions.toml (so von Google für AGP 9 beschrieben).
buildscript {
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.aboutlibraries.android) apply false
}
