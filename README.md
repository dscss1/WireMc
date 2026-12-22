# WireMC

Typed packets between Fabric client mods and Bukkit/Paper plugins, with events,
request/response calls, annotations, and optional server packet signing.

Install WireMC once on the server. Your plugins get its shared network through
Bukkit's `ServicesManager`; WireMC manages channels and player sessions.

## Documentation

- **[Usage guide](docs/usage.md)** — a complete client/server example, shared packets, annotations, replies, events, lifecycle, configuration, and troubleshooting.
- **[GitHub Packages](docs/github-packages.md)** — dependencies on another computer, credentials, snapshots, and publishing.
- **[Contributing](CONTRIBUTING.md)** — development and contribution policy.

## Quick example

A packet in your shared module:

```java
@WirePacket("example:message")
public record Message(String text) implements Packet {}
```

A handler in your server plugin:

```java
public final class MessageHandlers {
    @WireHandler
    public void receive(PacketContext<Player> context, Message packet) {
        context.reply(new Message("Reply: " + packet.text()));
    }
}
```

Register it in your plugin's `onEnable`:

```java
WireMCService service = getServer().getServicesManager().load(WireMCService.class);
if (service == null) throw new IllegalStateException("WireMC is unavailable");
service.registerHandlers(this, new MessageHandlers());
```

Declare `depend: [WireMC]` in your plugin's `plugin.yml`. On the Fabric side,
register the same packet before connecting:

```java
var network = FabricNetwork.getNetwork();
network.registerPackets(Message.class);
```

Then, from `FabricNetworkEvents.READY`:

```java
network.request(connection, new Message("Hello"), Message.class)
        .thenAccept(reply -> client.execute(() -> System.out.println(reply.text())));
```

The [usage guide](docs/usage.md) provides complete classes with imports, readiness
callbacks, error handling, and separate request/reply packet types.

## Install

Build with **JDK 25**:

```bash
./gradlew build
```

Copy `paper/build/libs/wiremc-paper-1.0-SNAPSHOT.jar` into the server's `plugins/`
directory and restart. Common classes are already included. The plugin targets
Bukkit API 1.21 and is compiled against Paper's API.

Install the matching
`fabric/versions/<version>/build/libs/wiremc-fabric-1.0-SNAPSHOT+mc<version>.jar`
and Fabric API in the client's `mods/` directory. Do not install `-sources.jar`.

Fabric targets: `1.21.1`, `1.21.11`, `26.1`, `26.1.1`, `26.1.2`, `26.2`,
`26.3`, `26.4`, `26.4.1`.

```bash
./gradlew :paper:build
./gradlew :fabric:26.4.1:build
./gradlew :fabric:26.4.1:runClient
```

Select JDK 25 as IntelliJ IDEA's Gradle JVM and reload the Gradle project. Run
clients through the Gradle `runClient` task. Personal `.run` and `.idea` files
are excluded from Git.

## What is included?

| Module | Purpose |
| --- | --- |
| `common` | Packets, annotations, serialization, RPC, sessions, and signing support |
| `paper` | Standalone plugin, Bukkit service, lifecycle events, and `/wiremc status` |
| `fabric` | Client networking, channel readiness, and lifecycle events |

`service.registerHandlers(owner, instances...)` discovers annotated methods and
registers their packet types. On plugin disable, owned registrations are removed
and related requests are cancelled. Use your own namespace for packet IDs.

The default RPC timeout is five seconds. Receive limits and server timeout are
configurable. `/wiremc status` requires `wiremc.admin`, granted to operators by
default. See the [usage guide](docs/usage.md) before enabling signing or sending
packets during connection setup.

## License

WireMC is available under the [MIT License](LICENSE).

## Our stance on AI

We are against using generative AI for project contributions. We value original
work, human judgment, and contributors who understand and take responsibility
for their changes. See [CONTRIBUTING.md](CONTRIBUTING.md).
