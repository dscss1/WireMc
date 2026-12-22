package ua.dscss2.wiremc.paper;

import org.bukkit.configuration.ConfigurationSection;
import ua.dscss2.wiremc.NetworkOptions;
import ua.dscss2.wiremc.security.ratelimit.RateLimitConfig;

import java.time.Duration;

/** Parses network settings without silently accepting misspelled or fractional integer values. */
final class NetworkConfiguration {
    private NetworkConfiguration() {}

    static NetworkOptions read(ConfigurationSection config) {
        long timeout = integer(config, "network.request-timeout-millis", 5000);
        long capacity = integer(config, "network.rate-limit.capacity", 40);
        if (capacity > Integer.MAX_VALUE || capacity < 1) {
            throw new IllegalArgumentException("network.rate-limit.capacity must be between 1 and " + Integer.MAX_VALUE);
        }
        Object refill = config.get("network.rate-limit.refill-per-second", 20.0);
        if (!(refill instanceof Number number)) {
            throw new IllegalArgumentException("network.rate-limit.refill-per-second must be a number");
        }
        return new NetworkOptions(Duration.ofMillis(timeout), new RateLimitConfig((int) capacity, number.doubleValue()));
    }

    private static long integer(ConfigurationSection config, String path, long defaultValue) {
        Object value = config.get(path, defaultValue);
        if (!(value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long)) {
            throw new IllegalArgumentException(path + " must be a whole number");
        }
        return ((Number) value).longValue();
    }
}
