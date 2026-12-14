pluginManagement {
    repositories { google(); gradlePluginPortal(); mavenCentral() }
}
dependencyResolutionManagement {
    repositories {
        // Google's mirror of Maven Central, only for Robolectric (screenshot tests): its
        // large native-graphics jar is often rate-limited on Maven Central itself.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            content { includeGroup("org.robolectric") }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "shabbat-silent"
include(":engine", ":app")
