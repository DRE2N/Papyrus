pluginManagement {
    includeBuild("../paperweight")
    repositories {
        gradlePluginPortal()
        mavenLocal()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("io.papermc.papercut.settings") version "0.0.1-SNAPSHOT"
}

if (!file("papyrus-server/build.gradle.kts").exists() || !file("papyrus-api/build.gradle.kts").exists()) {
    error("The sources are not set up yet, run: papercutw apply")
}

rootProject.name = "papyrus"

include("papyrus-api")
include("papyrus-server")

include("paper-checkstyle")
