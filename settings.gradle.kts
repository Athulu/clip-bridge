pluginManagement {
    repositories {
        google()
        // Lustro Maven Central od Google. Samo Maven Central odrzuca część zapytań z maszyn CI (błąd 429).
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        // Lustro Maven Central od Google. Samo Maven Central odrzuca część zapytań z maszyn CI (błąd 429).
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "clip-bridge"
include(":app")
