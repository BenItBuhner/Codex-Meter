pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}

// Repository credentials for the fallback Maven repo: trimmed, and a control character fails the build.
fun repoCredential(name: String): String {
    val value = System.getenv(name)?.trim().orEmpty()
    if (value.any { it.code < 0x20 || it.code == 0x7f }) {
        throw GradleException("$name contains a control character; check the value passed to the build.")
    }
    return value.ifEmpty { "cached-build" }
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
                username = repoCredential("GH_USERNAME")
                password = repoCredential("GH_ACCESS_TOKEN")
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
