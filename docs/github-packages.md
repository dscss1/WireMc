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

The Paper publication references common transitively. The standalone Paper JAR
also contains common classes so Bukkit can load it without another library
loader. The Fabric mod is still built through its version-specific Gradle task;
this workflow publishes the common and Paper libraries.

## Publishing through GitHub Actions

The [Publish GitHub Packages workflow](../.github/workflows/publish-packages.yml)
uses JDK 25 and the repository's built-in `GITHUB_TOKEN` with `packages: write`.
No personal access token needs to be added as a repository secret.

- A push to `main` affecting library/build files publishes `1.0-SNAPSHOT`.
- Publishing a GitHub Release uses its tag as the package version, stripping a leading `v`: `v1.0.0` becomes `1.0.0`.
- Actions → **Publish GitHub Packages** → **Run workflow** lets you enter a version explicitly.

The workflow checks common and Paper before uploading, and publishes common
before Paper. Concurrent runs are queued to avoid interleaving publications.
Use a new release version for each release; reuse SNAPSHOT versions for ongoing
development. A failed publication may have uploaded common before Paper failed;
inspect the workflow log before retrying an immutable release version.

Packages appear on the repository's **Packages** page after the workflow succeeds.
The workflow must be committed to GitHub before it can run.

## Using WireMC from another computer

GitHub's Maven registry requires authentication even for public packages.
Create a GitHub **personal access token (classic)** with `read:packages` and access
to the repository. See [GitHub's Gradle registry documentation](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-gradle-registry).

On each development computer, put the credentials in your user-level
`~/.gradle/gradle.properties`, outside your source repository:

```properties
gpr.user=YOUR_GITHUB_USERNAME
gpr.key=YOUR_CLASSIC_PERSONAL_ACCESS_TOKEN
```

Add the registry and dependency to the consuming project's `build.gradle.kts`:

```kotlin
repositories {
    mavenCentral()
    maven {
        name = "WireMCGitHubPackages"
        url = uri("https://maven.pkg.github.com/dscss1/wiremc")
        credentials {
            username = providers.gradleProperty("gpr.user").orNull
                ?: System.getenv("GITHUB_ACTOR")
            password = providers.gradleProperty("gpr.key").orNull
                ?: System.getenv("GITHUB_TOKEN")
        }
        content { includeGroup("ua.dscss2") }
    }
}

dependencies {
    compileOnly("ua.dscss2:wiremc-paper:1.0-SNAPSHOT")
}
```

Keep your normal Bukkit/Paper API dependency and repository as well. The WireMC
API is `compileOnly` because the installed WireMC plugin supplies its classes at
runtime. Do not shade another copy into your consumer plugin.

For a shared packet module or client code that only needs common:

```kotlin
dependencies {
    compileOnly("ua.dscss2:wiremc-common:1.0-SNAPSHOT")
}
```

Use `implementation` instead if you are writing a standalone Java application
that must supply common at runtime. For SNAPSHOT updates that Gradle has cached,
run your consumer build with `--refresh-dependencies`.

## Publishing from a development computer

For local uploads, use a classic token with `write:packages` and repository
access. Store it in the same user-level Gradle properties file, or set
`GITHUB_ACTOR` and `GITHUB_TOKEN` in your environment. Do not put credentials in
this repository or pass a real token on a command line.

```bash
./gradlew publishGitHubPackages
./gradlew publishGitHubPackages -PwiremcVersion=1.0.0
```

The default target is `dscss1/WireMc`. A fork can override it with
`-PgithubRepository=owner/repository`; GitHub Actions automatically supplies its
own repository through `GITHUB_REPOSITORY`.

An ordinary build does not require credentials. `validateGitHubPackages` checks
publication settings without printing the username or token. Publication tasks
run that check and the corresponding module's verification tasks before upload.

For a local-only publication without GitHub credentials:

```bash
./gradlew :common:publishToMavenLocal :paper:publishToMavenLocal
```

That writes to the local Maven repository and does not make the packages
available to other computers.
