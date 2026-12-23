stonecutter active "26.4.1"

stonecutter parameters {
    replacements {
        string(current.parsed < "26.1") {
            replace("ServerboundPlayChannelEvents", "C2SPlayChannelEvents")
        }
        string(current.parsed < "1.21.11") {
            replace("Identifier", "ResourceLocation")
        }
    }
}

// Aggregate tasks are independent of the active IDE version.
tasks.register("buildAll") {
    group = "build"
    dependsOn(subprojects.map { "${it.path}:build" })
}
tasks.register("cleanAll") {
    group = "build"
    dependsOn(subprojects.map { "${it.path}:clean" })
}

tasks.register("publishAllGitHubPackages") {
    group = "publishing"
    dependsOn(subprojects.map { "${it.path}:publishMavenJavaPublicationToGitHubPackagesRepository" })
}
