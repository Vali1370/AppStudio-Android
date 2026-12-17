pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven {
            name = "MavenCentralGoogleMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2")
        }
        mavenCentral()
    }
}
rootProject.name = "AppStudio"
include(":app", ":base-shell")

include(":build-engine")
include(":build-tools:android-stubs")
include(":build-tools:common")
include(":build-tools:build-logic")
include(":build-tools:javac")
include(":build-tools:jaxp:jaxp-internal")
include(":build-tools:jaxp:xml")
include(":build-tools:kotlinc")
include(":build-tools:logging")
include(":build-tools:manifmerger")
include(":build-tools:project")
