# GitHub Packages

WireMC publishes its Java libraries to the Maven registry attached to
[dscss1/WireMc](https://github.com/dscss1/WireMc).

Repository URL:

```text
https://maven.pkg.github.com/dscss1/wiremc
```

Published coordinates:

| Library | Dependency |
| --- | --- |
| Shared packets and annotations | `ua.dscss2:wiremc-common:<version>` |
| Bukkit service API and standalone plugin | `ua.dscss2:wiremc-paper:<version>` |
| Fabric mod for a specific Minecraft version | `ua.dscss2:wiremc-fabric:<version>-mc<minecraft>` |

The Paper publication references common transitively. The standalone Paper JAR
also contains common classes so Bukkit can load it without another library
loader. Fabric publications use the shared `wiremc-fabric` artifact ID and include
the Minecraft version in the Maven version;
for example, `ua.dscss2:wiremc-fabric:1.0-mc1.21.1-SNAPSHOT`.

Release versions follow `1.0.0-mc1.21.1`; snapshots follow
`1.0.0-mc1.21.1-SNAPSHOT`. The root `wiremcVersion` sets the library version
without the Minecraft suffix.

## Using the Fabric mod

Add the repository to your mod's `build.gradle.kts`:

```kotlin
repositories {
    maven("https://maven.pkg.github.com/dscss1/wiremc") {
        credentials {
            username = providers.gradleProperty("gpr.user").orNull
            password = providers.gradleProperty("gpr.key").orNull
        }
    }
}
```

Store credentials in user-level `~/.gradle/gradle.properties`. Downloads require
a classic GitHub token with `read:packages`.

For remapping Loom on Minecraft 1.21.x:

```kotlin
dependencies {
    modImplementation("ua.dscss2:wiremc-fabric:1.0-mc1.21.1-SNAPSHOT")
}
```

For unobfuscated Loom on Minecraft 26.x:

```kotlin
dependencies {
    implementation("ua.dscss2:wiremc-fabric:1.0-mc26.4.1-SNAPSHOT")
}
```

Declare `"wiremc": "*"` in your mod's `fabric.mod.json` dependencies. Players
still install WireMC and Fabric API alongside your mod.

## Publishing

The GitHub Actions workflow publishes common, Paper, and all supported Fabric
versions on matching pushes to `main`, published releases, or manual dispatch.
Release tags strip a leading `v`; manual dispatch accepts an explicit version.
The workflow uses the built-in `GITHUB_TOKEN` with `packages: write`.

For a local upload, configure `gpr.user` and `gpr.key` in user-level Gradle
properties, using a token with `write:packages`, then run:

```bash
./gradlew publishGitHubPackages -PwiremcVersion=1.0-SNAPSHOT
```

Build changes must reach GitHub before the updated workflow can publish them.
