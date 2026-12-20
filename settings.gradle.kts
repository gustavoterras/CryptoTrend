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
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "CryptoTrend"
include(":app")
include(":core:dsm")
include(":core:navigation")
include(":core:network")
include(":core:database")
include(":core:common")
include(":data:coingecko")
include(":data:coinbase")
include(":data:rssfeeds")
include(":data:onchain")
include(":data:market")
include(":feature:favorites")
include(":feature:feeds")
include(":feature:coins")
include(":feature:search")
include(":feature:portfolio")
include(":feature:simbot")
