pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/")
        maven("https://maven.kikugie.dev/releases")
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10"
    // Selects remapping Loom for 1.21.x and non-remapping Loom for 26.x.
    id("dev.kikugie.loom-back-compat") version "0.4.3"
}

rootProject.name = "wiremc"
include("common", "paper", "fabric")

stonecutter {
    // Use a path: Stonecutter 0.10 resolves a ProjectDescriptor against the root.
    create("fabric") {
        versions("1.21.1", "1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1")
        vcsVersion = "26.4.1"
    }
}
