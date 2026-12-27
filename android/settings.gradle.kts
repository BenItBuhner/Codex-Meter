pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("vendor/m2") }
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        maven("https://jitpack.io")
        exclusiveContent {
            forRepository { maven("https://packages.jetbrains.team/maven/p/cmp/dev") }
            filter { includeGroup("org.jetbrains.skiko") }
        }
        maven("https://maven.pkg.github.com/tribalfs/oneui-design") {
            credentials {
                username = System.getenv("GH_USERNAME") ?: "cached-build"
                password = System.getenv("GH_ACCESS_TOKEN") ?: "cached-build"
            }
        }
    }
}

rootProject.name = "Codex-Meter"
include(":app")
include(":shared")
include(":wear")
include(":oneui9compat")
include(":glass")
