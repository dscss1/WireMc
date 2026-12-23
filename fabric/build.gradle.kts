import java.util.zip.ZipFile
import groovy.json.JsonSlurper

plugins {
    id("dev.kikugie.loom-back-compat")
    `maven-publish`
}

group = rootProject.group
version = "${rootProject.version}+mc${sc.current.version}"
base.archivesName = "wiremc-fabric"
val minecraftVersion = sc.current.version
val requiredJava = if (sc.current.parsed >= "26.1") 25 else 21

repositories {
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    // Does nothing for unobfuscated Minecraft 26.x.
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")
    implementation(project(":common")) {
        // Keep the development runtime consistent with the distributed mod:
        // Minecraft provides Gson; common uses only its long-standing API.
        exclude(group = "com.google.code.gson", module = "gson")
    }
    // include is non-transitive: embed common, but use Minecraft's own Gson.
    include(project(":common"))
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

loom {
    fabricModJsonPath = rootProject.file("fabric/src/main/resources/fabric.mod.json")
    runs {
        named("client") {
            // Separate saves/options/mods between Minecraft versions.
            runDir(rootProject.file("fabric/run/$minecraftVersion").absolutePath)
            ideConfigGenerated(true)
        }
    }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    sourceCompatibility = JavaVersion.toVersion(requiredJava)
    targetCompatibility = JavaVersion.toVersion(requiredJava)
    withSourcesJar()
}
tasks.withType<JavaCompile>().configureEach {
    options.release = requiredJava
    options.encoding = "UTF-8"
}
tasks.test { useJUnitPlatform() }

val metadata = mapOf(
    "version" to project.version.toString(),
    "minecraft" to minecraftVersion,
    "java" to requiredJava.toString(),
    "loader" to sc.properties["deps.fabric_loader"],
    "fabric_api" to sc.properties["deps.fabric_api"]
)
tasks.processResources {
    inputs.properties(metadata)
    filesMatching("fabric.mod.json") { expand(metadata) }
}

// Check the distributable (remapJar on 1.21.x, jar on 26.x), not a dev jar.
val modJar = loomx.modJar.flatMap { it.archiveFile }
val verifyModJar by tasks.registering {
    group = "verification"
    description = "Checks version metadata and the embedded common library."
    inputs.file(modJar)
    doLast {
        ZipFile(modJar.get().asFile).use { jar ->
            val json = jar.getInputStream(requireNotNull(jar.getEntry("fabric.mod.json")))
                .bufferedReader().use { it.readText() }
            check(!json.contains("\u0024{")) { "Unexpanded fabric.mod.json" }
            val parsed = JsonSlurper().parseText(json) as Map<*, *>
            val dependencies = parsed["depends"] as Map<*, *>
            check(parsed["version"] == project.version.toString()) { "Wrong mod version" }
            check(dependencies["minecraft"] == minecraftVersion) { "Wrong Minecraft version" }
            check(dependencies["java"] == ">=$requiredJava") { "Wrong Java requirement" }
            check(jar.entries().asSequence().any {
                it.name.startsWith("META-INF/jars/wiremc-common-") && it.name.endsWith(".jar")
            }) { "common is missing from the distributable" }
        }
    }
}
tasks.check { dependsOn(verifyModJar) }

publishing {
    publications.create<MavenPublication>("mavenJava") {
        from(components["java"])
        artifactId = "wiremc-fabric"
        val libraryVersion = rootProject.version.toString()
        version = if (libraryVersion.endsWith("-SNAPSHOT")) {
            "${libraryVersion.removeSuffix("-SNAPSHOT")}-mc$minecraftVersion-SNAPSHOT"
        } else {
            "$libraryVersion-mc$minecraftVersion"
        }
    }
}
