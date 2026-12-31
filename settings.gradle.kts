pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        // JetBrains cache redirector avoids shared-IP 429 rate limits on Maven Central
        maven {
            url = uri("https://cache-redirector.jetbrains.com/maven-central")
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven {
            url = uri("https://cache-redirector.jetbrains.com/maven-central")
        }
        mavenCentral()
    }
}

rootProject.name = "MikaGameSpace"
include(":app")
