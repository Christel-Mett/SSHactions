plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    // Erzeugt beim Bauen die Liste der Open-Source-Lizenzen (res/raw/aboutlibraries.json)
    alias(libs.plugins.aboutlibraries.android)
}

android {
    namespace = "de.mymadworld.sshactions"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "de.mymadworld.sshactions"
        minSdk = 29
        targetSdk = 37
        versionCode = 3
        versionName = "1.1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        // Debug mit eigener Paketkennung, damit Debug- und Release-Version nebeneinander installiert sein können
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    // Kein von Google verschlüsselter Abhängigkeits-Block in APK/Bundle (F-Droid verlangt das)
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// Lizenzliste (AboutLibraries): kein Netzzugriff beim Bauen (F-Droid); die Lizenztexte liegen
// stattdessen unter app/config/licenses/ (Pfad relativ zum Modul)
aboutLibraries {
    offlineMode = true
    collect {
        configPath = file("config")
    }
}

// Room schreibt beim Bauen das Datenbank-Schema je Version als JSON nach app/schemas/
// (wird mitgeführt, damit Migrationen nachvollziehbar und prüfbar sind)
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Name der erzeugten APK, z. B. SSHactions-1.0-release.apk
base {
    archivesName = "SSHactions-${android.defaultConfig.versionName}"
}

dependencies {
    // SSH actions: Datenbank (Room)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // SSH actions: ViewModel und Navigation für Compose
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)

    // SSH actions: SSH-Verbindungen
    implementation(libs.jsch)
    // Ed25519 (Schlüssel erzeugen, anmelden, Host-Keys); JSch lädt es zur Laufzeit
    implementation(libs.bouncycastle)

    // SSH actions: Homescreen-Widgets für einzelne actions
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.work.runtime.ktx)
}