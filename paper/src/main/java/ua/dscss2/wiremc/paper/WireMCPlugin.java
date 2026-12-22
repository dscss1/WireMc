package ua.dscss2.wiremc.paper;

import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import ua.dscss2.wiremc.security.SecurityConfig;
import ua.dscss2.wiremc.NetworkOptions;
import java.util.Objects;

import java.io.IOException;
import java.security.GeneralSecurityException;

/** Standalone Bukkit entry point; consumers resolve WireMCService from ServicesManager. */
public final class WireMCPlugin extends JavaPlugin {
    private PaperNetwork adapter;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            var keys = ServerKeys.loadOrCreate(getDataFolder().toPath());
            SecurityConfig security = getConfig().getBoolean("security.signing-enabled", false)
                    ? new SecurityConfig.Server(keys.getPrivate())
                    : new SecurityConfig.Disabled();
            NetworkOptions options = NetworkConfiguration.read(getConfig());
            adapter = new PaperNetwork(this, security, options);
            getServer().getServicesManager().register(WireMCService.class, adapter, this, ServicePriority.Normal);
            var command = new WireMCCommand(() -> adapter);
            var pluginCommand = Objects.requireNonNull(getCommand("wiremc"), "Missing wiremc command in plugin.yml");
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
            getLogger().info("WireMC service registered. Public key: keys/" + ServerKeys.PUBLIC_FILE);
            getLogger().info("Server packet signing: " + (security instanceof SecurityConfig.Server ? "enabled" : "disabled"));
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            onDisable();
            throw new IllegalStateException("Unable to start WireMC; check the config and key files", e);
        }
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);
        if (adapter != null) {
            adapter.close();
            adapter = null;
        }
    }
}
