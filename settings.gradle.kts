pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

@Suppress("UnstableApiUsage")
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://api.xposed.info/") { content { includeModule("de.robv.android.xposed", "api") } }
    }
}


rootProject.name = "LunaSnap"
include(":common")
include(":core")
include(":app")
include(":mapper")
include(":manager")