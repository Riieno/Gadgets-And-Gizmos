package com.rieno.gadgetsandgizmos.neoforge;

import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.neoforge.network.FeatureToggleSyncPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.GraphV2ThemeSyncPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

// Synchronize controller configuration without loading unrelated content registration
public final class AccSettingsSync{
    private AccSettingsSync(){}


        // Sync the feature toggles to player
        public static void syncFeatureTogglesToPlayer(ServerPlayer player) {
                CTConfigs.FeatureToggleSnapshot snapshot = CTConfigs.createFeatureToggleSnapshot();
                PacketDistributor.sendToPlayer(player, new FeatureToggleSyncPayload(
                                snapshot.blocks(),
                                snapshot.items(),
                                snapshot.entities()));
        }

        // Sync the feature toggles to all players
        public static void syncFeatureTogglesToAllPlayers() {
                MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
                if (server == null) {
                        return;
                }
                CTConfigs.FeatureToggleSnapshot snapshot = CTConfigs.createFeatureToggleSnapshot();
                FeatureToggleSyncPayload payload = new FeatureToggleSyncPayload(
                                snapshot.blocks(),
                                snapshot.items(),
                                snapshot.entities());
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                        PacketDistributor.sendToPlayer(player, payload);
                }
        }

        // Sync the graph V2 theme to player
        public static void syncGraphV2ThemeToPlayer(ServerPlayer player) {
                PacketDistributor.sendToPlayer(player,
                                new GraphV2ThemeSyncPayload(GraphV2ThemeData.current()));
        }

        // Sync the graph V2 theme to all players
        public static void syncGraphV2ThemeToAllPlayers() {
                MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
                if (server == null) {
                        return;
                }
                GraphV2ThemeSyncPayload payload = new GraphV2ThemeSyncPayload(GraphV2ThemeData.current());
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                        PacketDistributor.sendToPlayer(player, payload);
                }
        }
}
