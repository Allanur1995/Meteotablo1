pluginManagement {
  repositories {
    mavenCentral()
    gradlePluginPortal()
    google()
  }
  plugins {
    kotlin("jvm") version "2.2.10"
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    mavenCentral()
    google()
  }
}

rootProject.name = "MeteotabloWindows"
