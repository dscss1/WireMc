# WireMC

WireMC connects Fabric client mods to Bukkit/Paper plugins through Minecraft's
plugin messaging channel. It provides typed Java packets, event handlers,
request/response calls, connection sessions, and optional server packet signing.

## Why WireMC?

Use WireMC when a client mod needs to exchange application data with a server
plugin: custom screens, player settings, server features, or queries with typed
responses. Define packet classes once and register them on both sides. WireMC
handles serialization, transport, response matching, and connection cleanup.

WireMC supplies the networking infrastructure. Your client mod and server plugins
still define the packets and implement the feature that uses them.

## Project structure

| Module | Purpose |
| --- | --- |
| `common` | Packet definitions, JSON serialization, sessions, requests, and signing support |
| `paper` | Standalone Bukkit plugin, player lifecycle integration, and the shared service API |
| `fabric` | Client mod, channel registration, and connection readiness |

## Build and run

Build with **JDK 25** and the included Gradle Wrapper:

```bash
./gradlew build
```

In IntelliJ IDEA, select JDK 25 as the Gradle JVM, disable Gradle Offline Mode,
and reload the Gradle project. The first build needs internet access to download
dependencies.

Fabric targets: `1.21.1`, `1.21.11`, `26.1`, `26.1.1`, `26.1.2`, `26.2`,
`26.3`, `26.4`, and `26.4.1`.

```bash
./gradlew :paper:build
./gradlew :fabric:26.4.1:build
./gradlew :fabric:26.4.1:runClient
```

The IDEA run configuration **WireMC Fabric 26.4.1** runs the same client task.
Replace the version in the task path to select another target. Game data is
stored in `fabric/run/<version>/`.

Common, Paper, and Fabric 1.21.x are compiled for Java 21; Fabric 26.x targets
Java 25. The build itself uses Java 25. See the [verification report](docs/build-verification.md)
for what has actually been tested.

## Install on a server

1. Build the project.
2. Copy `paper/build/libs/wiremc-paper-1.0-SNAPSHOT.jar` into the server's `plugins/` directory.
3. Restart the server.

The plugin targets Bukkit API 1.21 and is compiled against Paper's API. The JAR
includes the common classes. It uses the server's Gson and needs no separate DI
framework. Do not install the `-sources.jar`.

On enable, WireMC registers the `wiremc:main` messaging channel, creates player
sessions, and publishes `WireMCService`. On disable, it unregisters the service,
closes sessions, and cancels pending requests.

The first start creates:

```text
plugins/WireMC/
├── config.yml
└── keys/
    ├── server-private.key
    └── server-public.key
```

## Install on a Fabric client

Copy the matching artifact from
`fabric/versions/<version>/build/libs/wiremc-fabric-1.0-SNAPSHOT+mc<version>.jar`
into the client's `mods/` directory. Install the matching Fabric API as well.
The common library is already included in the mod.

A client mod consuming WireMC should declare `"wiremc": "*"` in its
`fabric.mod.json` dependencies. This ensures WireMC initializes first.

## Use from other computers

The Java libraries can be published to
[GitHub Packages for dscss1/WireMc](https://github.com/dscss1/WireMc/packages).
The repository workflow publishes snapshots on `main` changes and versions from
GitHub releases. Once published, consumers can use:

```kotlin
compileOnly("ua.dscss2:wiremc-paper:1.0-SNAPSHOT")
```

Add the GitHub Maven repository and a classic token with `read:packages` on each
computer. See [GitHub Packages setup](docs/github-packages.md) for publishing,
authentication, and complete Gradle examples. Common is available separately as
`ua.dscss2:wiremc-common:<version>`.

## Get the server network through Bukkit DI

Declare WireMC as a hard dependency in your plugin's `plugin.yml`:

```yaml
depend: [WireMC]
```

Use the WireMC API as a `compileOnly`/`provided` dependency. Do not bundle another
copy of its classes into a consumer plugin: the installed WireMC plugin supplies
them. Inside this Gradle project, use `compileOnly(project(":paper"))`; an external
project can use [GitHub Packages](docs/github-packages.md) or the built server JAR
as a local compile-only dependency.

Resolve the service in your plugin's `onEnable`:

```java
import ua.dscss2.wiremc.paper.WireMCService;
import ua.dscss2.wiremc.packet.PacketDirection;

@Override
public void onEnable() {
    WireMCService service = getServer().getServicesManager().load(WireMCService.class);
    if (service == null) {
        throw new IllegalStateException("WireMC service is unavailable");
    }

    var network = service.getNetwork();
    service.register(this, "example:message", Message.class, PacketDirection.BIDIRECTIONAL);
    service.on(Message.class, (context, packet) ->
            context.reply(new Message("Reply: " + packet.text())));
}
```

All consumers share one network. Use packet IDs in your own namespace, register
each packet once, and call the API on the main server thread. Pass your plugin
instance to `service.register(owner, ...)`. With `service.on(Packet.class, handler)`,
the handler inherits the owner of that packet registration; there is no need to
pass the owner again. Register the packet before installing its handler. When that
plugin is disabled, WireMC automatically removes its packets, handlers, and owned
common lifecycle listeners, then cancels pending requests involving its packet
types. Another plugin's registrations remain active. The explicit
`service.on(owner, type, handler)` overload is still available and rejects an
owner that does not match the packet registration. Handlers should be installed
by the plugin owning their packet. `service.unregister(owner)` also performs manual cleanup.

Consumers must not close the shared network; the WireMC plugin owns it.
The ownerless `network.register(...)` and `network.on(...)` overloads remain for
client/embedded use and do not provide automatic consumer-plugin cleanup.

## Define shared packets

Put packet types in a module available to both your client mod and server plugin:

```java
import ua.dscss2.wiremc.packet.Packet;

public record Message(String text) implements Packet {}
```

Register the same ID, packet type, and direction on both sides before exchanging
application packets. For a shared Bukkit service, use the owner-aware
`service.register(this, ...)` shown above. On the client or a custom network:

```java
network.register("example:message", Message.class, PacketDirection.BIDIRECTIONAL);
```

| Direction | Allowed sender |
| --- | --- |
| `CLIENTBOUND` | Server |
| `SERVERBOUND` | Client |
| `BIDIRECTIONAL` | Either side |

## Annotation-driven registration

Instead of repeating IDs and handler lambdas, annotate your shared packet type:

```java
import ua.dscss2.wiremc.annotation.WirePacket;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDirection;

@WirePacket(value = "example:message", direction = PacketDirection.BIDIRECTIONAL)
public record Message(String text) implements Packet {}
```

This is the annotated alternative to the manual `Message` definition above.
`direction` defaults to `BIDIRECTIONAL` when omitted.

Place server handlers on an instance:

```java
import org.bukkit.entity.Player;
import ua.dscss2.wiremc.annotation.WireHandler;
import ua.dscss2.wiremc.context.PacketContext;

public final class MessageHandlers {
    @WireHandler
    public void onMessage(PacketContext<Player> context, Message packet) {
        context.reply(new Message("Reply: " + packet.text()));
    }
}
```

Register it during your plugin's `onEnable`, after resolving `WireMCService`:

```java
service.registerHandlers(this, new MessageHandlers());
```

This discovers annotated methods, reads their packet annotations, and registers
both packets and handlers under your plugin owner. Automatic cleanup on disable
still applies. If the annotated methods are on your `JavaPlugin` class itself,
`service.registerHandlers(this)` scans that plugin instance.

A handler must be an instance method returning `void` and taking either
`(PacketContext<Player>, MyPacket)` or just `(MyPacket)`. Nonpublic methods are
supported when reflection access is permitted. Concrete inherited class methods
are included; an override must carry its own `@WireHandler` annotation. Annotated
interface declarations are not scanned. Methods must use a concrete packet type
with `@WirePacket`; WireMC does not infer a concrete type from generic parameters.
Only one handler per packet type is supported.

On the client, register annotated packet classes:

```java
FabricNetwork.getNetwork().registerPackets(Message.class);
```

Client handlers can also use `@WireHandler` with
`PacketContext<ClientPacketListener>` and be registered through
`FabricNetwork.getNetwork().registerHandlers(new ClientHandlers())`.
Connection readiness rules are the same as for manual registration.

Use `service.registerPackets(this, Reply.class, Notice.class)` for additional
annotated server packet types that have no receiving handler, such as a separate
reply type. Custom transports use `network.registerPackets(...)` /
`network.registerHandlers(...)`, or `registerPacketsFor(owner, ...)` /
`registerHandlersFor(owner, ...)` when explicit ownership is needed.

Registration scans only the instances/classes you pass, without scanning the
entire plugin JAR or constructing handler objects. Each call validates signatures,
IDs, metadata, owners, and duplicate handlers before changing registrations.
An identical packet definition can be reused by its owner, so calling
`registerPackets` before `registerHandlers` is supported. A duplicate handler or
conflicting definition fails instead of silently replacing existing behavior.
Use `service.on(...)` if you intentionally want to replace your packet's handler.

## Send from a Fabric mod

Register packets in your `ClientModInitializer`. Wait for JOIN and then for
`whenReady()`: a server may announce its channel after the JOIN event.

```java
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import ua.dscss2.wiremc.fabric.FabricNetwork;
import ua.dscss2.wiremc.packet.PacketDirection;

var network = FabricNetwork.getNetwork();
network.register("example:message", Message.class, PacketDirection.BIDIRECTIONAL);

ClientPlayConnectionEvents.JOIN.register((connection, sender, client) -> {
    FabricNetwork.whenReady().thenRun(() -> client.execute(() -> {
        network.request(connection, new Message("Hello"), Message.class)
                .whenComplete((reply, error) -> client.execute(() -> {
                    if (error != null) {
                        System.err.println("WireMC request failed: " + error.getMessage());
                    } else {
                        System.out.println(reply.text());
                    }
                }));
    }));
});
```

`send(connection, packet)` sends an event. `request(connection, packet, responseType)`
returns a `CompletableFuture` with a configurable timeout (five seconds by default). `context.reply(packet)`
answers a request or sends an event in response to an event. Disconnecting cancels
outstanding requests.

Fabric APIs must be called on the client thread. Future callbacks may run on a
timeout thread; use `client.execute(...)` before touching game state. Without a
server declaring `wiremc:main`, readiness remains pending until disconnection,
which cancels it. Handle readiness failures in your mod's UI when applicable.

## Lifecycle events

Bukkit consumers can listen for:

| Event | Meaning |
| --- | --- |
| `WireMCConnectedEvent` | A player session exists; channel readiness or handshake may still be pending. |
| `WireMCReadyEvent` | The client has registered `wiremc:main` and any required handshake has completed. |
| `WireMCDisconnectedEvent` | The session has closed and pending requests have been cancelled. |

Events live in `ua.dscss2.wiremc.paper.event` and expose `getPlayer()` and
`getSession()`. Register your Bukkit listener as usual. For example, in a plugin
that implements `Listener`:

```java
@EventHandler
public void onWireReady(WireMCReadyEvent event) {
    service.getNetwork().send(event.getPlayer(), new Message("Welcome"));
}
```

Store the resolved `WireMCService` in your plugin when using this example.
`service.isReady(player)` checks players whose readiness event happened before
your listener was registered. A client removing its channel becomes unready;
registering it again emits a new READY event. A duplicate registration while
already ready does not emit another event.

Fabric exposes `FabricNetworkEvents.CONNECTED`, `.READY`, and `.DISCONNECTED`:

```java
FabricNetworkEvents.READY.register((connection, client) -> {
    FabricNetwork.getNetwork().send(connection, new Message("Hello"));
});
```

Fabric lifecycle callbacks run on the client thread. READY waits for channel
registration and the optional handshake. Initial sending is deferred past JOIN
so Fabric can announce its own receiving channel first. `whenReady()` remains
available for consumers that prefer futures. DISCONNECTED is emitted after
session cleanup.

Custom transports can use `network.addListener(owner, NetworkListener)` and
`network.isReady(connection)`. These common callbacks track session/handshake
readiness; adapter events additionally account for platform channel readiness.
The returned `AutoCloseable` removes a listener, and `unregisterOwner(owner)`
removes every registration belonging to that owner.

## Status command

Run `/wiremc status` from the server console or as an operator. The permission
`wiremc.admin` defaults to operators. The command reports whether the service is
running, active and ready session counts, registered packet/handler counts,
pending requests, signing state, request timeout, and receive limits. Packet
counts include built-in handshake types when signing is enabled. No key material
or player details are printed. Tab completion suggests `status` only to permitted users.

## Timeout and receive limits

Server settings in `plugins/WireMC/config.yml`:

```yaml
network:
  request-timeout-millis: 5000
  rate-limit:
    capacity: 40
    refill-per-second: 20.0
```

Restart WireMC with the server to apply changes. Existing configs without these
settings keep the defaults. Timeout and capacity must be positive YAML integers;
refill must be a positive finite number. Invalid values stop plugin startup
instead of silently substituting defaults.

The receive limit is a token bucket per connection: capacity is the maximum
burst and refill is the number of packet tokens restored each second. Messages
received after the bucket is exhausted are dropped. Each connection has its own
bucket. Request timeout controls how long this peer waits for an RPC response;
the server config does not change a client's timeout.

For Fabric, configure client-side options before the first network access:

```java
FabricNetwork.configure(new SecurityConfig.Disabled(),
        new NetworkOptions(Duration.ofSeconds(3), new RateLimitConfig(60, 30)));
```

`NetworkOptions` lives in `ua.dscss2.wiremc`, `RateLimitConfig` in
`ua.dscss2.wiremc.security.ratelimit`, and `Duration` in `java.time`.
Custom transports can pass the same options to the four-argument `WireNetwork`
constructor; embedded Bukkit adapters accept options as the third argument.

## Server keys and optional signing

WireMC generates an Ed25519 key pair on first startup and reuses it on subsequent
starts. Key files contain Base64-encoded PKCS#8 private key data and X.509 public
key data. On POSIX systems, the key directory has mode `700` and the private file
has mode `600`.

Keep `server-private.key` on the server. Distribute only `server-public.key` to
clients. Back up the pair. If existing key files are incomplete or invalid,
WireMC refuses to enable instead of silently generating a replacement.

Keys are generated even when signing is disabled. The default configuration is:

```yaml
security:
  signing-enabled: false
```

To enable signing, configure your client with the server's public key **before
the first `FabricNetwork.getNetwork()` call** and before connecting:

```java
import ua.dscss2.wiremc.fabric.FabricNetwork;
import ua.dscss2.wiremc.security.SecurityConfig;
import ua.dscss2.wiremc.security.crypto.KeyCodec;

FabricNetwork.configure(new SecurityConfig.Client(
        KeyCodec.decodePublicKey(publicKeyFileContents.trim())));
```

Then set `security.signing-enabled: true` on the server and restart it. In this
mode, `FabricNetwork.whenReady()` also waits for the handshake to finish.
Built-in handshake packets and the server handler are registered automatically.

To intentionally replace a key pair, stop the server, back up and move the
existing `keys/` directory out of the plugin's data folder, then restart. Update
clients with the new public key before using signing again.

## Embedded and custom transports

For an embedded deployment, construct `new PaperNetwork(plugin)` or pass a
`SecurityConfig.Server` to its second constructor. Bundle common and paper into
your plugin and close the adapter in `onDisable`. Use either the standalone
service or the embedded deployment for a server.

For a custom `Transport`, create `WireNetwork` with the appropriate side and
security configuration. Call `connect(connection)` on both peers. A client using
signing must await `handshake(connection)` before application traffic. Call
`disconnect(connection)` when a connection ends and `close()` when stopping the
network. Do not register built-in handshake packets again.

## Tests and verification

```bash
./gradlew :common:test :paper:test
./gradlew build
```

The build checks packaged plugin/mod metadata and includes tests for packets,
request/response routing, session cleanup, key persistence, and successful signed
communication. See [the verification report](docs/build-verification.md) for
results and runtime limitations.

## Our stance on AI

We are against the use of generative AI in this project. We value human judgment,
original work, and contributors who understand and take responsibility for what
they submit. See [CONTRIBUTING.md](CONTRIBUTING.md) for the contribution policy.
