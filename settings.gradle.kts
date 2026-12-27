pluginManagement {
    repositories {
        google()
        // Miroir officiel de Maven Central chez Google : l'original limite les téléchargements depuis GitHub.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Miroir officiel de Maven Central chez Google : l'original limite les téléchargements depuis GitHub.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}
rootProject.name = "Socle"
include(":app")
