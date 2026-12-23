import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository

plugins {
    base
}

group = "ua.dscss2"
version = providers.gradleProperty("wiremcVersion").orElse("1.0-SNAPSHOT").get()

val githubRepository = providers.gradleProperty("githubRepository")
    .orElse(providers.environmentVariable("GITHUB_REPOSITORY"))
    .orElse("dscss1/WireMc")
val githubUsername = providers.gradleProperty("gpr.user")
    .orElse(providers.environmentVariable("GITHUB_ACTOR"))
val githubToken = providers.gradleProperty("gpr.key")
    .orElse(providers.environmentVariable("GITHUB_TOKEN"))

val validateGitHubPackages by tasks.registering {
    group = "publishing"
    description = "Validates GitHub Packages settings without displaying credentials."
    doLast {
        require(githubRepository.get().matches(Regex("[A-Za-z0-9][A-Za-z0-9-]*/[A-Za-z0-9_.-]+"))) {
            "Set githubRepository to owner/repository."
        }
        require(project.version.toString().matches(Regex("[0-9][0-9A-Za-z.+_-]*"))) {
            "Set wiremcVersion to a version such as 1.0.0 or 1.0-SNAPSHOT."
        }
        require(!githubUsername.orNull.isNullOrBlank()) {
            "Set gpr.user in ~/.gradle/gradle.properties or set GITHUB_ACTOR."
        }
        require(!githubToken.orNull.isNullOrBlank()) {
            "Set gpr.key in ~/.gradle/gradle.properties or set GITHUB_TOKEN."
        }
    }
}

subprojects {
    tasks.withType<Jar>().configureEach {
        from(rootProject.file("LICENSE")) {
            into("META-INF")
            rename { "LICENSE-wiremc" }
        }
    }
    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            repositories {
                maven {
                    name = "GitHubPackages"
                    url = uri("https://maven.pkg.github.com/${githubRepository.get().lowercase()}")
                    credentials {
                        username = githubUsername.orNull
                        password = githubToken.orNull
                    }
                }
            }
            publications.withType<MavenPublication>().configureEach {
                pom {
                    name.set("WireMC ${project.name}")
                    description.set("Packet transport between Fabric clients and Bukkit plugins.")
                    url.set("https://github.com/${githubRepository.get()}")
                    licenses {
                        license {
                            name.set("MIT License")
                            url.set("https://opensource.org/license/mit")
                            distribution.set("repo")
                        }
                    }
                }
            }
        }
        tasks.withType<PublishToMavenRepository>().configureEach {
            if (name.endsWith("ToGitHubPackagesRepository")) {
                dependsOn(validateGitHubPackages, tasks.named("check"))
            }
        }
    }
}

// Publish common before paper, whose metadata references the common library.
project(":paper") {
    tasks.withType<PublishToMavenRepository>().configureEach {
        if (name.endsWith("ToGitHubPackagesRepository")) {
            mustRunAfter(":common:publishMavenJavaPublicationToGitHubPackagesRepository")
        }
    }
}

tasks.register("publishGitHubPackages") {
    group = "publishing"
    description = "Checks and publishes common, paper and all Fabric versions to GitHub Packages."
    dependsOn(":common:publishMavenJavaPublicationToGitHubPackagesRepository",
        ":paper:publishMavenJavaPublicationToGitHubPackagesRepository",
        ":fabric:publishAllGitHubPackages")
}

// The root is an aggregator, not an empty Java artifact.
tasks.named("build") {
    dependsOn(":common:build", ":paper:build", ":fabric:buildAll")
}
tasks.named("clean") {
    dependsOn(":common:clean", ":paper:clean", ":fabric:cleanAll")
}
