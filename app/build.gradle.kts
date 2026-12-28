plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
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
        // Podniesienie „1.0” publikuje wydanie na GitHubie. Wymaga opisu w docs/releases.
        versionName = "1.0.$versionCode"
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
            // Emulator w CI. Silnik zajmuje ponad 50 MB na każdy typ procesora.
            ndk { abiFilters += "x86_64" }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk { abiFilters += "arm64-v8a" }
            signingConfig = signingConfigs.findByName("release")
        }
        // Wydanie z 500 sztucznymi wpisami do mierzenia płynności listy na telefonie.
        // Ma osobny identyfikator i nie ma silnika, więc niczego nie pobiera.
        create("perf") {
            initWith(getByName("release"))
            applicationIdSuffix = ".perf"
            matchingFallbacks += "release"
        }
    }

    // Biblioteki mają teksty w kilkudziesięciu językach.
    androidResources { localeFilters += listOf("en", "pl") }

    // Język zmienia się w aplikacji, więc paczka musi mieć wszystkie naraz.
    bundle { language { enableSplit = false } }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // Silnik uruchamia Pythona i ffmpeg jako osobne programy, więc muszą leżeć na dysku.
        jniLibs.useLegacyPackaging = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        // Te reguły zależą od daty, a nie od kodu: psułyby testy po każdej nowej wersji bibliotek.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
        // Wydanie jest tylko na telefon, a wersja na Chromebooki podwoiłaby rozmiar APK.
        disable += "ChromeOsAbiSupport"
    }

    // Testy migracji tworzą bazę w starszych wersjach na podstawie tych opisów.
    sourceSets.named("androidTest") { assets.directories.add("schemas") }

    // Klasy Androida, takie jak Log, nic nie robią w testach jednostkowych.
    testOptions.unitTests.isReturnDefaultValues = true
}

androidComponents {
    onVariants(selector().withBuildType("perf")) { it.packaging.jniLibs.excludes.add("**") }
}

// Opis każdej wersji bazy trafia do repozytorium. Na nim opierają się testy migracji.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    constraints {
        implementation(libs.serialization.core) {
            because("room-testing nie działa ze starszą, a testy dostają wersję z aplikacji")
        }
    }

    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)

    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)
    implementation(libs.work.runtime)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.json)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.coroutines.android)
    debugImplementation(libs.compose.ui.test.manifest)
}
