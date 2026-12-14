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
        // The MIDI player's synthesiser (JSyn) is only published here.
        maven("https://jitpack.io") { content { includeGroup("com.github.philburk") } }
    }
}

rootProject.name = "Sonara"
include(":app")
