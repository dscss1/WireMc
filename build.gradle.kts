plugins {
    base
}

group = "ua.dscss2"
version = "1.0-SNAPSHOT"

// The root is an aggregator, not an empty Java artifact.
tasks.named("build") {
    dependsOn(":common:build", ":paper:build", ":fabric:buildAll")
}
tasks.named("clean") {
    dependsOn(":common:clean", ":paper:clean", ":fabric:cleanAll")
}
