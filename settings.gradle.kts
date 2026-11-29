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
        mavenCentral()
        // LibretroDroid (motor de emulación) se publica en JitPack.
        maven("https://jitpack.io")
    }
}
rootProject.name = "krnlarcade"
include(":app")
