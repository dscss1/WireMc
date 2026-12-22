plugins { base }

group = "ua.dscss2"
version = "1.0-SNAPSHOT"

tasks.named("build") { dependsOn(":common:build", ":paper:build") }
tasks.named("clean") { dependsOn(":common:clean", ":paper:clean") }
