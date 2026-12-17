pluginManagement {
    repositories {
        maven { url = uri("file:///home/hatch/workspace/tools/local-m2") }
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
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("file:///home/hatch/workspace/tools/local-m2") }
        google()
        mavenCentral()
    }
}

rootProject.name = "864 Real Feel"
include(":app")
