package ua.dscss2.wiremc.paper;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import ua.dscss2.wiremc.NetworkOptions;
import static org.junit.jupiter.api.Assertions.*;

class NetworkConfigurationTest {
    @Test
    void oldConfigsKeepDefaultsAndNewSettingsAreApplied() throws Exception {
        var config = new YamlConfiguration();
        assertEquals(NetworkOptions.defaults(), NetworkConfiguration.read(config));
        config.loadFromString("network:\n  request-timeout-millis: 1200\n  rate-limit:\n    capacity: 8\n    refill-per-second: 2.5\n");
        var options = NetworkConfiguration.read(config);
        assertEquals(1200, options.requestTimeout().toMillis());
        assertEquals(8, options.rateLimit().capacity());
        assertEquals(2.5, options.rateLimit().refillPerSecond());
    }

    @Test
    void rejectsWrongTypesAndOutOfRangeValues() {
        var config = new YamlConfiguration();
        for (Object bad : new Object[]{"slow", 1.5, 0, -1}) {
            config.set("network.request-timeout-millis", bad);
            assertThrows(IllegalArgumentException.class, () -> NetworkConfiguration.read(config));
        }
        config.set("network.request-timeout-millis", 5000);
        for (Object bad : new Object[]{"many", 0, -1, Long.MAX_VALUE}) {
            config.set("network.rate-limit.capacity", bad);
            assertThrows(IllegalArgumentException.class, () -> NetworkConfiguration.read(config));
        }
        config.set("network.rate-limit.capacity", 40);
        for (Object bad : new Object[]{"fast", 0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            config.set("network.rate-limit.refill-per-second", bad);
            assertThrows(IllegalArgumentException.class, () -> NetworkConfiguration.read(config));
        }
    }
}
