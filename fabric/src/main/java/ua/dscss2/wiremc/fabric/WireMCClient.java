package ua.dscss2.wiremc.fabric;

import net.fabricmc.api.ClientModInitializer;

public final class WireMCClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricNetwork.initialize();
    }
}
