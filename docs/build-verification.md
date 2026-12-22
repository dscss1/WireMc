# Build verification — December 22, 2026

## Result

The latest `./gradlew build --console=plain` completed with `BUILD SUCCESSFUL`:
104 tasks covering common, Paper, and all nine Fabric targets. All **52 tests**
passed: 20 common, 5 Paper, and 27 Fabric tests.

Environment: Linux, JDK 25, Gradle Wrapper 9.8.0, Loom 1.19.7. The local build
log is `/tmp/wiremc-packages-final-build.log`. Temporary logs are not repository
artifacts. JUnit XML/HTML reports are under each module or version's
`build/test-results/test` and `build/reports/tests/test` directories.

| Check | Result |
| --- | --- |
| JSON/UTF-8, events, and request/response routing | Passed |
| Session close, disconnect, reconnect, and pending-request cancellation | Passed |
| Successful handshake, signed communication, and readiness notification | Passed |
| Owner-specific packet/handler cleanup without affecting another owner | Passed |
| Cancellation for removed request and response types; packet registration after reload | Passed |
| Prevention of cross-owner handler replacement and registration during plugin unload | Passed |
| Ordered lifecycle events and cleanup of owned common listeners | Passed |
| Annotated packet metadata, handler discovery, and automatic request/reply routing | Passed |
| Batch validation without partial registration; duplicate IDs/handlers and ownership conflicts | Passed |
| Nonpublic/inherited methods, override handling, signature validation, and handler exception propagation | Passed |
| Configurable RPC timeout and independent per-session receive buckets | Passed |
| Configuration defaults, YAML settings, wrong types, and invalid limits | Passed |
| Bukkit messaging, player/channel lifecycle, and channel-aware READY events | Passed |
| Duplicate channel announcements and channel removal/re-registration | Passed |
| Status output, permission denial, tab completion, and stopped-service reporting | Passed |
| Key generation, persistence, POSIX permissions, and incomplete-pair handling | Passed |
| Fabric 1.21.1 and 1.21.11: compilation, remapping, payload tests, and packaged metadata | Passed |
| Fabric 26.1, 26.1.1, 26.1.2, 26.2, 26.3, 26.4, and 26.4.1: build, payload tests, and packaged metadata | Passed |
| Minecraft 26.4.1: loading WireMC and rendering the client interface | Passed in a bounded startup check |

## Standalone plugin and new APIs

`paper/build/libs/wiremc-paper-1.0-SNAPSHOT.jar` contains `plugin.yml`,
`config.yml`, `WireMCPlugin`, `WireMCService`, and common classes directly.
`verifyPluginJar` checks the entry point, API/common classes, and expanded version
metadata. The plugin publishes its adapter as `WireMCService` through Bukkit's
`ServicesManager` and unregisters it on shutdown.

Consumer packets use `service.register(owner, ...)`; `service.on(type, handler)`
inherits that packet's owner. The explicit-owner overload remains available.
The adapter test exercises inferred ownership, request/reply routing, cleanup,
and rejection before registration and after the owner has been unloaded. A consumer's `PluginDisableEvent` removes its packet
classes, handlers, and owned common listeners and cancels related pending RPCs.
A weak set prevents new registrations while Bukkit still reports the unloading
plugin as enabled, without retaining its class loader. Legacy ownerless common
APIs remain for client/custom/embedded use.

`@WirePacket` defines packet identity/direction and `@WireHandler` marks receiving
methods. `service.registerHandlers(owner, instances...)` discovers the supplied
instances, automatically registers their packet types, and keeps ownership for
cleanup. `registerPackets` handles additional annotated classes. Eight common
annotation tests cover routing, validation, inheritance, exceptions, and cleanup;
the Paper adapter test now uses annotated handlers through the service API.

`/wiremc status` reports counts and settings under `wiremc.admin` permission;
it does not display keys or player details. Startup configuration controls RPC
timeout and receive token-bucket capacity/refill. Existing files without the new
settings keep defaults; invalid settings fail startup.

Bukkit exposes `WireMCConnectedEvent`, `WireMCReadyEvent`, and
`WireMCDisconnectedEvent`. READY waits for the client's channel declaration and
any required handshake. Fabric exposes matching `FabricNetworkEvents` and
waits until after JOIN's initial channel registration before beginning an
exchange. Common `NetworkListener` callbacks track logical session readiness.

The first plugin startup creates Ed25519 keys in `plugins/WireMC/keys/` and later
starts reuse them. Signing defaults to disabled; key generation is independent
of that option.

## GitHub Packages verification

Publishing targets `https://maven.pkg.github.com/dscss1/wiremc` and includes
`wiremc-common` and `wiremc-paper`. Publication version can be overridden with
`-PwiremcVersion`; module metadata and POMs reference the same common version.

Checks completed locally:

- Full build and all 52 tests passed with the publishing configuration enabled.
- Both libraries were published to an isolated local Maven repository under `/tmp/wiremc-packages-m2`, using version `0.0.0-publication-check`.
- A separate Gradle consumer compiled a Bukkit handler using annotations and `WireMCService` from those published coordinates, without project dependencies.
- Missing publishing credentials produced the expected validation error before any upload.
- A publication dry run confirmed checks execute before uploads and common publishes before Paper.
- Workflow YAML, pinned action references, embedded Bash syntax, and documentation links were checked.
- Archived snapshots of the core and Bukkit feature commits were independently built/tested.

The local publication log is `/tmp/wiremc-packages-local.log`; the independent
consumer log is `/tmp/wiremc-packages-consumer.log`. See
[GitHub Packages](github-packages.md) for registry setup and authentication.
GitHub-hosted workflow results are available under the repository's Actions tab.

## Client startup check

The latest recorded bounded command, before the annotation API update, was:

```bash
timeout --signal=INT --kill-after=10s 30s ./gradlew :fabric:26.4.1:runClient --console=plain
```

The client loaded Minecraft 26.4.1, Fabric Loader 0.20.1, and WireMC, initialized
sound and texture atlases, and entered the interface render loop. The timer
ended the check with exit code 124, expected for a bounded run. The local log is
`/tmp/wiremc-improvements-client.log`.

The environment lacks the `flite` system library used by the narrator, and the
development account is not authorized for Microsoft/Realms services. Those
messages did not stop client startup; system libraries and account settings were
not changed.

## Limits

The JavaPlugin entry point, Bukkit DI registration, and lifecycle events have
not been exercised on a running Bukkit/Paper server. Paper tests use real Bukkit
interfaces and event classes with test implementations; common tests connect
real `WireNetwork` instances through in-memory transports. A complete exchange
between a running Fabric client and a real Paper server remains untested.

Other Minecraft targets were built and tested without launching their graphical
clients. All tests ran on Java 25; common, Paper, and Fabric 1.21.x use
`--release 21`, but were not separately executed on Java 21.

Application consumers still need matching client/server packet registrations.
Gradle's future Gradle 10 compatibility warnings and Loom's `1.0-SNAPSHOT`
version warning do not block the current build. Git history has been initialized and split into themed commits for GitHub.
