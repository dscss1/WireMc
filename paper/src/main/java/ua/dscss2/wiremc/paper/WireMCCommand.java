package ua.dscss2.wiremc.paper;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

public final class WireMCCommand implements TabExecutor {
    private final Supplier<PaperNetwork> provider;

    public WireMCCommand(Supplier<PaperNetwork> provider) { this.provider = provider; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("wiremc.admin")) {
            sender.sendMessage("You do not have permission to use this command.");
            return true;
        }
        if (args.length != 1 || !args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("Usage: /" + label + " status");
            return true;
        }
        PaperNetwork adapter = provider.get();
        if (adapter == null || adapter.isClosed()) {
            sender.sendMessage("WireMC service: stopped");
            return true;
        }
        var network = adapter.getNetwork();
        var stats = network.getStats();
        var options = network.getOptions();
        sender.sendMessage("WireMC service: running");
        sender.sendMessage("Sessions: " + stats.sessions() + " (ready: " + adapter.getReadySessionCount() + ")");
        sender.sendMessage("Registered packets: " + stats.registeredPackets() + "; handlers: " + stats.handlers());
        sender.sendMessage("Pending requests: " + stats.pendingRequests());
        sender.sendMessage("Server signing: " + (network.isSigningEnabled() ? "enabled" : "disabled"));
        sender.sendMessage("Request timeout: " + options.requestTimeout().toMillis() + " ms");
        sender.sendMessage("Receive limit per session: capacity " + options.rateLimit().capacity()
                + ", refill " + options.rateLimit().refillPerSecond() + " packets/s");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return sender.hasPermission("wiremc.admin") && args.length == 1
                && "status".startsWith(args[0].toLowerCase(Locale.ROOT)) ? List.of("status") : List.of();
    }
}
