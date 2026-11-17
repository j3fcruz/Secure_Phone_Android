pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "PatronHubSecurePhone"

include(":app")
include(":core:common", ":core:crypto", ":core:security", ":core:database",
        ":core:permissions", ":core:telecom", ":core:design")
include(":feature:dialer", ":feature:calls", ":feature:contacts", ":feature:favorites",
        ":feature:blocking", ":feature:privacy", ":feature:settings")
