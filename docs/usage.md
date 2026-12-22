# Using WireMC

This guide builds a small feature: a Fabric client sends a greeting request,
a Bukkit plugin replies, and the server can also send independent notifications.
All examples use the public WireMC API.

## 1. Prepare your projects

Use three parts:

| Part | Contains |
| --- | --- |
| Your shared module | The same packet classes on the server and client |
| Your Bukkit plugin | Feature logic and server handlers |
| Your Fabric mod | Client handlers and calls to the server |

Install the standalone WireMC plugin on the server and the matching WireMC mod
plus Fabric API on the client. WireMC alone establishes the transport; your
consumers add the packets and feature logic.

Use the repository URL listed in [GitHub Packages](github-packages.md).
For downloading dependencies, GitHub requires a classic token with
`read:packages`; store `gpr.user` and `gpr.key` in your user-level
`~/.gradle/gradle.properties`. The shared module uses
`compileOnly("ua.dscss2:wiremc-common:1.0-SNAPSHOT")`; your server plugin uses
`compileOnly("ua.dscss2:wiremc-paper:1.0-SNAPSHOT")` alongside its normal Bukkit/Paper
API dependency.

Bundle your own shared packet classes into your server plugin and client mod.
Do not bundle WireMC API classes into a server consumer: the standalone WireMC
plugin supplies them. The client also needs the matching WireMC Fabric mod on
its development compile/runtime classpath. That Fabric artifact is currently
built as a mod JAR rather than published by the Java-library Maven workflow.
For a Minecraft 26.4.1 project using unobfuscated Loom, a local development
dependency can be `implementation(files("libs/wiremc-fabric-1.0-SNAPSHOT+mc26.4.1.jar"))`.
For remapping Loom on 1.21.x, use `modImplementation(files(...))` with its matching JAR.

## 2. Define shared packet classes

Use the same classes, IDs, field structure, and directions on both peers. Put each
public record in its own file.

### `example/shared/GreetRequest.java`

```java
package example.shared;

import ua.dscss2.wiremc.annotation.WirePacket;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDirection;

@WirePacket(value = "example:greet_request", direction = PacketDirection.SERVERBOUND)
public record GreetRequest(String text) implements Packet {}
```

### `example/shared/GreetReply.java`

```java
package example.shared;

import ua.dscss2.wiremc.annotation.WirePacket;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDirection;

@WirePacket(value = "example:greet_reply", direction = PacketDirection.CLIENTBOUND)
public record GreetReply(String text) implements Packet {}
```

### `example/shared/ServerNotice.java`

```java
package example.shared;

import ua.dscss2.wiremc.annotation.WirePacket;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDirection;

@WirePacket(value = "example:server_notice", direction = PacketDirection.CLIENTBOUND)
public record ServerNotice(String text) implements Packet {}
```

`SERVERBOUND` allows the client to send, `CLIENTBOUND` allows the server to send,
and the default `BIDIRECTIONAL` allows both. The annotation does not register a
class by itself: call a registration method on each peer.

## 3. Implement your Bukkit plugin

### `example/server/GreetingPlugin.java`

```java
package example.server;

import example.shared.GreetReply;
import example.shared.GreetRequest;
import example.shared.ServerNotice;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import ua.dscss2.wiremc.annotation.WireHandler;
import ua.dscss2.wiremc.context.PacketContext;
import ua.dscss2.wiremc.paper.WireMCService;
import ua.dscss2.wiremc.paper.event.WireMCReadyEvent;

public final class GreetingPlugin extends JavaPlugin implements Listener {
    private WireMCService wire;

    @Override
    public void onEnable() {
        wire = getServer().getServicesManager().load(WireMCService.class);
        if (wire == null) throw new IllegalStateException("WireMC is unavailable");

        // These are outbound types; no receiving handler will discover them.
        wire.registerPackets(this, GreetReply.class, ServerNotice.class);
        wire.registerHandlers(this, new ServerHandlers());
        getServer().getPluginManager().registerEvents(this, this);
    }

    public final class ServerHandlers {
        @WireHandler
        public void greet(PacketContext<Player> context, GreetRequest packet) {
            String text = packet.text();
            if (text == null || text.length() > 128) {
                context.reply(new GreetReply("Please send between 0 and 128 characters."));
                return;
            }
            String name = context.connection().getName();
            context.reply(new GreetReply("Hello, " + name + ": " + text));
        }
    }

    @EventHandler
    public void onWireReady(WireMCReadyEvent event) {
        wire.getNetwork().send(event.getPlayer(), new ServerNotice("Greeting service ready"));
    }
}
```

Your plugin's `plugin.yml`:

```yaml
name: GreetingExample
version: '1.0.0'
main: example.server.GreetingPlugin
api-version: '1.21'
depend: [WireMC]
```

`registerHandlers(this, new ServerHandlers())` discovers `@WireHandler` methods
and registers `GreetRequest` from its `@WirePacket` metadata. The first argument
is your plugin owner. WireMC removes its registrations automatically on disable;
do not call `close()` on the shared network in your plugin's `onDisable`.

If handlers are methods on your main plugin class, `wire.registerHandlers(this)`
scans that class instance. A handler can take just a packet if it needs no context:

```java
@WireHandler
public void notice(ServerNotice packet) {
    System.out.println(packet.text());
}
```

That particular notification handler belongs on the client. Server handlers use
`PacketContext<Player>`; client handlers use `PacketContext<ClientPacketListener>`.

## 4. Implement your Fabric client mod

### `example/client/GreetingClient.java`

```java
package example.client;

import example.shared.GreetReply;
import example.shared.GreetRequest;
import example.shared.ServerNotice;
import net.fabricmc.api.ClientModInitializer;
import ua.dscss2.wiremc.annotation.WireHandler;
import ua.dscss2.wiremc.fabric.FabricNetwork;
import ua.dscss2.wiremc.fabric.FabricNetworkEvents;

public final class GreetingClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        var network = FabricNetwork.getNetwork();
        network.registerPackets(GreetRequest.class, GreetReply.class);
        network.registerHandlers(new ClientHandlers());

        FabricNetworkEvents.READY.register((connection, client) -> {
            network.request(connection, new GreetRequest("Hello from Fabric"), GreetReply.class)
                    .whenComplete((reply, error) -> client.execute(() -> {
                        // The callback may have been queued just before disconnecting.
                        if (client.getConnection() != connection) return;
                        if (error != null) {
                            System.err.println("Greeting failed: " + error.getMessage());
                            return;
                        }
                        System.out.println(reply.text());
                    }));
        });
    }

    public static final class ClientHandlers {
        @WireHandler
        public void notice(ServerNotice packet) {
            System.out.println(packet.text());
        }
    }
}
```

The client's `fabric.mod.json` must name your initializer and depend on WireMC.
Merge these fields into your normal mod metadata:

```json
{
  "entrypoints": {
    "client": ["example.client.GreetingClient"]
  },
  "depends": {
    "wiremc": "*"
  }
}
```

`GreetReply` needs registration but no handler: a response completes the matching
request future directly. `ClientHandlers` automatically registers `ServerNotice`
and handles server events. This example prints to the console; replace the output
with your screen or feature logic.

## 5. Try it

1. Install WireMC and your example plugin on the server.
2. Install WireMC, Fabric API, and your example mod on the client.
3. Connect the client to the server.
4. Check the client log for the ready notification and greeting reply.
5. Run `/wiremc status` on the server to inspect sessions and registered packets.

The normal connection sequence is: a session is created, the channel is declared,
any configured handshake finishes, then READY is emitted. A plain Bukkit player
join is too early to assume that the client accepts your messages.

## Events versus requests

Use an event when you do not need a correlated reply:

```java
wire.getNetwork().send(player, new ServerNotice("Your settings changed"));
```

Use a request when you need one typed reply:

```java
network.request(connection, new GreetRequest("Hello"), GreetReply.class)
        .whenComplete((reply, error) -> {
            // Return to the game/server thread before touching platform state.
        });
```

In a receiving handler, `context.reply(packet)` responds to an RPC request with
its request ID. In an event handler, the same method sends an independent event.
A mismatched response type does not complete the request; it eventually times
out. Handle errors as well as successful results.

Only one handler can be registered for each packet type. Reply records and
server-only outbound types still need registration even if they have no handler.

## Manual registration and lambdas

Annotations are optional. The same server API also supports:

```java
wire.register(this, "example:greet_request", GreetRequest.class, PacketDirection.SERVERBOUND);
wire.register(this, "example:greet_reply", GreetReply.class, PacketDirection.CLIENTBOUND);
wire.on(GreetRequest.class, (context, packet) ->
        context.reply(new GreetReply("Hello")));
```

The handler inherits the packet's owner, so `on` does not need your plugin again.
An explicit `wire.on(owner, type, handler)` overload is available when you want to
assert the owner. It must match the packet registration.

Choose one registration style for each handler. An identical annotated packet
can be registered again by its owner, but annotated duplicate handlers are
rejected. Use `wire.on(...)` to intentionally replace a handler. Do not manually
register and then auto-register a second handler for the same type.

`@WireHandler` supports nonpublic instance methods returning `void`, with either
one concrete packet parameter or `(PacketContext, concrete packet)`. Concrete
class methods inherited without an override are scanned. An override needs its
own annotation. Interface annotations and generic packet type inference are not
supported. Scanning is limited to the instances you pass and does not search the
whole JAR or instantiate classes.

## Connection lifecycle

Bukkit events in `ua.dscss2.wiremc.paper.event`:

| Event | When to use it |
| --- | --- |
| `WireMCConnectedEvent` | Observe creation of a session; do not assume channel/handshake readiness. |
| `WireMCReadyEvent` | Begin sending application packets. |
| `WireMCDisconnectedEvent` | Release feature state after requests and the session are closed. |

They expose `getPlayer()` and `getSession()`. Register your Bukkit listener
normally. For players already online when your feature plugin starts, query
`wire.isReady(player)`; earlier events are not replayed.

```java
for (Player player : getServer().getOnlinePlayers()) {
    if (wire.isReady(player)) {
        wire.getNetwork().send(player, new ServerNotice("Feature enabled"));
    }
}
```

Fabric equivalents are `FabricNetworkEvents.CONNECTED`, `.READY`, and
`.DISCONNECTED`. Their callbacks receive `(connection, client)` and run on the
client thread. `FabricNetwork.whenReady()` is also available as a future; obtain
it after JOIN for the current connection.

Use the owner-aware service API in shared Bukkit deployments. On plugin disable,
WireMC removes that owner's packets, handlers, and owned common listeners and
cancels RPCs involving its packet types. Other plugins remain registered.
`wire.unregister(this)` performs the same cleanup manually. Legacy ownerless
common registration overloads do not provide consumer-plugin lifetime tracking.

## Threading and asynchronous work

Call the Bukkit network API on the main server thread and the Fabric API on the
client thread. Future callbacks can run on a timeout thread. Use
`client.execute(...)` for client UI/state changes and
`getServer().getScheduler().runTask(plugin, runnable)` for Bukkit state changes.

If your request needs database or HTTP work, do that work asynchronously, then
schedule the reply back on the server thread. Before replying, ensure your plugin
is still enabled and the player's session is still the session that received the
request. A disconnected/reconnected player must not receive a stale reply.

## Configure timeouts and receive limits

In `plugins/WireMC/config.yml`:

```yaml
security:
  signing-enabled: false
network:
  request-timeout-millis: 5000
  rate-limit:
    capacity: 40
    refill-per-second: 20.0
```

Restart the server after changing settings. Timeout and capacity must be positive
YAML integers; refill must be a positive finite number. Existing config files
without these keys use the defaults.

The receive bucket is per connection. Capacity controls the initial/maximum
burst; refill controls how many packets per second become available again.
Messages beyond the available tokens are dropped. The timeout applies to
requests made by that peer; server settings do not change client timeouts.

A client can configure its own options **before the first network access**:

```java
FabricNetwork.configure(new SecurityConfig.Disabled(),
        new NetworkOptions(Duration.ofSeconds(3), new RateLimitConfig(60, 30)));
```

Imports: `ua.dscss2.wiremc.NetworkOptions`,
`ua.dscss2.wiremc.security.SecurityConfig`,
`ua.dscss2.wiremc.security.ratelimit.RateLimitConfig`, and `java.time.Duration`.

## Enable server packet signing

On its first start, WireMC creates:

```text
plugins/WireMC/keys/server-private.key
plugins/WireMC/keys/server-public.key
```

It reuses the same pair on restart. Keep the private file on the server. Copy
only the public file to the client-side configuration for that server. Both
files contain Base64-encoded key data; load the public file's contents before
initializing your client's network:

```java
FabricNetwork.configure(new SecurityConfig.Client(
        KeyCodec.decodePublicKey(publicKeyFileContents.trim())));
```

Import `ua.dscss2.wiremc.security.crypto.KeyCodec`. Then set
`security.signing-enabled: true` on the server and restart it. Configure both
sides consistently. READY now waits for the handshake as well as channel
registration; built-in handshake packets do not need manual registration.

Back up the keys. An incomplete/invalid existing pair stops plugin startup
instead of silently replacing the server identity. To intentionally replace the
pair, stop the server, back up and move its `keys` directory elsewhere, and start
it again. Update clients with the new public key before using signing.

## Diagnose problems

`/wiremc status` reports service state, active/ready sessions, registered packets
and handlers, pending RPCs, signing state, timeout, and receive limits. It requires
`wiremc.admin`, which defaults to operators. Key material is not displayed.

| Symptom | Check |
| --- | --- |
| `WireMCService` is null | WireMC enabled successfully, `depend: [WireMC]` exists, and the consumer does not bundle its own API copy. |
| `Unregistered packet` or `Unknown packet` | Both peers registered the packet; IDs/types match; outbound-only reply types are registered too. |
| `Invalid packet direction` | The sender matches the packet's declared direction. |
| `Session not found` | The player is connected and code is using the current connection, after READY. |
| `Client does not accept wiremc:main` | The client has the matching WireMC mod and has declared its channel. |
| `Server does not accept wiremc:main` | The server has WireMC enabled; wait for Fabric READY. |
| Request times out | The handler replies, the reply class is registered and matches the expected type, and rate limits are not dropping the exchange. |
| `Multiple @WireHandler methods` / `already has a handler` | Only one handler per type is registered; no duplicate instance/manual registration. |
| Annotation registration fails | IDs are nonblank, types are concrete `Packet` classes, methods return void, and the owner is enabled. |
| Signing/handshake fails | The client uses this server's public key and client/server signing configuration matches. |
| Pending requests are cancelled | A connection closed or the packet-owning plugin was disabled/unregistered. |

## Build and run WireMC itself

```bash
./gradlew :common:test :paper:test
./gradlew :paper:build
./gradlew :fabric:26.4.1:build
./gradlew :fabric:26.4.1:runClient
```

Use JDK 25 for Gradle. Change the task's Minecraft version to another supported
target when needed. Development game data is kept in `fabric/run/<version>/`.
The server JAR is under `paper/build/libs/`; client JARs are under
`fabric/versions/<version>/build/libs/`. Install regular JARs, not source JARs.
Personal IDE run configurations are local and are not tracked in Git.
