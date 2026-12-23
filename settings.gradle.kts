pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "Ressoa"

include(":app")
include(":benchmark")
include(":theory")
include(":engine")
include(":engine-android")
include(":playback")
include(":visual")
include(":visual-android")
include(":visual-lab")
include(":design")
include(":sound-ui")
include(":shots")
include(":data")
include(":samples")
include(":songs")
include(":share")
include(":studio")
include(":feature:create")
include(":feature:editor")
include(":feature:factory")
include(":feature:frequency")
include(":feature:notes")
include(":feature:play")
include(":feature:settings")
include(":feature:songs")
include(":feature:speaker")
