import java.util.zip.ZipFile

plugins {
    `java-library`
    `maven-publish`
}

group = rootProject.group
version = rootProject.version
base.archivesName = "wiremc-paper"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    api(project(":common"))

    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    testImplementation("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }

    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
}

tasks.test { useJUnitPlatform() }

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("plugin.yml") { expand("version" to project.version) }
}

// Bukkit does not load nested dependency jars: put common's classes in the plugin.
val commonJar = project(":common").tasks.named<Jar>("jar")
tasks.jar {
    from(commonJar.map { zipTree(it.archiveFile.get().asFile) }) {
        exclude("META-INF/MANIFEST.MF")
        exclude("META-INF/LICENSE-wiremc")
    }
}

val pluginJar = tasks.jar.flatMap { it.archiveFile }
val verifyPluginJar by tasks.registering {
    group = "verification"
    inputs.file(pluginJar)
    doLast {
        ZipFile(pluginJar.get().asFile).use { jar ->
            for (entry in listOf("plugin.yml", "config.yml",
                "ua/dscss2/wiremc/paper/WireMCPlugin.class",
                "ua/dscss2/wiremc/paper/WireMCService.class",
                "ua/dscss2/wiremc/WireNetwork.class")) {
                check(jar.getEntry(entry) != null) { "Missing plugin entry: $entry" }
            }
            val descriptor = jar.getInputStream(jar.getEntry("plugin.yml")).bufferedReader().use { it.readText() }
            check(!descriptor.contains("\u0024{")) { "Unexpanded plugin.yml" }
            check(descriptor.contains("version: '${project.version}'")) { "Incorrect plugin version" }
        }
    }
}
tasks.check { dependsOn(verifyPluginJar) }

publishing {
    publications.create<MavenPublication>("mavenJava") {
        from(components["java"])
        artifactId = "wiremc-paper"
    }
}
