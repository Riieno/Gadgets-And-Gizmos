package com.rieno.gadgetsandgizmos.shipmap;

import com.rieno.gadgetsandgizmos.config.ShipMapClientConfig;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ShipMapClientConfigTest {
    @TempDir Path directory;
    private ConfigTracker tracker;
    private Path file;
    @BeforeEach void loadLocalSettings() {
        tracker = new ConfigTracker();
        var container = ModList.get().getModContainerById(CreateThrusters.MOD_ID).orElseThrow();
        var config = tracker.registerConfig(ModConfig.Type.CLIENT, ShipMapClientConfig.SPEC, container, "ship-overlay-test.toml");
        file = directory.resolve(config.getFileName());
        tracker.loadConfigs(ModConfig.Type.CLIENT, directory);
    }
    @AfterEach void unloadLocalSettings() { tracker.unloadConfigs(ModConfig.Type.CLIENT); }

    @Test void previousAddonSettingsAreImportedOnceWithoutOverwritingMainModPreferences() throws Exception {
        var legacy = directory.resolve("gadgetsngizmos_extra_utilities-client.toml");
        var current = directory.resolve("createthrusters-ship-map-client.toml");
        String previous = "[xaero]\nhiddenShipNetworkOverlays = [\"" + UUID.randomUUID() + "\"]\n";
        Files.writeString(legacy, previous);
        ShipMapClientConfig.migrate(directory);
        assertEquals(previous, Files.readString(current));
        Files.writeString(current, "[xaero]\nhiddenShipNetworkOverlays = []\n");
        ShipMapClientConfig.migrate(directory);
        assertTrue(Files.readString(current).contains("= []"));
        assertEquals(previous, Files.readString(legacy));
    }

    @Test void overlayDefaultsOnAndAccountsRetainIndependentChoicesAfterRestart() throws Exception {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        assertTrue(ShipMapClientConfig.enabled(first));
        assertTrue(ShipMapClientConfig.enabled(second));
        ShipMapClientConfig.enabled(first, false);
        assertFalse(ShipMapClientConfig.enabled(first));
        assertTrue(ShipMapClientConfig.enabled(second));
        assertTrue(Files.readString(file).contains(first.toString()));
        tracker.unloadConfigs(ModConfig.Type.CLIENT);
        tracker.loadConfigs(ModConfig.Type.CLIENT, directory);
        assertFalse(ShipMapClientConfig.enabled(first));
        assertTrue(ShipMapClientConfig.enabled(second));
        ShipMapClientConfig.enabled(second, false);
        ShipMapClientConfig.enabled(first, true);
        tracker.unloadConfigs(ModConfig.Type.CLIENT);
        tracker.loadConfigs(ModConfig.Type.CLIENT, directory);
        assertTrue(ShipMapClientConfig.enabled(first));
        assertFalse(ShipMapClientConfig.enabled(second));
    }

    @Test void invalidAccountEntriesAreDiscardedWithoutDroppingValidPreferences() throws Exception {
        var account = UUID.randomUUID();
        tracker.unloadConfigs(ModConfig.Type.CLIENT);
        Files.writeString(file, "[xaero]\nhiddenShipNetworkOverlays = [\"not-a-uuid\", \"" + account + "\"]\n");
        tracker.loadConfigs(ModConfig.Type.CLIENT, directory);
        assertFalse(ShipMapClientConfig.enabled(account));
        assertTrue(ShipMapClientConfig.enabled(UUID.randomUUID()));
        assertFalse(Files.readString(file).contains("not-a-uuid"));
    }
}
