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
include(":theory")
include(":engine")
include(":engine-android")
include(":playback")
include(":visual")
include(":visual-android")
include(":visual-lab")
include(":design")
include(":shots")
include(":data")
include(":samples")
include(":songs")
include(":feature:frequency")
include(":feature:settings")
include(":feature:songs")
