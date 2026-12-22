plugins {
    `java-library`
    `maven-publish`
}

group = rootProject.group
version = rootProject.version
base.archivesName = "wiremc-common"

repositories {
    mavenCentral()
}

dependencies {
    // JsonElement is exposed by PacketEnvelope, so Gson is part of the API.
    api("com.google.code.gson:gson:2.15.0")
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    // One build JDK for the whole matrix; --release keeps common usable on 21.
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
}

tasks.test { useJUnitPlatform() }

publishing {
    publications.create<MavenPublication>("mavenJava") {
        from(components["java"])
        artifactId = "wiremc-common"
    }
}
