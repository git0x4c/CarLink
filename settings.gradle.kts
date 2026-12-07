pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "CarPlayLegacy44"

// Launcher APK for Android 4.3 / 4.4+ (API 18/19+) head units.
include(":mobile")

// Native-View UI, session host, auto-connect orchestration, and audio/video glue.
include(":common")

// Wireless/USB CarPlay, AirPlay, iAP2 protocol engine, and API-18 JNI fast paths.
include(":shared")

// Vendored JmDNS 3.6.3 with Android 4.3/4.4 multicast-socket ordering fixes.
include(":jmdns")
