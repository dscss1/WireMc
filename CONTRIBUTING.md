# Contributing to WireMC

Contributions should solve a concrete problem and include enough context for a
maintainer to review the change.

## AI policy

We are against using generative AI to produce project contributions. Do not
submit AI-generated code, documentation, artwork, issues, or review comments.
Write your own contributions and be prepared to explain their behavior, design,
and validation. Do not claim authorship of generated material.

This policy states what we expect from contributions; it makes no claim that
historical repository content has been audited for AI use.

## Before making a change

Read the [README](README.md) to understand the standalone plugin, shared Bukkit
service, and Fabric client lifecycle. Keep packet registration and behavior
consistent across client and server. Use your own namespace for application
packet IDs.

For a bug report, include the Minecraft version, server software, Java version,
WireMC version, reproduction steps, and the relevant exception or log excerpt.
Remove private keys and account credentials from reports.

## Development

Use JDK 25 and the checked-in Gradle Wrapper:

```bash
./gradlew :common:test :paper:test
./gradlew build
```

Add regression coverage when changing packet behavior, session lifecycle, or
request/response handling. A documentation-only change does not require a full
build; check the referenced API names, examples, and relative links instead.

## Pull requests

Explain the problem, the resulting behavior, and how the change was checked.
State any versions or runtime scenarios you could not test. Keep unrelated
changes separate and update the documentation when configuration or public APIs
change.

## Package publication

See [GitHub Packages](docs/github-packages.md) for registry coordinates, release
versions, workflow triggers, and credentials. Local builds require no GitHub
token. Keep tokens in user-level Gradle properties or environment variables.
