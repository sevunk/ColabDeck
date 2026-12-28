pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com[.]android.*"); includeGroupByRegex("androidx.*"); includeGroupByRegex("com[.]google[.]testing.*") } }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google { content { includeGroupByRegex("com[.]android.*"); includeGroupByRegex("androidx.*"); includeGroupByRegex("com[.]google[.]android.*"); includeGroupByRegex("com[.]google[.]testing.*") } }
        maven { url = uri("https://maven.mozilla.org/maven2/"); content { includeGroup("org.mozilla.geckoview") } }
        mavenCentral()
    }
}
rootProject.name = "ColabDeckSpike"
include(":app")
