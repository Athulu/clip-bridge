plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Klucz podpisu przychodzi ze zmiennych środowiskowych (w CI z sekretów repozytorium).
// Bez nich wydanie buduje się niepodpisane i nie da się go zainstalować na telefonie.
val keystorePath = providers.environmentVariable("CLIPBRIDGE_KEYSTORE_FILE").orNull

android {
    namespace = "pl.clipbridge.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "pl.clipbridge.app"
        minSdk = 29
        targetSdk = 37
        // Numer rośnie z każdym przebiegiem CI, więc nowszy APK zawsze aktualizuje starszy.
        versionCode = providers.environmentVariable("CLIPBRIDGE_VERSION_CODE").orNull?.toInt() ?: 1
        versionName = "0.1.$versionCode"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = providers.environmentVariable("CLIPBRIDGE_KEYSTORE_PASSWORD").get()
                keyAlias = "clipbridge"
                // Magazyn PKCS12 ma jedno hasło dla pliku i klucza.
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        debug {
            // Osobny identyfikator: wersja testowa nie rusza zainstalowanej aplikacji.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        // Te reguły zależą od daty, a nie od kodu: psułyby testy po każdej nowej wersji bibliotek.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)

    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.compose.ui.test.manifest)
}
