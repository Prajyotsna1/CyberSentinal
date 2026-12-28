pluginManagement {
    repositories {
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
        google()
        mavenCentral()
        exclusiveContent {
            forRepository { maven("https://jitpack.io") }
            filter {
                includeModule("cz.adaptech.tesseract4android", "tesseract4android")
                if (providers.gradleProperty("onPhoneTest").orNull == "true") {
                    includeModule("com.github.MuntashirAkon", "libadb-android")
                    includeModule("com.github.MuntashirAkon.spake2-java", "spake2-android")
                }
            }
        }
    }
}

rootProject.name = "ScamCallMonitor"
include(":app")
