package com.rieno.gadgetsandgizmos.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Local account preferences; the server's per-ship visibility is independent. */
public final class ShipMapClientConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> HIDDEN_PROFILES;
    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("xaero");
        HIDDEN_PROFILES = builder.comment("Minecraft account UUIDs with Ship Network Overlay switched off on this client.",
                        "Each account keeps its own preference. Ships, docks, and destination lines are hidden together.")
                .translation("createthrusters.configuration.hiddenShipNetworkOverlays")
                .defineListAllowEmpty("hiddenShipNetworkOverlays", List.<String>of(), ShipMapClientConfig::validProfile);
        builder.pop();
        SPEC = builder.build();
    }
    private ShipMapClientConfig() {}
    public static void register(net.neoforged.fml.ModContainer container) {
        migrate(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, SPEC, "createthrusters-ship-map-client.toml");
    }
    // Import the addon's local preference once; an existing main-mod preference always wins.
    public static void migrate(java.nio.file.Path directory) {
        var previous = directory.resolve("gadgetsngizmos_extra_utilities-client.toml");
        var current = directory.resolve("createthrusters-ship-map-client.toml");
        if (!java.nio.file.Files.isRegularFile(previous) || java.nio.file.Files.exists(current)) return;
        try { java.nio.file.Files.copy(previous, current); }
        catch (java.io.IOException error) {
            org.slf4j.LoggerFactory.getLogger(ShipMapClientConfig.class).warn("Cannot import the previous Ship Network Overlay preference", error);
        }
    }
    public static boolean enabled(UUID profile) {
        return !SPEC.isLoaded() || !HIDDEN_PROFILES.get().contains(profile.toString());
    }
    public static void enabled(UUID profile, boolean enabled) {
        var hidden = new ArrayList<String>(HIDDEN_PROFILES.get());
        hidden.removeIf(profile.toString()::equals);
        if (!enabled) hidden.add(profile.toString());
        HIDDEN_PROFILES.set(List.copyOf(hidden));
        SPEC.save();
    }
    private static boolean validProfile(Object value) {
        if (!(value instanceof String id)) return false;
        try { return UUID.fromString(id).toString().equals(id); }
        catch (IllegalArgumentException invalid) { return false; }
    }
}
