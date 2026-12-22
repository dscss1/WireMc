package ua.dscss2.wiremc.fabric;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.multiplayer.ClientPacketListener;
import ua.dscss2.wiremc.NetworkSide;
import ua.dscss2.wiremc.NetworkOptions;
import ua.dscss2.wiremc.WireNetwork;
import ua.dscss2.wiremc.security.SecurityConfig;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CancellationException;

/** One channel owner per client. Packet registration and handlers belong to common. */
public final class FabricNetwork {
    private static NetworkOptions options = NetworkOptions.defaults();
    private static SecurityConfig security = new SecurityConfig.Disabled();
    private static WireNetwork<ClientPacketListener> network;
    private static boolean channelReady;
    private static boolean playReady;
    private static CompletableFuture<Void> ready = CompletableFuture.failedFuture(
            new IllegalStateException("No play connection"));

    private FabricNetwork() {
    }

    /** Configure and use this network on the client thread. */
    public static WireNetwork<ClientPacketListener> getNetwork() {
        if (network == null) {
            network = new WireNetwork<>(NetworkSide.CLIENT, new FabricTransport(), security, options);
        }
        return network;
    }

    /** Call on the client thread before the first getNetwork() or connection. */
    public static void configure(SecurityConfig config) {
        configure(config, NetworkOptions.defaults());
    }

    public static void configure(SecurityConfig config, NetworkOptions networkOptions) {
        Objects.requireNonNull(config);
        Objects.requireNonNull(networkOptions);
        if (config instanceof SecurityConfig.Server) {
            throw new IllegalArgumentException("Fabric requires client security");
        }
        if (network != null) {
            throw new IllegalStateException("Configure security before accessing the network");
        }
        security = config;
        options = networkOptions;
    }

    /** Waits for the server channel and optional handshake. Call after JOIN on the client thread. */
    public static CompletableFuture<Void> whenReady() {
        return ready;
    }

    static void initialize() {
        //? if >=26.1 {
        PayloadTypeRegistry.clientboundPlay().register(WirePayload.TYPE, WirePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(WirePayload.TYPE, WirePayload.CODEC);
        //?} else {
        /*PayloadTypeRegistry.playS2C().register(WirePayload.TYPE, WirePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(WirePayload.TYPE, WirePayload.CODEC);
        *///?}
        ClientPlayNetworking.registerGlobalReceiver(WirePayload.TYPE, (payload, context) ->
                getNetwork().receive(context.client().getConnection(), payload.data()));
        ClientPlayConnectionEvents.JOIN.register((connection, sender, client) -> {
            WireNetwork<ClientPacketListener> current = getNetwork();
            var session = current.connect(connection);
            channelReady = false;
            playReady = false;
            ready = new CompletableFuture<>();
            ready.thenRun(() -> client.execute(() -> {
                if (current.getSession(connection) == session) {
                    FabricNetworkEvents.READY.invoker().onConnection(connection, client);
                }
            }));
            FabricNetworkEvents.CONNECTED.invoker().onConnection(connection, client);
            tryReady(connection);
        });
        // JOIN runs before Fabric sends its initial minecraft:register payload.
        // Waiting for the next tick lets Paper know it can reply on our channel.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var connection = client.getConnection();
            if (network != null && connection != null && network.getSession(connection) != null) {
                playReady = true;
                tryReady(connection);
            }
        });
        ServerboundPlayChannelEvents.REGISTER.register((connection, sender, client, channels) -> {
            if (channels.contains(WirePayload.TYPE.id())) {
                tryReady(connection);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((connection, client) -> {
            boolean connected = getNetwork().getSession(connection) != null;
            getNetwork().disconnect(connection);
            ready.completeExceptionally(new CancellationException("Play connection closed"));
            channelReady = false;
            playReady = false;
            ready = CompletableFuture.failedFuture(new IllegalStateException("Play connection closed"));
            if (connected) FabricNetworkEvents.DISCONNECTED.invoker().onConnection(connection, client);
        });
    }

    private static void tryReady(ClientPacketListener connection) {
        if (!playReady || channelReady || getNetwork().getSession(connection) == null
                || !ClientPlayNetworking.canSend(WirePayload.TYPE)) {
            return;
        }
        channelReady = true;
        CompletableFuture<Void> connectionReady = ready;
        if (security instanceof SecurityConfig.Client) {
            getNetwork().handshake(connection).whenComplete((ignored, error) -> {
                if (error == null) {
                    connectionReady.complete(null);
                } else {
                    connectionReady.completeExceptionally(error);
                    if (!(error instanceof CancellationException)) {
                        System.getLogger(FabricNetwork.class.getName()).log(
                                System.Logger.Level.WARNING, "WireMC handshake failed", error);
                    }
                }
            });
        } else {
            connectionReady.complete(null);
        }
    }
}
